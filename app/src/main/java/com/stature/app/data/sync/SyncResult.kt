package com.stature.app.data.sync

import com.stature.app.data.remote.api.NetworkError
import com.stature.app.domain.usecase.PullSyncSummary
import com.stature.app.domain.usecase.PushSyncSummary

/**
 * Hasil eksekusi siklus sinkronisasi oleh [SyncManager].
 */
sealed class SyncResult {

    /** Sinkronisasi berhasil diselesaikan. */
    data class Success(
        val pushSummary: PushSyncSummary?,
        val pullSummary: PullSyncSummary?,
        val pendingChangesAppliedCount: Int,
    ) : SyncResult()

    /** Sinkronisasi gagal pada salah satu tahapan utama. */
    data class Failure(
        val error: NetworkError,
        val pushSummary: PushSyncSummary? = null,
        val pullSummary: PullSyncSummary? = null,
    ) : SyncResult()

    /** Eksekusi diabaikan karena siklus sinkronisasi lain sedang berjalan. */
    data object AlreadyRunning : SyncResult()
}
