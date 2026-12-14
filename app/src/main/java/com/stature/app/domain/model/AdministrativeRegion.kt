package com.stature.app.domain.model

/**
 * Wilayah administratif di domain layer.
 *
 * Mewakili hierarki wilayah dari tingkat PROVINCE sampai VILLAGE.
 * Parent-child relationship diwakili melalui parentCode (reference), bukan nested object.
 * Aplikasi tidak melakukan validasi hierarki di domain — itu tugas backend saat push/pull.
 *
 * regionLevel disimpan sebagai String karena enum domain tidak diperlukan; business logic
 * hanya butuh tahu apakah wilayah adalah VILLAGE atau bukan, yang bisa dicek via string comparison.
 */
data class AdministrativeRegion(
    val regionCode: String,
    val regionName: String,
    val regionLevel: String, // "PROVINCE", "REGENCY", "DISTRICT", "VILLAGE"
    val parentCode: String?, // null untuk PROVINCE
)
