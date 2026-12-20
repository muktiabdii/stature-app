package com.stature.app.navigation

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetPrivacyConsentUseCase
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "StatureStartup"

/**
 * ViewModel terpusat untuk mengelola startup flow dan navigation lifecycle awal.
 *
 * Mengoordinasikan [CheckSessionUseCase], [GetPrivacyConsentUseCase], dan [SyncAdministrativeRegionsUseCase]
 * saat startup untuk menentukan [AppStartupState] tanpa memicu recomposition berulang
 * atau flash layar login.
 */
@HiltViewModel
class AppEntryViewModel @Inject constructor(
    private val checkSessionUseCase: CheckSessionUseCase,
    private val getPrivacyConsentUseCase: GetPrivacyConsentUseCase,
    private val syncAdministrativeRegionsUseCase: SyncAdministrativeRegionsUseCase,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _startupState = MutableStateFlow<AppStartupState>(AppStartupState.Loading)
    val startupState: StateFlow<AppStartupState> = _startupState.asStateFlow()

    init {
        checkStartupState()
    }

    /**
     * Evaluasi status inisialisasi aplikasi secara terpusat saat startup.
     *
     * Menjamin durasi minimal [MIN_SPLASH_DURATION_MS] (1 detik) tercapai pada
     * setiap cold launch (termasuk instalasi pertama, sesi aktif, maupun expired)
     * agar SplashScreen tampil secara konsisten.
     */
    fun checkStartupState() {
        viewModelScope.launch(dispatchers.io) {
            val startTime = System.currentTimeMillis()
            Log.d(TAG, "AppEntryViewModel: starting checkStartupState at $startTime...")

            val sessionStatus = checkSessionUseCase()
            Log.d(TAG, "AppEntryViewModel: sessionStatus=$sessionStatus")

            val newState = when (sessionStatus) {
                is SessionStatus.Active,
                is SessionStatus.OfflineGracePeriod,
                -> {
                    val consentAccepted = getPrivacyConsentUseCase()
                    Log.d(TAG, "AppEntryViewModel: active session, privacyConsentAccepted=$consentAccepted")
                    if (!consentAccepted) {
                        AppStartupState.RequiresPrivacyConsent
                    } else {
                        // Consent sudah diterima, periksa apakah data wilayah lokal sudah tersimpan
                        val regionCount = administrativeRegionRepository.countRegions()
                        Log.d(TAG, "AppEntryViewModel: local region count=$regionCount")
                        if (regionCount > 0) {
                            // Data wilayah lokal sudah ada -> siap ke Home, sync wilayah di background jika online
                            syncAdministrativeRegionsUseCase()
                            AppStartupState.Ready
                        } else {
                            // Data wilayah lokal belum ada -> perlukan Region Setup Screen
                            AppStartupState.RequiresRegionSetup
                        }
                    }
                }
                is SessionStatus.Unauthenticated,
                is SessionStatus.Expired,
                -> {
                    Log.d(TAG, "AppEntryViewModel: unauthenticated or expired session")
                    AppStartupState.Unauthenticated
                }
            }

            // Garansi durasi minimal splash screen 1000 ms pada cold start
            val elapsedTime = System.currentTimeMillis() - startTime
            val remainingDelay = MIN_SPLASH_DURATION_MS - elapsedTime
            if (remainingDelay > 0) {
                Log.d(TAG, "AppEntryViewModel: startup check took ${elapsedTime}ms, waiting remaining ${remainingDelay}ms for min splash duration")
                delay(remainingDelay)
            }

            Log.d(TAG, "AppEntryViewModel: resolved startupState=$newState after ${System.currentTimeMillis() - startTime}ms")
            _startupState.value = newState
        }
    }

    /**
     * Dieksekusi setelah proses login sukses dari UI.
     * Memeriksa apakah persetujuan privasi sudah diberikan untuk menentukan
     * destination berikutnya (PrivacyConsent, RegionSetup, atau Home).
     */
    suspend fun resolvePostLoginDestination(): PostAuthDestination {
        Log.d(TAG, "AppEntryViewModel: resolving post-login destination...")
        val consentAccepted = getPrivacyConsentUseCase()
        Log.d(TAG, "AppEntryViewModel: post-login privacyConsentAccepted=$consentAccepted")
        if (!consentAccepted) {
            return PostAuthDestination.PrivacyConsent
        }

        val regionCount = administrativeRegionRepository.countRegions()
        return if (regionCount > 0) {
            PostAuthDestination.Home
        } else {
            PostAuthDestination.RegionSetup
        }
    }

    companion object {
        /** Durasi minimal tampilan splash screen pada cold launch (1 detik). */
        private const val MIN_SPLASH_DURATION_MS = 1000L
    }
}

/**
 * Tujuan navigasi setelah login berhasil.
 */
enum class PostAuthDestination {
    PrivacyConsent,
    RegionSetup,
    Home,
}
