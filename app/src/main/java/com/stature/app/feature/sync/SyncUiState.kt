package com.stature.app.feature.sync

import com.stature.app.core.common.util.DateTimeUtils

/**
 * Jenis entitas lokal dalam antrean sinkronisasi.
 */
enum class SyncEntityType {
    CHILD,
    SCREENING,
}

/**
 * Status sinkronisasi item yang ditampilkan pada antrean layar Kirim Data.
 *
 * `CONFLICT` dipisahkan secara tegas dari `FAILED` sesuai aturan OCC.
 */
enum class SyncItemStatus {
    PENDING,
    SYNCING,
    FAILED,
    CONFLICT,
}

/**
 * Item representasi antrean sinkronisasi untuk UI Kirim Data.
 *
 * Seluruh nilai berasal langsung dari model domain `Child` atau `Screening`.
 */
data class SyncQueueItem(
    val key: String,
    val entityType: SyncEntityType,
    val entityId: String,
    val childName: String,
    val timestampIso: String?,
    val status: SyncItemStatus,
    val lastSyncError: String?,
) {
    /** Waktu yang diformat dalam bahasa Indonesia, atau `null` jika tidak tersedia/valid. */
    val formattedTimestamp: String?
        get() = DateTimeUtils.formatIndonesianDateTime(timestampIso)
}

/**
 * UI State untuk layar utama sinkronisasi data (Kirim Data).
 */
data class SyncUiState(
    val isLoading: Boolean = true,
    val isOnline: Boolean = true,
    val isSyncing: Boolean = false,
    val pendingCount: Int = 0,
    val syncingCount: Int = 0,
    val failedCount: Int = 0,
    val conflictCount: Int = 0,
    val conflictItems: List<SyncQueueItem> = emptyList(),
    val failedItems: List<SyncQueueItem> = emptyList(),
    val syncingItems: List<SyncQueueItem> = emptyList(),
    val pendingItems: List<SyncQueueItem> = emptyList(),
    val lastSuccessfulSyncAt: String? = null,
    val errorMessage: String? = null,
    val hasEnqueueError: Boolean = false,
    val hasRetryError: Boolean = false,
    val selectedFailedItem: SyncQueueItem? = null,
    val isRetryingFailedItem: Boolean = false,
) {
    /** Benar hanya jika tidak ada item PENDING, SYNCING, FAILED, maupun CONFLICT. */
    val isAllSynced: Boolean
        get() = !isLoading &&
            pendingCount == 0 &&
            syncingCount == 0 &&
            failedCount == 0 &&
            conflictCount == 0

    /** Tombol kirim manual aktif hanya saat online, tidak sedang mengirim, dan ada item PENDING. */
    val canTriggerManualSync: Boolean
        get() = isOnline && !isSyncing && pendingCount > 0

    /** Teks waktu terakhir berhasil sinkronisasi, atau `null` jika belum pernah sinkronisasi. */
    val formattedLastSuccessfulSyncAt: String?
        get() = DateTimeUtils.formatIndonesianDateTime(lastSuccessfulSyncAt)
}
