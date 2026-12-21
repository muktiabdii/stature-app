package com.stature.app.domain.location

/**
 * Kegagalan yang dapat terjadi saat mengambil koordinat GPS melalui [LocationProvider].
 */
sealed class LocationError {
    /** Izin akses lokasi (FINE/COARSE) belum diberikan pengguna. */
    object PermissionDenied : LocationError()

    /** Pengaturan GPS / layanan lokasi pada perangkat tidak aktif. */
    object GpsDisabled : LocationError()

    /** Lokasi tidak tersedia atau tidak berhasil didapatkan dari penyedia lokasi. */
    object LocationUnavailable : LocationError()

    /** Kegagalan tidak terduga saat mengakses layanan lokasi. */
    data class Unknown(val cause: Throwable) : LocationError()
}
