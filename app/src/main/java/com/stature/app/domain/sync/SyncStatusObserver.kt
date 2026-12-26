package com.stature.app.domain.sync

import kotlinx.coroutines.flow.Flow

/**
 * Snapshot status pekerjaan sinkronisasi background (read-only).
 */
data class SyncWorkState(
    val isRunning: Boolean = false,
    val isOneTimeEnqueued: Boolean = false,
)

/**
 * Abstraksi pemantau status pekerjaan sinkronisasi dan metadata waktu sinkronisasi terakhir.
 */
interface SyncStatusObserver {

    /**
     * Memancarkan status aktif pekerjaan sinkronisasi background secara reaktif.
     */
    val syncWorkState: Flow<SyncWorkState>

    /**
     * Mengembalikan waktu pull profil anak terakhir yang berhasil (ISO 8601 UTC),
     * atau `null` jika belum pernah berhasil.
     */
    suspend fun getLastChildrenPullSyncAt(): String?
}
