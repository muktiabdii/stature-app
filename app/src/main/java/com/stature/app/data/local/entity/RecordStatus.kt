package com.stature.app.data.local.entity

/**
 * Status rekam profil anak.
 *
 * Nilai ditentukan server; aplikasi tidak pernah mengubahnya sendiri.
 * Profil INACTIVE: riwayat skrining tetap dapat dilihat, skrining baru ditolak.
 *
 * Aturan detail di docs/domain-rules.md §2.
 */
enum class RecordStatus {
    ACTIVE,
    INACTIVE,
}
