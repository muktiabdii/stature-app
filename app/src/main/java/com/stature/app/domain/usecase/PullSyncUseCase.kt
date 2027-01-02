package com.stature.app.domain.usecase

import android.util.Log
import androidx.room.withTransaction
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.dao.SyncStateDao
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.local.entity.SyncStateEntity
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.mapper.toChildEntity
import com.stature.app.data.mapper.toPendingServerChangeDomain
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.data.remote.api.NetworkErrorMapper
import com.stature.app.data.remote.api.SyncApiService
import com.stature.app.data.remote.interceptor.SessionInvalidatedException
import com.stature.app.data.remote.interceptor.SessionRequestTag
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.domain.model.SessionAuthContext
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.SaveConflictResult
import com.stature.app.domain.repository.SessionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val TAG = "PullSyncUseCase"
private const val KEY_CHILDREN = "CHILDREN"

data class PullSyncSummary(
    val pagesProcessedCount: Int,
    val totalPulledProfilesCount: Int,
    val appliedSyncedProfilesCount: Int,
    val pendingServerChangesCount: Int,
)

/**
 * Use case untuk menarik (pull) pembaruan profil anak dari server (Fase 6.2.2).
 *
 * **Pengamanan sesi & konkurensi (Checkpoint 7.2B.1 / OF-15, OF-16):**
 * - HTTP call berjalan di luar [SessionCommitBarrier].
 * - Seluruh penerapan halaman dan pemajuan cursor di `sync_state` berjalan atomik
 *   di dalam `commitBarrier.withLock { database.withTransaction { ... } }`, sehingga
 *   transisi sesi tidak dapat menyisip di antara validasi dan commit halaman.
 */
class PullSyncUseCase @Inject constructor(
    private val syncApiService: SyncApiService,
    private val database: StatureDatabase,
    private val childDao: ChildDao,
    private val localUserDao: LocalUserDao,
    private val syncStateDao: SyncStateDao,
    private val childRepository: ChildRepository,
    private val sessionRepository: SessionRepository,
    private val commitBarrier: SessionCommitBarrier,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
) {

    suspend operator fun invoke(
        expectedContext: SessionAuthContext? = null,
    ): AppResult<PullSyncSummary, NetworkError> = withContext(dispatchers.io) {
        val initData = commitBarrier.withLock {
            val activeUser = localUserDao.getAll().singleOrNull() ?: return@withLock null
            val snapshot = sessionRepository.readSessionSnapshot()
            val generation = expectedContext?.generation ?: snapshot.generation
            val userId = expectedContext?.userId ?: activeUser.userId
            if (userId != activeUser.userId || !snapshot.isActiveFor(generation, userId, clock.now())) {
                return@withLock null
            }
            val initialCursor = syncStateDao.getByKey(KEY_CHILDREN)?.pullCursor
            PullInitData(
                authContext = SessionAuthContext(generation = generation, userId = userId),
                workRegionCode = activeUser.workRegionCode,
                initialCursor = initialCursor,
            )
        } ?: return@withContext AppResult.Failure(
            NetworkError.Unauthorized("Session is not active for pull sync."),
        )

        val authContext = initData.authContext
        val workRegionCode = initData.workRegionCode
        var currentCursor: String? = initData.initialCursor

        var pagesProcessedCount = 0
        var totalPulledProfilesCount = 0
        var appliedSyncedProfilesCount = 0
        var pendingServerChangesCount = 0
        var hasMore = true

        while (hasMore) {
            if (!isContextStillActive(authContext)) {
                return@withContext AppResult.Failure(
                    NetworkError.Unauthorized("Session invalidated before pull page request."),
                )
            }

            // HTTP request TANPA menahan commitBarrier
            val networkResult = NetworkErrorMapper.safeCall {
                syncApiService.pullChildren(
                    cursor = currentCursor,
                    expectedSession = SessionRequestTag.from(authContext),
                )
            }

            when (networkResult) {
                is AppResult.Failure -> {
                    Log.w(TAG, "Pull HTTP request failed for cursor '$currentCursor': ${networkResult.error}")
                    return@withContext AppResult.Failure(networkResult.error)
                }

                is AppResult.Success -> {
                    val responseBody = networkResult.value
                    val pulledItems = responseBody.data
                    val nextCursor = responseBody.nextCursor
                    val serverHasMore = responseBody.hasMore

                    val receivedAt = clock.now().toString()
                    var pageAppliedSyncedCount = 0
                    var pagePendingChangesCount = 0

                    val pageResult = try {
                        commitBarrier.withLock {
                            if (!isContextStillActive(authContext)) {
                                throw SessionInvalidatedException("Session changed before pull transaction.")
                            }

                            database.withTransaction {
                                if (!isContextStillActive(authContext)) {
                                    throw SessionInvalidatedException("Session changed during pull transaction.")
                                }

                                for (dto in pulledItems) {
                                    val existingLocalChild = childDao.getById(dto.childId)

                                    when {
                                        existingLocalChild == null -> {
                                            childDao.upsert(
                                                dto.toChildEntity(
                                                    workRegionCode = workRegionCode,
                                                    receivedAt = receivedAt,
                                                ),
                                            )
                                            pageAppliedSyncedCount++
                                        }

                                        existingLocalChild.syncStatus == SyncStatus.SYNCED -> {
                                            childDao.upsert(
                                                existingLocalChild.copy(
                                                    name = dto.name,
                                                    dateOfBirth = dto.dateOfBirth,
                                                    gender = GenderEntity.valueOf(dto.gender),
                                                    address = dto.address,
                                                    recordStatus = RecordStatus.valueOf(dto.recordStatus),
                                                    updatedAt = dto.updatedAt,
                                                    syncedAt = receivedAt,
                                                    syncStatus = SyncStatus.SYNCED,
                                                    pendingChangeId = null,
                                                    serverVersion = dto.serverVersion,
                                                ),
                                            )
                                            pageAppliedSyncedCount++
                                        }

                                        else -> {
                                            val snapshotChange = dto.toPendingServerChangeDomain(receivedAt)
                                            val saveResult = childRepository.saveConflictSnapshotAndMarkConflict(
                                                snapshot = snapshotChange,
                                                errorCode = "PULL_CONFLICT",
                                            )
                                            when (saveResult) {
                                                SaveConflictResult.SUCCESS -> pagePendingChangesCount++
                                                SaveConflictResult.REJECTED -> {
                                                    val expectedChangeId = existingLocalChild.pendingChangeId
                                                    if (existingLocalChild.syncStatus == SyncStatus.SYNCING && expectedChangeId != null) {
                                                        childRepository.revertSyncingChildToPendingIfMatching(
                                                            childId = dto.childId,
                                                            expectedChangeId = expectedChangeId,
                                                        )
                                                    }
                                                }
                                                SaveConflictResult.CHILD_NOT_FOUND -> Unit
                                            }
                                        }
                                    }
                                }

                                if (!isContextStillActive(authContext)) {
                                    throw SessionInvalidatedException("Session changed before advancing pull cursor.")
                                }

                                syncStateDao.upsert(
                                    SyncStateEntity(
                                        syncKey = KEY_CHILDREN,
                                        pullCursor = nextCursor,
                                        lastSuccessfulSyncAt = receivedAt,
                                    ),
                                )
                            }
                        }
                        null
                    } catch (e: SessionInvalidatedException) {
                        Log.w(TAG, "Pull transaction rolled back due to session invalidation.")
                        AppResult.Failure(NetworkError.Unauthorized(e.message ?: "Session invalidated during pull."))
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Log.e(TAG, "Database transaction failed during pull page processing", e)
                        AppResult.Failure(NetworkError.Unknown(e))
                    }

                    if (pageResult != null) {
                        return@withContext pageResult
                    }

                    pagesProcessedCount++
                    totalPulledProfilesCount += pulledItems.size
                    appliedSyncedProfilesCount += pageAppliedSyncedCount
                    pendingServerChangesCount += pagePendingChangesCount

                    currentCursor = nextCursor
                    hasMore = serverHasMore && !nextCursor.isNullOrBlank()
                }
            }
        }

        AppResult.Success(
            PullSyncSummary(
                pagesProcessedCount = pagesProcessedCount,
                totalPulledProfilesCount = totalPulledProfilesCount,
                appliedSyncedProfilesCount = appliedSyncedProfilesCount,
                pendingServerChangesCount = pendingServerChangesCount,
            ),
        )
    }

    private fun isContextStillActive(authContext: SessionAuthContext): Boolean {
        val snapshot = sessionRepository.readSessionSnapshot()
        return snapshot.isActiveFor(authContext.generation, authContext.userId, clock.now())
    }

    private data class PullInitData(
        val authContext: SessionAuthContext,
        val workRegionCode: String,
        val initialCursor: String?,
    )
}
