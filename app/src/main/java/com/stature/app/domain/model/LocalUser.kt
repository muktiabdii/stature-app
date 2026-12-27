package com.stature.app.domain.model

/**
 * Data Nakes (petugas kesehatan) yang tersimpan lokal di domain layer.
 *
 * Mewakili Nakes yang sedang login (satu Nakes per perangkat).
 * Token dan expires_at tidak termasuk di sini — keduanya dikelola di penyimpanan aman (secure storage layer).
 *
 * work_region_code adalah kode wilayah kerja, tidak perlu dipetakan ke object AdministrativeRegion
 * di domain karena digunakan hanya sebagai referensi (docs/domain-rules.md §1).
 *
 * last_login_at null sebelum login pertama; diperbarui tiap login berhasil.
 */
data class LocalUser(
    val userId: String,
    val workRegionCode: String,
    val lastLoginAt: String?,
    val name: String? = null,
    val email: String? = null,
)
