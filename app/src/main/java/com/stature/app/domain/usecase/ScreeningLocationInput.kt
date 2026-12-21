package com.stature.app.domain.usecase

/**
 * Representasi input lokasi untuk proses skrining antropometri.
 *
 * Menerapkan pemisahan eksplisit antara sumber lokasi GPS (koordinat) dan MANUAL (kode wilayah desa).
 */
sealed class ScreeningLocationInput {
    /** Sumber lokasi GPS dengan koordinat lintang (latitude) dan bujur (longitude). */
    data class Gps(
        val latitude: Double,
        val longitude: Double,
    ) : ScreeningLocationInput()

    /** Sumber lokasi manual menggunakan kode wilayah administratif tingkat VILLAGE. */
    data class Manual(
        val regionCode: String,
    ) : ScreeningLocationInput()
}
