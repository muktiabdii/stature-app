package com.stature.app.domain.usecase

import android.util.Log
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.ScreeningDao
import com.stature.app.data.mapper.toPendingServerChangeDomain
import com.stature.app.data.mapper.toPushDto
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.data.remote.api.NetworkErrorMapper
import com.stature.app.data.remote.api.SyncApiService
import com.stature.app.data.remote.dto.PushChildResultDto
import com.stature.app.data.remote.dto.PushScreeningResultDto
import com.stature.app.data.remote.dto.PushSyncRequestDto
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.SaveConflictResult
import com.stature.app.domain.repository.ScreeningRepository
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val TAG = "PushSyncUseCase"
private const val MAX_CHILD_PUSH_BATCH = 50
private const val MAX_SCREENING_PUSH_BATCH = 100

data class PushSyncSummary(
    val processedChildrenCount: Int,
    val processedScreeningsCount: Int,
    val syncedChildrenCount: Int,
    val syncedScreeningsCount: Int,
    val failedChildrenCount: Int,
    val failedScreeningsCount: Int,
)

/**
 * Use case untuk mengolah dan mengirimkan data lokal (profil anak & skrining)
 * yang berstatus PENDING ke backend server (Fase 6.2.1).
 */
class PushSyncUseCase @Inject constructor(
    private val syncApiService: SyncApiService,
    private val childDao: ChildDao,
    private val screeningDao: ScreeningDao,
    private val childRepository: ChildRepository,
    private val screeningRepository: ScreeningRepository,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
) {

    suspend operator fun invoke(): AppResult<PushSyncSummary, NetworkError> = withContext(dispatchers.io) {
        // 1. Ambil data PENDING lokal (maks 50 profil, 100 skrining)
        val pendingChildEntities = childDao.getPendingSync(MAX_CHILD_PUSH_BATCH)
        val pendingScreeningEntities = screeningDao.getPendingSync(MAX_SCREENING_PUSH_BATCH)

        if (pendingChildEntities.isEmpty() && pendingScreeningEntities.isEmpty()) {
            return@withContext AppResult.Success(
                PushSyncSummary(
                    processedChildrenCount = 0,
                    processedScreeningsCount = 0,
                    syncedChildrenCount = 0,
                    syncedScreeningsCount = 0,
                    failedChildrenCount = 0,
                    failedScreeningsCount = 0,
                ),
            )
        }

        val childIds = pendingChildEntities.map { it.childId }
        val screeningIds = pendingScreeningEntities.map { it.screeningId }

        // 2. Tandai status item PENDING menjadi SYNCING secara atomik sebelum request HTTP
        if (childIds.isNotEmpty()) {
            childRepository.markBatchSyncingChildren(childIds)
        }
        if (screeningIds.isNotEmpty()) {
            screeningRepository.markBatchSyncingScreenings(screeningIds)
        }

        // 3. Susun DTO request push
        val childDtos = pendingChildEntities.map { it.toPushDto() }
        val screeningDtos = pendingScreeningEntities.map { it.toPushDto() }

        val requestPayload = PushSyncRequestDto(
            children = childDtos,
            screenings = screeningDtos,
        )

        // 4. Eksekusi HTTP POST sync/push via Retrofit
        val networkResult = NetworkErrorMapper.safeCall {
            syncApiService.pushSync(requestPayload)
        }

        when (networkResult) {
            is AppResult.Failure -> {
                val error = networkResult.error
                Log.w(TAG, "Push HTTP request failed: $error")

                when (error) {
                    is NetworkError.Unauthorized,
                    is NetworkError.Forbidden,
                    -> {
                        // 401/403: kembalikan item SYNCING ke PENDING tanpa menambah sync_attempt_count
                        if (childIds.isNotEmpty()) {
                            childRepository.revertSyncingChildrenToPending(childIds)
                        }
                        if (screeningIds.isNotEmpty()) {
                            screeningRepository.revertSyncingScreeningsToPending(screeningIds)
                        }
                    }

                    else -> {
                        // Kegagalan sementara (network/timeout/5xx/unknown):
                        // Kembalikan ke PENDING & tingkatkan sync_attempt_count (atau set FAILED jika retry exhausted)
                        for (cId in childIds) {
                            childRepository.handleChildTemporaryFailure(cId)
                        }
                        for (sId in screeningIds) {
                            screeningRepository.handleScreeningTemporaryFailure(sId)
                        }
                    }
                }
                AppResult.Failure(error)
            }

            is AppResult.Success -> {
                val response = networkResult.value
                val results = response.results
                val nowIso = clock.now().toString()

                var syncedChildrenCount = 0
                var failedChildrenCount = 0
                var syncedScreeningsCount = 0
                var failedScreeningsCount = 0

                // 5. Proses respons profil anak per item secara independen
                val childResultsMap = results.children.associateBy { it.entityId }
                for ((index, sentEntity) in pendingChildEntities.withIndex()) {
                    val childId = sentEntity.childId
                    // Pencocokan: cari berdasar entityId atau berdasar urutan indeks
                    val childResult: PushChildResultDto? = childResultsMap[childId]
                        ?: results.children.getOrNull(index)

                    if (childResult == null) {
                        // Tidak ada respons untuk profil ini -> kegagalan sementara
                        childRepository.handleChildTemporaryFailure(childId)
                        continue
                    }

                    // RACE CONDITION CHECK:
                    // Ambil data profil lokal terbaru dari DB untuk mengecek pending_change_id aktual
                    val currentLocalEntity = childDao.getById(childId)
                    if (currentLocalEntity == null ||
                        childResult.changeId == null ||
                        (childResult.changeId != currentLocalEntity.pendingChangeId)
                    ) {
                        // Profile telah diedit saat request berjalan (pending_change_id sudah berubah):
                        // ABAIKAN respons lama dari server ini!
                        Log.i(
                            TAG,
                            "Ignored push response for child $childId due to change_id mismatch (sent=${childResult.changeId}, local=${currentLocalEntity?.pendingChangeId})",
                        )
                        continue
                    }

                    val receiptStatus = childResult.receiptStatus.uppercase()
                    val errorCode = childResult.errorCode

                    when {
                        receiptStatus == "ACCEPTED" || receiptStatus == "ALREADY_RECEIVED" -> {
                            val responseVer = childResult.serverVersion
                            if (responseVer != null && responseVer > 0L) {
                                childRepository.markChildSynced(childId, nowIso, responseVer)
                                syncedChildrenCount++
                            } else {
                                Log.w(
                                    TAG,
                                    "Push result ACCEPTED for child $childId but serverVersion is missing or non-positive ($responseVer). Reverting to temporary failure.",
                                )
                                childRepository.handleChildTemporaryFailure(childId)
                            }
                        }

                        errorCode == "VERSION_CONFLICT" || errorCode == "BASE_VERSION_REQUIRED" -> {
                            val serverRecord = childResult.serverRecord
                            if (serverRecord != null && serverRecord.serverVersion > 0L && serverRecord.childId == childId) {
                                val snapshot = serverRecord.toPendingServerChangeDomain(nowIso)
                                val saveResult = childRepository.saveConflictSnapshotAndMarkConflict(
                                    snapshot = snapshot,
                                    errorCode = errorCode,
                                )
                                Log.i(
                                    TAG,
                                    "Conflict OCC snapshot processing for child $childId ($errorCode), saveResult=$saveResult",
                                )
                                when (saveResult) {
                                    SaveConflictResult.SUCCESS -> {
                                        failedChildrenCount++
                                    }
                                    SaveConflictResult.REJECTED -> {
                                        Log.w(
                                            TAG,
                                            "Conflict OCC snapshot rejected for child $childId ($errorCode). Marking sync failed.",
                                        )
                                        childRepository.markChildSyncFailed(childId, errorCode)
                                        failedChildrenCount++
                                    }
                                    SaveConflictResult.CHILD_NOT_FOUND -> {
                                        Log.w(
                                            TAG,
                                            "Child $childId not found in local DB when processing conflict OCC response ($errorCode).",
                                        )
                                    }
                                }
                            } else {
                                Log.w(
                                    TAG,
                                    "Conflict OCC ($errorCode) for child $childId but serverRecord is missing or invalid.",
                                )
                                childRepository.markChildSyncFailed(childId, errorCode)
                                failedChildrenCount++
                            }
                        }

                        errorCode == "IDEMPOTENCY_CONFLICT" -> {
                            childRepository.markChildSyncFailed(childId, "IDEMPOTENCY_CONFLICT")
                            failedChildrenCount++
                        }

                        errorCode == "FORBIDDEN_REGION" -> {
                            childRepository.markChildSyncFailed(childId, "FORBIDDEN_REGION")
                            failedChildrenCount++
                        }

                        errorCode == "SERVER_ERROR" -> {
                            childRepository.handleChildTemporaryFailure(childId)
                        }

                        receiptStatus == "REJECTED" || receiptStatus == "CONFLICT" -> {
                            val errToSave = errorCode ?: if (receiptStatus == "CONFLICT") "CONFLICT" else "REJECTED"
                            childRepository.markChildSyncFailed(childId, errToSave)
                            failedChildrenCount++
                        }

                        else -> {
                            val errToSave = errorCode ?: receiptStatus
                            childRepository.markChildSyncFailed(childId, errToSave)
                            failedChildrenCount++
                        }
                    }
                }

                // 6. Proses respons skrining per item secara independen
                val screeningResultsMap = results.screenings.associateBy { it.entityId }
                for ((index, sentEntity) in pendingScreeningEntities.withIndex()) {
                    val screeningId = sentEntity.screeningId
                    val screeningResult: PushScreeningResultDto? = screeningResultsMap[screeningId]
                        ?: results.screenings.getOrNull(index)

                    if (screeningResult == null) {
                        screeningRepository.handleScreeningTemporaryFailure(screeningId)
                        continue
                    }

                    val receiptStatus = screeningResult.receiptStatus.uppercase()
                    val errorCode = screeningResult.errorCode

                    when {
                        receiptStatus == "ACCEPTED" || receiptStatus == "ALREADY_RECEIVED" -> {
                            // Termasuk ketika error_code == "QUEUE_ENQUEUE_FAILED"
                            screeningRepository.markScreeningSynced(screeningId, nowIso)
                            syncedScreeningsCount++
                        }

                        errorCode == "SERVER_ERROR" -> {
                            screeningRepository.handleScreeningTemporaryFailure(screeningId)
                        }

                        receiptStatus == "REJECTED" || receiptStatus == "CONFLICT" -> {
                            val errToSave = errorCode ?: if (receiptStatus == "CONFLICT") "CONFLICT" else "REJECTED"
                            screeningRepository.markScreeningSyncFailed(screeningId, errToSave)
                            failedScreeningsCount++
                        }

                        else -> {
                            val errToSave = errorCode ?: receiptStatus
                            screeningRepository.markScreeningSyncFailed(screeningId, errToSave)
                            failedScreeningsCount++
                        }
                    }
                }

                AppResult.Success(
                    PushSyncSummary(
                        processedChildrenCount = pendingChildEntities.size,
                        processedScreeningsCount = pendingScreeningEntities.size,
                        syncedChildrenCount = syncedChildrenCount,
                        syncedScreeningsCount = syncedScreeningsCount,
                        failedChildrenCount = failedChildrenCount,
                        failedScreeningsCount = failedScreeningsCount,
                    ),
                )
            }
        }
    }
}
