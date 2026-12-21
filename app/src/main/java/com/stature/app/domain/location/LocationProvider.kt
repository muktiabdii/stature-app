package com.stature.app.domain.location

import com.stature.app.core.common.result.AppResult

/**
 * Kontrak domain untuk penyedia koordinat lokasi GPS.
 *
 * Implementasi berada pada data layer (misalnya menggunakan FusedLocationProviderClient).
 * Layer ini tidak meminta permission ke pengguna UI.
 */
interface LocationProvider {
    /**
     * Dapatkan koordinat lokasi GPS perangkat saat ini.
     *
     * @return [AppResult.Success] dengan [LocationCoordinates] jika berhasil,
     * atau [AppResult.Failure] dengan [LocationError] jika gagal.
     */
    suspend fun getCurrentLocation(): AppResult<LocationCoordinates, LocationError>
}
