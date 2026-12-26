package com.stature.app.domain.model

/**
 * Perubahan profil anak dari server yang belum dapat diterapkan di domain layer.
 *
 * Ini adalah representasi perubahan yang diterima dari server saat data lokal
 * masih dalam status PENDING, SYNCING, atau FAILED (docs/domain-rules.md §8).
 *
 * Setelah profil lokal menjadi SYNCED, hanya record_status yang diambil dari sini.
 * Gender dan kolom lainnya dibuang (not reapplied).
 *
 * Satu baris per child_id; selalu merupakan versi terbaru dari server.
 */
data class PendingServerChange(
    val childId: String,
    val name: String,
    val dateOfBirth: String,
    val gender: Gender,
    val address: String,
    val recordStatus: String, // "ACTIVE" atau "INACTIVE"
    val serverUpdatedAt: String,
    val receivedAt: String,
    val serverVersion: Long? = null,
)
