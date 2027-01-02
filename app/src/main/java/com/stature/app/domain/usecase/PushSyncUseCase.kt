package com.stature.app.domain.usecase

import android.util.Log
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.dao.ScreeningDao
import com.stature.app.data.mapper.toPendingServerChangeDomain
import com.stature.app.data.mapper.toPushDto
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.data.remote.api.NetworkErrorMapper
import com.stature.app.data.remote.api.SyncApiService
import com.stature.app.data.remote.dto.PushChildResultDto
import com.stature.app.data.remote.dto.PushScreeningResultDto
import com.stature.app.data.remote.dto.PushSyncRequestDto
import com.stature.app.data.remote.interceptor.SessionRequestTag
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.domain.model.SessionAuthContext
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.SaveConflictResult
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.repository.SessionRepository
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
 *
 * **Pengamanan sesi & konkurensi (Checkpoint 7.2B.1 / OF-15, OF-16):**
 * - Seluruh bagian klaim `SYNCING`, penerapan hasil, failure loop, dan recovery
 *   berada di bawah [SessionCommitBarrier] (TIDAK pernah ditahan selama HTTP request).
 * - Seluruh mutasi child/screening bersifat kondisional terhadap status `SYNCING`
 *   (dan `pending_change_id` untuk profil anak); affected rows == 0 diperlakukan
 *   sebagai stale no-op yang aman (bukan false success).
 */
class PushSyncUseCase @Inject constructor(
    private val syncApiService: SyncApiService,
    private val childDao: ChildDao,
    private val screeningDao: ScreeningDao,
    private val localUserDao: LocalUserDao,
    private val childRepository: ChildRepository,
    private val screeningRepository: ScreeningRepository,
    private val sessionRepository: SessionRepository,
    private val commitBarrier: SessionCommitBarrier,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
) {

    suspend operator fun invoke(
        expectedContext: SessionAuthContext? = null,
    ): AppResult<PushSyncSummary, NetworkError> = withContext(dispatchers.io) {
        // 1. Validasi sesi & klaim item PENDING -> SYNCING di bawah commitBarrier
        val claimResult = commitBarrier.withLock {
            val authContext = resolveAndValidateAuthContext(expectedContext)
                ?: return@withLock null

            val pendingChildren = childDao.getPendingSync(MAX_CHILD_PUSH_BATCH)
            val pendingScreenings = screeningDao.getPendingSync(MAX_SCREENING_PUSH_BATCH)

            val claimedChildren = pendingChildren.mapNotNull { entity ->
                val changeId = entity.pendingChangeId ?: return@mapNotNull null
                if (childRepository.claimChildForSync(entity.childId, changeId)) {
                    ClaimedChild(entity = entity, expectedChangeId = changeId)
                } else {
                    null
                }
            }
            val claimedScreenings = pendingScreenings.filter { entity ->
                screeningRepository.claimScreeningForSync(entity.screeningId)
            }

            ClaimBatch(
                authContext = authContext,
                children = claimedChildren,
                screenings = claimedScreenings,
            )
        } ?: return@withContext AppResult.Failure(
            NetworkError.Unauthorized("Session is not active for push sync."),
        )

        val authContext = claimResult.authContext
        val claimedChildren = claimResult.children
        val claimedScreenings = claimResult.screenings

        if (claimedChildren.isEmpty() && claimedScreenings.isEmpty()) {
            return@withContext AppResult.Success(
                PushSyncSummary(0, 0, 0, 0, 0, 0),
            )
        }

        // 2. Susun DTO request push
        val requestPayload = PushSyncRequestDto(
            children = claimedChildren.map { it.entity.toPushDto() },
            screenings = claimedScreenings.map { it.toPushDto() },
        )

        // 3. Eksekusi HTTP POST sync/push TANPA menahan commitBarrier
        val networkResult = NetworkErrorMapper.safeCall {
            syncApiService.pushSync(
                request = requestPayload,
                expectedSession = SessionRequestTag.from(authContext),
            )
        }

        // 4. Proses hasil / recovery di bawah commitBarrier
        when (networkResult) {
            is AppResult.Failure -> {
                val error = networkResult.error
                Log.w(TAG, "Push HTTP request failed: $error")

                val invalidatedDuringFailure = commitBarrier.withLock {
                    val sessionInvalidated = (error is NetworkError.Unauthorized) ||
                        (error is NetworkError.Forbidden) ||
                        !isContextStillActive(authContext)

                    if (sessionInvalidated) {
                        revertClaimedItems(claimedChildren, claimedScreenings)
                        true
                    } else {
                        for (child in claimedChildren) {
                            if (!isContextStillActive(authContext)) {
                                revertClaimedItems(claimedChildren, claimedScreenings)
                                return@withLock true
                            }
                            childRepository.handleChildTemporaryFailureIfMatching(
                                childId = child.entity.childId,
                                expectedChangeId = child.expectedChangeId,
                            )
                        }
                        for (screening in claimedScreenings) {
                            if (!isContextStillActive(authContext)) {
                                revertClaimedItems(emptyList(), claimedScreenings)
                                return@withLock true
                            }
                            screeningRepository.handleScreeningTemporaryFailureIfSyncing(
                                screeningId = screening.screeningId,
                            )
                        }
                        false
                    }
                }

                AppResult.Failure(
                    if (invalidatedDuringFailure && error !is NetworkError.Unauthorized && error !is NetworkError.Forbidden) {
                        NetworkError.Unauthorized("Session changed during push sync.")
                    } else {
                        error
                    },
                )
            }

            is AppResult.Success -> {
                val response = networkResult.value
                val results = response.results
                val nowIso = clock.now().toString()

                commitBarrier.withLock {
                    if (!isContextStillActive(authContext)) {
                        Log.w(TAG, "Push response ignored because session changed or invalidated.")
                        revertClaimedItems(claimedChildren, claimedScreenings)
                        return@withLock AppResult.Failure(
                            NetworkError.Unauthorized("Session changed before applying push response."),
                        )
                    }

                    var syncedChildrenCount = 0
                    var failedChildrenCount = 0
                    var syncedScreeningsCount = 0
                    var failedScreeningsCount = 0

                    // 5. Proses respons profil anak per item dengan conditional update
                    val childResultsMap = results.children.associateBy { it.entityId }
                    for ((index, claimed) in claimedChildren.withIndex()) {
                        if (!isContextStillActive(authContext)) {
                            revertClaimedItems(
                                children = claimedChildren.subList(index, claimedChildren.size),
                                screenings = claimedScreenings,
                            )
                            return@withLock AppResult.Failure(
                                NetworkError.Unauthorized("Session changed while applying child push results."),
                            )
                        }

                        val childId = claimed.entity.childId
                        val expectedChangeId = claimed.expectedChangeId
                        val childResult: PushChildResultDto? = childResultsMap[childId]
                            ?: results.children.getOrNull(index)

                        if (childResult == null) {
                            childRepository.handleChildTemporaryFailureIfMatching(childId, expectedChangeId)
                            continue
                        }

                        // Pastikan response change_id cocok dengan perubahan yang benar-benar diklaim
                        if (childResult.changeId == null || childResult.changeId != expectedChangeId) {
                            Log.i(
                                TAG,
                                "Ignored push response for child $childId due to change_id mismatch (sent=${childResult.changeId}, claimed=$expectedChangeId)",
                            )
                            continue
                        }

                        val receiptStatus = childResult.receiptStatus.uppercase()
                        val errorCode = childResult.errorCode

                        when {
                            receiptStatus == "ACCEPTED" || receiptStatus == "ALREADY_RECEIVED" -> {
                                val responseVer = childResult.serverVersion
                                if (responseVer != null && responseVer > 0L) {
                                    val updated = childRepository.markChildSyncedIfMatching(
                                        childId = childId,
                                        expectedChangeId = expectedChangeId,
                                        syncedAt = nowIso,
                                        serverVersion = responseVer,
                                    )
                                    if (updated) {
                                        syncedChildrenCount++
                                    } else {
                                        Log.i(TAG, "Skipped stale markSynced for child $childId (0 rows affected).")
                                    }
                                } else {
                                    Log.w(
                                        TAG,
                                        "Push result ACCEPTED for child $childId but serverVersion is missing/non-positive ($responseVer).",
                                    )
                                    childRepository.handleChildTemporaryFailureIfMatching(childId, expectedChangeId)
                                }
                            }

                            errorCode == "VERSION_CONFLICT" || errorCode == "BASE_VERSION_REQUIRED" -> {
                                val serverRecord = childResult.serverRecord
                                if (serverRecord != null && serverRecord.serverVersion > 0L && serverRecord.childId == childId) {
                                    val snapshot = serverRecord.toPendingServerChangeDomain(nowIso)
                                    val saveResult = childRepository.saveConflictSnapshotForSyncingChild(
                                        snapshot = snapshot,
                                        expectedChangeId = expectedChangeId,
                                        errorCode = errorCode,
                                    )
                                    when (saveResult) {
                                        SaveConflictResult.SUCCESS -> failedChildrenCount++
                                        SaveConflictResult.REJECTED -> {
                                            val failed = childRepository.markChildSyncFailedIfMatching(
                                                childId,
                                                expectedChangeId,
                                                errorCode,
                                            )
                                            if (failed) failedChildrenCount++
                                        }
                                        SaveConflictResult.CHILD_NOT_FOUND -> Unit
                                    }
                                } else {
                                    val failed = childRepository.markChildSyncFailedIfMatching(
                                        childId,
                                        expectedChangeId,
                                        errorCode,
                                    )
                                    if (failed) failedChildrenCount++
                                }
                            }

                            errorCode == "IDEMPOTENCY_CONFLICT" -> {
                                if (childRepository.markChildSyncFailedIfMatching(childId, expectedChangeId, "IDEMPOTENCY_CONFLICT")) {
                                    failedChildrenCount++
                                }
                            }

                            errorCode == "FORBIDDEN_REGION" -> {
                                if (childRepository.markChildSyncFailedIfMatching(childId, expectedChangeId, "FORBIDDEN_REGION")) {
                                    failedChildrenCount++
                                }
                            }

                            errorCode == "SERVER_ERROR" -> {
                                childRepository.handleChildTemporaryFailureIfMatching(childId, expectedChangeId)
                            }

                            receiptStatus == "REJECTED" || receiptStatus == "CONFLICT" -> {
                                val errToSave = errorCode ?: if (receiptStatus == "CONFLICT") "CONFLICT" else "REJECTED"
                                if (childRepository.markChildSyncFailedIfMatching(childId, expectedChangeId, errToSave)) {
                                    failedChildrenCount++
                                }
                            }

                            else -> {
                                val errToSave = errorCode ?: receiptStatus
                                if (childRepository.markChildSyncFailedIfMatching(childId, expectedChangeId, errToSave)) {
                                    failedChildrenCount++
                                }
                            }
                        }
                    }

                    // 6. Proses respons skrining per item dengan conditional update
                    val screeningResultsMap = results.screenings.associateBy { it.entityId }
                    for ((index, sentEntity) in claimedScreenings.withIndex()) {
                        if (!isContextStillActive(authContext)) {
                            revertClaimedItems(
                                children = emptyList(),
                                screenings = claimedScreenings.subList(index, claimedScreenings.size),
                            )
                            return@withLock AppResult.Failure(
                                NetworkError.Unauthorized("Session changed while applying screening push results."),
                            )
                        }

                        val screeningId = sentEntity.screeningId
                        val screeningResult: PushScreeningResultDto? = screeningResultsMap[screeningId]
                            ?: results.screenings.getOrNull(index)

                        if (screeningResult == null) {
                            screeningRepository.handleScreeningTemporaryFailureIfSyncing(screeningId)
                            continue
                        }

                        val receiptStatus = screeningResult.receiptStatus.uppercase()
                        val errorCode = screeningResult.errorCode

                        when {
                            receiptStatus == "ACCEPTED" || receiptStatus == "ALREADY_RECEIVED" -> {
                                // Termasuk ketika error_code == "QUEUE_ENQUEUE_FAILED"
                                val updated = screeningRepository.markScreeningSyncedIfSyncing(screeningId, nowIso)
                                if (updated) {
                                    syncedScreeningsCount++
                                } else {
                                    Log.i(TAG, "Skipped stale markSynced for screening $screeningId (0 rows affected).")
                                }
                            }

                            errorCode == "SERVER_ERROR" -> {
                                screeningRepository.handleScreeningTemporaryFailureIfSyncing(screeningId)
                            }

                            receiptStatus == "REJECTED" || receiptStatus == "CONFLICT" -> {
                                val errToSave = errorCode ?: if (receiptStatus == "CONFLICT") "CONFLICT" else "REJECTED"
                                if (screeningRepository.markScreeningSyncFailedIfSyncing(screeningId, errToSave)) {
                                    failedScreeningsCount++
                                }
                            }

                            else -> {
                                val errToSave = errorCode ?: receiptStatus
                                if (screeningRepository.markScreeningSyncFailedIfSyncing(screeningId, errToSave)) {
                                    failedScreeningsCount++
                                }
                            }
                        }
                    }

                    AppResult.Success(
                        PushSyncSummary(
                            processedChildrenCount = claimedChildren.size,
                            processedScreeningsCount = claimedScreenings.size,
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

    private suspend fun revertClaimedItems(
        children: List<ClaimedChild>,
        screenings: List<com.stature.app.data.local.entity.ScreeningEntity>,
    ) {
        for (child in children) {
            childRepository.revertSyncingChildToPendingIfMatching(
                childId = child.entity.childId,
                expectedChangeId = child.expectedChangeId,
            )
        }
        for (screening in screenings) {
            screeningRepository.revertSyncingScreeningToPendingIfSyncing(screening.screeningId)
        }
    }

    private suspend fun resolveAndValidateAuthContext(
        expectedContext: SessionAuthContext?,
    ): SessionAuthContext? {
        val localUser = localUserDao.getAll().singleOrNull() ?: return null
        val snapshot = sessionRepository.readSessionSnapshot()
        val generation = expectedContext?.generation ?: snapshot.generation
        val userId = expectedContext?.userId ?: localUser.userId
        if (userId != localUser.userId) return null
        return if (snapshot.isActiveFor(generation, userId, clock.now())) {
            SessionAuthContext(generation = generation, userId = userId)
        } else {
            null
        }
    }

    private fun isContextStillActive(authContext: SessionAuthContext): Boolean {
        val snapshot = sessionRepository.readSessionSnapshot()
        return snapshot.isActiveFor(authContext.generation, authContext.userId, clock.now())
    }

    private data class ClaimedChild(
        val entity: com.stature.app.data.local.entity.ChildEntity,
        val expectedChangeId: String,
    )

    private data class ClaimBatch(
        val authContext: SessionAuthContext,
        val children: List<ClaimedChild>,
        val screenings: List<com.stature.app.data.local.entity.ScreeningEntity>,
    )
}
