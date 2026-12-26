package com.stature.app.data.sync

import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.stature.app.domain.sync.SyncTrigger
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SyncScheduler"
internal const val UNIQUE_PERIODIC_SYNC_WORK_NAME = "stature_periodic_sync_work"
internal const val UNIQUE_ONE_TIME_SYNC_WORK_NAME = "stature_one_time_sync_work"

/** Minimum interval untuk periodic work di WorkManager adalah 15 menit. */
private const val DEFAULT_PERIODIC_INTERVAL_MINUTES = 15L

/**
 * Pengelola penjadwalan background sync menggunakan WorkManager (Fase 6.3.2).
 *
 * Mengatur:
 * 1. Periodic sync (interval minimum 15 menit, `ExistingPeriodicWorkPolicy.KEEP`, constraint `NetworkType.CONNECTED`).
 * 2. One-time sync (manual/triggered sync, `ExistingWorkPolicy.APPEND_OR_REPLACE`, constraint `NetworkType.CONNECTED`).
 * 3. Pembatalan periodic sync & one-time sync.
 */
@Singleton
class SyncScheduler @Inject constructor(
    private val workManager: WorkManager,
) : SyncTrigger {

    /**
     * Menjadwalkan sinkronisasi berkala (periodic sync) dengan interval minimum 15 menit
     * dan syarat koneksi jaringan terhubung.
     *
     * Menggunakan [ExistingPeriodicWorkPolicy.KEEP] agar pekerjaan yang sudah terjadwal tidak di-reset.
     */
    fun schedulePeriodicSync(intervalMinutes: Long = DEFAULT_PERIODIC_INTERVAL_MINUTES) {
        val safeInterval = intervalMinutes.coerceAtLeast(DEFAULT_PERIODIC_INTERVAL_MINUTES)

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicWorkRequest = PeriodicWorkRequestBuilder<SyncWorker>(
            repeatInterval = safeInterval,
            repeatIntervalTimeUnit = TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicWorkRequest,
        )

        Log.i(TAG, "Scheduled periodic sync every $safeInterval minutes (policy: KEEP).")
    }

    /**
     * Memicu sinkronisasi satu kali (one-time sync) secara instan saat jaringan terhubung.
     *
     * Menggunakan [ExistingWorkPolicy.APPEND_OR_REPLACE] agar jika ada one-time sync yang sedang mengantre
     * atau berjalan, pekerjaan yang sedang aktif tidak membatalkan dirinya sendiri, dan permintaan sync baru
     * akan diantrekan secara aman tanpa membatalkan pekerjaan yang sedang berjalan.
     */
    override fun triggerOneTimeSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val oneTimeWorkRequest = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniqueWork(
            UNIQUE_ONE_TIME_SYNC_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            oneTimeWorkRequest,
        )

        Log.i(TAG, "Triggered one-time sync (policy: APPEND_OR_REPLACE).")
    }

    /**
     * Membatalkan penjadwalan sinkronisasi berkala (periodic sync).
     */
    fun cancelPeriodicSync() {
        workManager.cancelUniqueWork(UNIQUE_PERIODIC_SYNC_WORK_NAME)
        Log.i(TAG, "Canceled periodic sync.")
    }

    /**
     * Membatalkan semua pekerjaan sinkronisasi (periodic & one-time).
     */
    fun cancelAllSyncWork() {
        workManager.cancelUniqueWork(UNIQUE_PERIODIC_SYNC_WORK_NAME)
        workManager.cancelUniqueWork(UNIQUE_ONE_TIME_SYNC_WORK_NAME)
        Log.i(TAG, "Canceled all sync work.")
    }
}
