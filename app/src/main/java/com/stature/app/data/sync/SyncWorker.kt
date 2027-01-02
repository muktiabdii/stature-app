package com.stature.app.data.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.domain.usecase.CheckOperationalSyncPrerequisiteUseCase
import com.stature.app.domain.usecase.OperationalSyncPrerequisiteResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

private const val TAG = "SyncWorker"

/**
 * [CoroutineWorker] yang mengeksekusi siklus sinkronisasi data via [SyncManager] di background (Fase 6.3.1).
 *
 * Defense-in-depth (Checkpoint 7.2B & 7.2C): memeriksa seluruh prasyarat sinkronisasi operasional
 * (sesi `Active`, privacy consent per akun, readiness wilayah pengguna, dan tidak ada region mismatch)
 * sebelum memanggil [SyncManager].
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val syncManager: SyncManager,
    private val checkOperationalSyncPrerequisiteUseCase: CheckOperationalSyncPrerequisiteUseCase,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.i(TAG, "SyncWorker started (attempt: $runAttemptCount)")

        val prerequisite = checkOperationalSyncPrerequisiteUseCase()
        if (prerequisite !is OperationalSyncPrerequisiteResult.Ready) {
            Log.i(TAG, "SyncWorker aborted: operational sync prerequisite not met ($prerequisite).")
            return Result.failure()
        }

        return when (val syncResult = syncManager.sync()) {
            is SyncResult.Success -> {
                Log.i(TAG, "SyncWorker completed successfully: $syncResult")
                Result.success()
            }

            is SyncResult.Failure -> {
                val error = syncResult.error
                Log.w(TAG, "SyncWorker failed with error: $error")

                when (error) {
                    is NetworkError.Unauthorized,
                    is NetworkError.Forbidden,
                    -> {
                        Log.e(TAG, "Authentication/Authorization error ($error). Aborting WorkManager retries.")
                        Result.failure()
                    }

                    is NetworkError.NoConnectivity,
                    is NetworkError.Timeout,
                    is NetworkError.ServerError,
                    -> {
                        Log.i(TAG, "Temporary network/server failure ($error). Scheduling WorkManager retry.")
                        Result.retry()
                    }

                    is NetworkError.ClientError,
                    is NetworkError.Unknown,
                    -> {
                        Log.e(TAG, "Permanent client or unknown error ($error). Aborting WorkManager retries.")
                        Result.failure()
                    }
                }
            }

            is SyncResult.AlreadyRunning -> {
                Log.i(TAG, "SyncManager is already running. Scheduling WorkManager retry.")
                Result.retry()
            }
        }
    }
}
