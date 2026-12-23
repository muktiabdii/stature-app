package com.stature.app.data.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.stature.app.data.remote.api.NetworkError
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

private const val TAG = "SyncWorker"

/**
 * [CoroutineWorker] yang mengeksekusi siklus sinkronisasi data via [SyncManager] di background (Fase 6.3.1).
 *
 * Diinjeksi menggunakan Hilt via [@HiltWorker] dan [@AssistedInject].
 * Memetakan [SyncResult] ke WorkManager [Result] (Success, Retry, Failure).
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val syncManager: SyncManager,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.i(TAG, "SyncWorker started (attempt: $runAttemptCount)")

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
                        // Error autentikasi / otorisasi: hentikan retry otomatis WorkManager
                        Log.e(TAG, "Authentication/Authorization error ($error). Aborting WorkManager retries.")
                        Result.failure()
                    }

                    is NetworkError.NoConnectivity,
                    is NetworkError.Timeout,
                    is NetworkError.ServerError,
                    -> {
                        // Error jaringan sementara / gangguan server: retry via WorkManager backoff
                        Log.i(TAG, "Temporary network/server failure ($error). Scheduling WorkManager retry.")
                        Result.retry()
                    }

                    is NetworkError.ClientError,
                    is NetworkError.Unknown,
                    -> {
                        // Error client 4xx lainnya atau error tak terduga: hentikan retry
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
