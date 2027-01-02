package com.stature.app.data.sync

import android.util.Log
import androidx.room.withTransaction
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.dao.PendingServerChangeDao
import com.stature.app.data.local.dao.ScreeningDao
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.SessionAuthContext
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.usecase.CheckOperationalSyncPrerequisiteUseCase
import com.stature.app.domain.usecase.OperationalSyncPrerequisiteResult
import com.stature.app.domain.usecase.PullSyncSummary
import com.stature.app.domain.usecase.PullSyncUseCase
import com.stature.app.domain.usecase.PushSyncSummary
import com.stature.app.domain.usecase.PushSyncUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SyncManager"

/**
 * Orchestrator utama sinkronisasi offline-first aplikasi Stature (Fase 6.2.3).
 *
 * **Lock ordering (Checkpoint 7.2B.1):**
 * `syncMutex` (Level 2) → `SessionCommitBarrier` (Level 3) →
 * `Room transaction` (Level 4) → `SecureTokenStorage.lock` (Level 5).
 * `SessionCommitBarrier` TIDAK PERNAH ditahan melintasi HTTP request.
 */
@Singleton
class SyncManager @Inject constructor(
    private val pushSyncUseCase: PushSyncUseCase,
    private val pullSyncUseCase: PullSyncUseCase,
    private val localUserDao: LocalUserDao,
    private val sessionRepository: SessionRepository,
    private val checkOperationalSyncPrerequisiteUseCase: CheckOperationalSyncPrerequisiteUseCase,
    private val commitBarrier: SessionCommitBarrier,
    private val childDao: ChildDao,
    private val screeningDao: ScreeningDao,
    private val pendingServerChangeDao: PendingServerChangeDao,
    private val database: StatureDatabase,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
) {
    private val syncMutex = Mutex()

    /**
     * Jalankan siklus sinkronisasi lengkap secara asynchronous.
     *
     * Jika sinkronisasi sedang berjalan, pemanggilan ini mengembalikan [SyncResult.AlreadyRunning].
     */
    suspend fun sync(): SyncResult = withContext(dispatchers.io) {
        if (!syncMutex.tryLock()) {
            Log.i(TAG, "Sync already in progress. Skipping duplicate execution.")
            return@withContext SyncResult.AlreadyRunning
        }

        try {
            // 0 & 1. Tangkap konteks autentikasi dari SATU snapshot atomik & reset SYNCING tertinggal
            //        di bawah commitBarrier yang sama (OF-15 & OF-16).
            val authContext = commitBarrier.withLock {
                val ctx = captureActiveAuthContextLocked() ?: return@withLock null
                resetStuckSyncingData()
                ctx
            } ?: run {
                Log.i(TAG, "Sync aborted: session is not Active.")
                return@withContext SyncResult.Failure(
                    error = NetworkError.Unauthorized("Session is not active for sync."),
                )
            }

            Log.i(TAG, "Starting synchronization cycle...")

            // 2. Eksekusi PushSyncUseCase (HTTP di luar commitBarrier)
            var pushSummary: PushSyncSummary? = null
            when (val pushResult = pushSyncUseCase(expectedContext = authContext)) {
                is AppResult.Failure -> {
                    val error = pushResult.error
                    Log.w(TAG, "Push phase failed: $error")
                    if ((error is NetworkError.Unauthorized) || (error is NetworkError.Forbidden)) {
                        return@withContext SyncResult.Failure(error = error, pushSummary = null)
                    }
                    if ((error is NetworkError.NoConnectivity) || (error is NetworkError.Timeout)) {
                        return@withContext SyncResult.Failure(error = error, pushSummary = null)
                    }
                }
                is AppResult.Success -> {
                    pushSummary = pushResult.value
                    Log.i(TAG, "Push phase completed successfully: $pushSummary")
                }
            }

            // 3. Terapkan pending_server_changes di bawah commitBarrier
            val pendingAppliedCount = commitBarrier.withLock {
                if (!isContextStillActive(authContext)) return@withLock -1
                processPendingServerChanges(authContext)
            }
            if (pendingAppliedCount < 0) {
                Log.w(TAG, "Sync aborted after push phase due to session change/invalidation.")
                return@withContext SyncResult.Failure(
                    error = NetworkError.Unauthorized("Session invalidated after push phase."),
                    pushSummary = pushSummary,
                )
            }

            // 4. Eksekusi PullSyncUseCase (HTTP di luar commitBarrier)
            var pullSummary: PullSyncSummary? = null
            when (val pullResult = pullSyncUseCase(expectedContext = authContext)) {
                is AppResult.Failure -> {
                    val error = pullResult.error
                    Log.w(TAG, "Pull phase failed: $error")
                    return@withContext SyncResult.Failure(
                        error = error,
                        pushSummary = pushSummary,
                        pullSummary = null,
                    )
                }
                is AppResult.Success -> {
                    pullSummary = pullResult.value
                    Log.i(TAG, "Pull phase completed successfully: $pullSummary")
                }
            }

            Log.i(TAG, "Synchronization cycle finished successfully.")
            SyncResult.Success(
                pushSummary = pushSummary,
                pullSummary = pullSummary,
                pendingChangesAppliedCount = pendingAppliedCount,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected exception during synchronization cycle", e)
            SyncResult.Failure(
                error = NetworkError.Unknown(e),
            )
        } finally {
            syncMutex.unlock()
        }
    }

    /**
     * Validasi & tangkap [SessionAuthContext] dari SATU pembacaan [SessionSnapshot]
     * dan singleton `local_user` (OF-15 & OF-17).
     */
    private suspend fun captureActiveAuthContextLocked(): SessionAuthContext? {
        val snapshot = sessionRepository.readSessionSnapshot()
        if (snapshot.isTransitionInProgress || snapshot.hasCorruptedCredentials || snapshot.hasWorkRegionMismatch) {
            return null
        }
        val userId = snapshot.userId?.takeIf { it.isNotBlank() } ?: return null
        val localUser = localUserDao.getAll().singleOrNull() ?: return null
        if (userId != localUser.userId) return null
        val ownership = snapshot.dataOwnership
        if (ownership.state == DataOwnershipState.UNVERIFIED) return null
        if (ownership.state == DataOwnershipState.OWNED && ownership.ownerUserId != localUser.userId) return null
        if (!snapshot.isActiveFor(snapshot.generation, userId, clock.now())) return null
        if (checkOperationalSyncPrerequisiteUseCase() !is OperationalSyncPrerequisiteResult.Ready) return null
        return SessionAuthContext(generation = snapshot.generation, userId = userId)
    }

    private fun isContextStillActive(authContext: SessionAuthContext): Boolean {
        val snapshot = sessionRepository.readSessionSnapshot()
        return snapshot.isActiveFor(authContext.generation, authContext.userId, clock.now())
    }

    private suspend fun resetStuckSyncingData() {
        try {
            childDao.resetStuckSyncing()
            screeningDao.resetStuckSyncing()
            Log.i(TAG, "Stuck SYNCING records reset to PENDING.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reset stuck SYNCING data", e)
        }
    }

    private suspend fun processPendingServerChanges(authContext: SessionAuthContext): Int {
        val pendingChanges = pendingServerChangeDao.getAll()
        if (pendingChanges.isEmpty()) return 0

        var appliedCount = 0
        for (change in pendingChanges) {
            if (!isContextStillActive(authContext)) break
            try {
                database.withTransaction {
                    if (!isContextStillActive(authContext)) return@withTransaction
                    val localChild = childDao.getById(change.childId)
                    if ((localChild != null) && (localChild.syncStatus == SyncStatus.SYNCED)) {
                        if (isServerNewerOrEqual(change.serverUpdatedAt, localChild.updatedAt)) {
                            childDao.updateRecordStatus(change.childId, change.recordStatus.name)
                            pendingServerChangeDao.deleteByChildId(change.childId)
                            appliedCount++
                        } else {
                            pendingServerChangeDao.deleteByChildId(change.childId)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process pending server change for child ${change.childId}", e)
            }
        }
        return appliedCount
    }

    private fun isServerNewerOrEqual(serverTime: String, localTime: String): Boolean {
        return try {
            val serverInstant = java.time.Instant.parse(serverTime)
            val localInstant = java.time.Instant.parse(localTime)
            !serverInstant.isBefore(localInstant)
        } catch (_: Exception) {
            serverTime >= localTime
        }
    }
}
