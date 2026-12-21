package com.stature.app.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.location.LocationCoordinates
import com.stature.app.domain.location.LocationError
import com.stature.app.domain.location.LocationProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Implementasi [LocationProvider] berbasis Google Play Services FusedLocationProviderClient.
 *
 * Mengambil lokasi GPS tanpa memicu prompt permission dari layer ini.
 * Memeriksa permission, ketersediaan provider GPS/Network, serta mengembalikan [LocationError]
 * yang sesuai jika gagal.
 */
@Singleton
class PlayServicesLocationProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchers: CoroutineDispatchers,
) : LocationProvider {

    private val fusedLocationClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    @SuppressLint("MissingPermission")
    override suspend fun getCurrentLocation(): AppResult<LocationCoordinates, LocationError> =
        withContext(dispatchers.io) {
            val hasFinePermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

            val hasCoarsePermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasFinePermission && !hasCoarsePermission) {
                return@withContext AppResult.Failure(LocationError.PermissionDenied)
            }

            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val isGpsEnabled = (locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) ||
                    (locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true)

            if (!isGpsEnabled) {
                return@withContext AppResult.Failure(LocationError.GpsDisabled)
            }

            try {
                val cancellationTokenSource = CancellationTokenSource()
                val location = suspendCancellableCoroutine { continuation ->
                    try {
                        fusedLocationClient.getCurrentLocation(
                            Priority.PRIORITY_HIGH_ACCURACY,
                            cancellationTokenSource.token
                        ).addOnSuccessListener { loc ->
                            if (continuation.isActive) {
                                continuation.resume(loc)
                            }
                        }.addOnFailureListener {
                            if (continuation.isActive) {
                                continuation.resume(null)
                            }
                        }
                    } catch (_: SecurityException) {
                        if (continuation.isActive) {
                            continuation.resume(null)
                        }
                    }

                    continuation.invokeOnCancellation {
                        cancellationTokenSource.cancel()
                    }
                }

                if (location != null && isValidCoordinates(location.latitude, location.longitude)) {
                    AppResult.Success(LocationCoordinates(location.latitude, location.longitude))
                } else {
                    // Fallback ke lastLocation jika getCurrentLocation mengembalikan null
                    val lastLoc = suspendCancellableCoroutine { continuation ->
                        try {
                            fusedLocationClient.lastLocation
                                .addOnSuccessListener { loc ->
                                    if (continuation.isActive) continuation.resume(loc)
                                }
                                .addOnFailureListener {
                                    if (continuation.isActive) continuation.resume(null)
                                }
                        } catch (_: SecurityException) {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    }

                    if (lastLoc != null && isValidCoordinates(lastLoc.latitude, lastLoc.longitude)) {
                        AppResult.Success(LocationCoordinates(lastLoc.latitude, lastLoc.longitude))
                    } else {
                        AppResult.Failure(LocationError.LocationUnavailable)
                    }
                }
            } catch (_: SecurityException) {
                AppResult.Failure(LocationError.PermissionDenied)
            } catch (e: Exception) {
                AppResult.Failure(LocationError.Unknown(e))
            }
        }

    private fun isValidCoordinates(lat: Double, lon: Double): Boolean {
        return lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)
    }
}
