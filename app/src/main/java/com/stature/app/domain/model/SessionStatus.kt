package com.stature.app.domain.model

/**
 * Status sesi Nakes berdasarkan domain-rules.md §1.
 *
 * | Status                | Fungsi lokal       | Akses API |
 * |-----------------------|--------------------|-----------|
 * | ACTIVE                | Penuh              | Ya        |
 * | OFFLINE_GRACE_PERIOD  | Penuh              | Tidak     |
 * | EXPIRED               | Lihat riwayat saja | Tidak     |
 * | UNAUTHENTICATED       | Tidak ada          | Tidak     |
 *
 * Masa tenggang dihitung sejak [expires_at] + 7 hari, bukan sejak login
 * atau sejak perangkat offline (domain-rules.md §1).
 *
 * [ACTIVE] dan [OFFLINE_GRACE_PERIOD] membawa [user] agar caller tidak perlu
 * membaca ulang [LocalUser] secara terpisah.
 */
sealed class SessionStatus {

    /**
     * Token masih berlaku. Semua fungsi aktif termasuk sinkronisasi API.
     */
    data class Active(val user: LocalUser) : SessionStatus()

    /**
     * Token sudah kedaluwarsa, tetapi masih dalam masa tenggang ≤ 7 hari.
     * Semua fungsi lokal aktif; sinkronisasi API tidak tersedia.
     * Nakes harus login ulang untuk mengakses API.
     */
    data class OfflineGracePeriod(val user: LocalUser) : SessionStatus()

    /**
     * Token kedaluwarsa lebih dari 7 hari yang lalu.
     * Input profil dan skrining baru diblokir; riwayat tetap dapat dilihat.
     */
    data object Expired : SessionStatus()

    /**
     * Tidak ada sesi yang lengkap atau valid: token, expiresAt, atau local_user
     * tidak tersedia, tidak dapat didekripsi, atau data sesi tidak konsisten.
     * Nakes harus login.
     */
    data object Unauthenticated : SessionStatus()
}

/** Apakah status ini mengizinkan permintaan API. */
val SessionStatus.canAccessApi: Boolean
    get() = this is SessionStatus.Active

/** Apakah status ini mengizinkan membuat profil atau skrining baru. */
val SessionStatus.canCreateRecords: Boolean
    get() = this is SessionStatus.Active || this is SessionStatus.OfflineGracePeriod
