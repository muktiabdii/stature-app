package com.stature.app.domain.location

/**
 * Nilai koordinat lokasi spasial (GPS).
 *
 * @property latitude Nilai lintang (-90.0 hingga 90.0).
 * @property longitude Nilai bujur (-180.0 hingga 180.0).
 */
data class LocationCoordinates(
    val latitude: Double,
    val longitude: Double,
)
