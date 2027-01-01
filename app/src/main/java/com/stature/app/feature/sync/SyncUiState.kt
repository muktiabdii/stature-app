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
 * Status akses sesi pada layar Kirim Data (docs/domain-rules.md §1 & PRD MOB-02).
 *
 * Hanya [ACTIVE] yang diizinkan mengakses API sinkronisasi maupun menjadwalkan ulang
 * retry manual (`FAILED` → `PENDING`).
 */
enum class SyncSessionAccess {
    UNKNOWN,
    ACTIVE,
    OFFLINE_GRACE_PERIOD,
    EXPIRED,
    UNAUTHENTICATED,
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
    val isRetryingLoad: Boolean = false,
    val hasLoadedData: Boolean = false,
    val isOnline: Boolean = true,
    val isSyncing: Boolean = false,
    val sessionAccess: SyncSessionAccess = SyncSessionAccess.UNKNOWN,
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
    /** Benar jika pemuatan awal gagal dan belum ada data yang pernah berhasil dimuat. */
    val hasInitialLoadError: Boolean
        get() = !isLoading && !hasLoadedData && errorMessage != null

    /** Benar jika pembaruan gagal setelah data sebelumnya sudah sempat dimuat. */
    val hasStaleDataError: Boolean
        get() = hasLoadedData && errorMessage != null

    /** Benar jika sesi sudah melewati masa tenggang atau tidak valid. */
    val isSessionBlocked: Boolean
        get() = sessionAccess == SyncSessionAccess.EXPIRED ||
            sessionAccess == SyncSessionAccess.UNAUTHENTICATED

    /** Benar hanya jika token masih berlaku sehingga akses API dan retry manual diizinkan. */
    val canAccessSyncApi: Boolean
        get() = sessionAccess == SyncSessionAccess.ACTIVE

    /** Benar hanya jika data sudah berhasil dimuat tanpa error dan seluruh antrean bersih. */
    val isAllSynced: Boolean
        get() = !isLoading &&
            hasLoadedData &&
            errorMessage == null &&
            pendingCount == 0 &&
            syncingCount == 0 &&
            failedCount == 0 &&
            conflictCount == 0

    /** Tombol kirim manual aktif hanya saat online, data mutakhir, sesi valid, dan ada item PENDING. */
    val canTriggerManualSync: Boolean
        get() = isOnline &&
            !isSyncing &&
            hasLoadedData &&
            errorMessage == null &&
            canAccessSyncApi &&
            pendingCount > 0

    /** Retry manual item FAILED hanya diizinkan saat online, data mutakhir, dan sesi Active. */
    val canRetryFailedItem: Boolean
        get() = isOnline &&
            !isSyncing &&
            !isRetryingFailedItem &&
            errorMessage == null &&
            canAccessSyncApi

    /** Teks waktu terakhir berhasil sinkronisasi, atau `null` jika belum pernah sinkronisasi. */
    val formattedLastSuccessfulSyncAt: String?
        get() = DateTimeUtils.formatIndonesianDateTime(lastSuccessfulSyncAt)
}
