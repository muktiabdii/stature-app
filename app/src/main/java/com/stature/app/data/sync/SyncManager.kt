package com.stature.app.data.sync

import android.util.Log
import androidx.room.withTransaction
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.PendingServerChangeDao
import com.stature.app.data.local.dao.ScreeningDao
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.domain.usecase.PullSyncSummary
import com.stature.app.domain.usecase.PullSyncUseCase
import com.stature.app.domain.usecase.PushSyncSummary
import com.stature.app.domain.usecase.PushSyncUseCase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SyncManager"

/**
 * Orchestrator utama sinkronisasi offline-first aplikasi Stature (Fase 6.2.3).
 *
 * Bertanggung jawab mengorkestrasi alur sinkronisasi lengkap:
 * 1. Reset status SYNCING yang tertinggal dari sesi sebelumnya.
 * 2. Push data lokal PENDING ke server ([PushSyncUseCase]).
 * 3. Terapkan `pending_server_changes` untuk profil yang sudah `SYNCED`.
 * 4. Pull data profil dari server ([PullSyncUseCase]).
 * 5. Mencegah eksekusi bersamaan via [Mutex].
 */
@Singleton
class SyncManager @Inject constructor(
    private val pushSyncUseCase: PushSyncUseCase,
    private val pullSyncUseCase: PullSyncUseCase,
    private val childDao: ChildDao,
    private val screeningDao: ScreeningDao,
    private val pendingServerChangeDao: PendingServerChangeDao,
    private val database: StatureDatabase,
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
            Log.i(TAG, "Starting synchronization cycle...")

            // 1. Reset status SYNCING yang tertinggal saat startup/restart
            resetStuckSyncingData()

            // 2. Eksekusi PushSyncUseCase
            var pushSummary: PushSyncSummary? = null
            when (val pushResult = pushSyncUseCase()) {
                is AppResult.Failure -> {
                    val error = pushResult.error
                    Log.w(TAG, "Push phase failed: $error")
                    // Jika 401/403 (unauthorized/forbidden), langsung hentikan sync
                    if ((error is NetworkError.Unauthorized) || (error is NetworkError.Forbidden)) {
                        return@withContext SyncResult.Failure(error = error, pushSummary = null)
                    }
                    // Jika error jaringan total (NoConnectivity / Timeout), hentikan proses sync
                    if ((error is NetworkError.NoConnectivity) || (error is NetworkError.Timeout)) {
                        return@withContext SyncResult.Failure(error = error, pushSummary = null)
                    }
                }
                is AppResult.Success -> {
                    pushSummary = pushResult.value
                    Log.i(TAG, "Push phase completed successfully: $pushSummary")
                }
            }

            // 3. Terapkan pending_server_changes yang sudah aman (profil lokal berstatus SYNCED)
            val pendingAppliedCount = processPendingServerChanges()

            // 4. Eksekusi PullSyncUseCase
            var pullSummary: PullSyncSummary? = null
            when (val pullResult = pullSyncUseCase()) {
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
     * Reset entitas yang tertinggal dalam status SYNCING menjadi PENDING.
     */
    private suspend fun resetStuckSyncingData() {
        try {
            childDao.resetStuckSyncing()
            screeningDao.resetStuckSyncing()
            Log.i(TAG, "Stuck SYNCING records reset to PENDING.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to reset stuck SYNCING data", e)
        }
    }

    /**
     * Proses dan terapkan perubahan server yang tertunda di `pending_server_changes`.
     *
     * Hanya profil lokal yang sudah berstatus `SYNCED` yang diperbarui `record_status`-nya,
     * dengan syarat timestamp `server_updated_at` tidak lebih tua daripada `updated_at` lokal.
     * Jika `server_updated_at` lebih tua, baris tertunda dianggap kedaluwarsa dan dihapus.
     * Profil lokal yang `PENDING`, `SYNCING`, atau `FAILED` TIDAK ditimpa dan barisnya tetap disimpan.
     */
    private suspend fun processPendingServerChanges(): Int {
        val pendingChanges = pendingServerChangeDao.getAll()
        if (pendingChanges.isEmpty()) return 0

        var appliedCount = 0

        for (change in pendingChanges) {
            try {
                database.withTransaction {
                    val localChild = childDao.getById(change.childId)
                    if ((localChild != null) && (localChild.syncStatus == SyncStatus.SYNCED)) {
                        if (isServerNewerOrEqual(change.serverUpdatedAt, localChild.updatedAt)) {
                            // Versi server lebih baru atau sama -> terapkan record_status
                            childDao.updateRecordStatus(change.childId, change.recordStatus.name)
                            pendingServerChangeDao.deleteByChildId(change.childId)
                            appliedCount++
                            Log.i(
                                TAG,
                                "Applied pending server change record_status=${change.recordStatus} for synced child ${change.childId}",
                            )
                        } else {
                            // Versi server lebih tua -> kedaluwarsa, hapus baris tertunda tanpa mengubah profil lokal
                            pendingServerChangeDao.deleteByChildId(change.childId)
                            Log.i(
                                TAG,
                                "Deleted expired pending server change for child ${change.childId} (server=${change.serverUpdatedAt}, local=${localChild.updatedAt})",
                            )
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
