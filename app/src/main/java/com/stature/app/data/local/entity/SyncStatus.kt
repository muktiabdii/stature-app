package com.stature.app.data.local.entity

/**
 * Status sinkronisasi data lokal ke server.
 *
 * Transisi yang sah:
 *   PENDING → SYNCING → SYNCED
 *   PENDING → SYNCING → FAILED
 *   FAILED  → PENDING  (via edit profil atau reset manual)
 *   SYNCED  → PENDING  (saat profil yang sudah SYNCED diedit kembali)
 *   SYNCING → PENDING  (saat aplikasi/worker restart; data tertinggal)
 *
 * Aturan detail di docs/domain-rules.md §6.
 */
enum class SyncStatus {
    PENDING,
    SYNCING,
    SYNCED,
    FAILED,
    CONFLICT,
}
