package com.stature.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetPrivacyConsentUseCase
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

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
    private val localUserRepository: LocalUserRepository,
    private val syncScheduler: com.stature.app.data.sync.SyncScheduler,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _startupState = MutableStateFlow<AppStartupState>(AppStartupState.Loading)
    val startupState: StateFlow<AppStartupState> = _startupState.asStateFlow()

    private var lastForegroundTriggerTimeMs = 0L

    init {
        checkStartupState()
    }

    /**
     * Evaluasi status inisialisasi aplikasi secara terpusat saat startup.
     */
    fun checkStartupState() {
        viewModelScope.launch(dispatchers.io) {
            val sessionStatus = checkSessionUseCase()

            val newState = when (sessionStatus) {
                is SessionStatus.Active,
                is SessionStatus.OfflineGracePeriod,
                -> {
                    // Pemulihan sesi: jadwalkan sinkronisasi berkala
                    syncScheduler.schedulePeriodicSync()

                    val consentAccepted = getPrivacyConsentUseCase()
                    if (!consentAccepted) {
                        AppStartupState.RequiresPrivacyConsent
                    } else {
                        // Consent sudah diterima, periksa apakah data master wilayah lokal sudah tersimpan secara valid
                        val isRegionReady = isRegionSetupComplete()
                        if (isRegionReady) {
                            // Data wilayah master sudah ada & valid -> siap ke Home, sync latar belakang jika online
                            syncAdministrativeRegionsUseCase()
                            AppStartupState.Ready
                        } else {
                            // Data wilayah master belum lengkap/hanya placeholder -> perlukan Region Setup Screen
                            AppStartupState.RequiresRegionSetup
                        }
                    }
                }
                is SessionStatus.Unauthenticated,
                is SessionStatus.Expired,
                -> {
                    // Sesi tidak valid -> batalkan seluruh background sync
                    syncScheduler.cancelAllSyncWork()
                    AppStartupState.Unauthenticated
                }
            }

            _startupState.value = newState
        }
    }

    /**
     * Dipanggil saat aplikasi kembali ke foreground (onStart/onResume).
     * Memicu one-time sync dengan throttling 30 detik agar tidak memicu sync berlebihan
     * saat recomposition atau konfigurasi berubah.
     */
    fun onAppForeground() {
        val now = System.currentTimeMillis()
        if (now - lastForegroundTriggerTimeMs < FOREGROUND_THROTTLE_MS) return
        lastForegroundTriggerTimeMs = now

        viewModelScope.launch(dispatchers.io) {
            val sessionStatus = checkSessionUseCase()
            if ((sessionStatus is SessionStatus.Active) || (sessionStatus is SessionStatus.OfflineGracePeriod)) {
                syncScheduler.triggerOneTimeSync()
            }
        }
    }

    /**
     * Dieksekusi setelah proses login sukses dari UI.
     * Memeriksa apakah persetujuan privasi sudah diberikan untuk menentukan
     * destination berikutnya (PrivacyConsent, RegionSetup, atau Home).
     */
    suspend fun resolvePostLoginDestination(): PostAuthDestination {
        val consentAccepted = getPrivacyConsentUseCase()
        if (!consentAccepted) {
            return PostAuthDestination.PrivacyConsent
        }

        val isRegionReady = isRegionSetupComplete()
        return if (isRegionReady) {
            PostAuthDestination.Home
        } else {
            PostAuthDestination.RegionSetup
        }
    }

    /**
     * Memeriksa apakah data master wilayah administratif sudah berhasil diunduh dan tersimpan di Room.
     * Mengabaikan baris placeholder login tunggal.
     */
    private suspend fun isRegionSetupComplete(): Boolean {
        val regionCount = administrativeRegionRepository.countRegions()
        if (regionCount <= 1) {
            // Hanya ada <= 1 baris (misal placeholder login saja), data master wilayah belum diunduh
            return false
        }
        val user = localUserRepository.getLocalUser() ?: return false
        val workRegionCode = user.workRegionCode
        val region = administrativeRegionRepository.getRegionByCode(workRegionCode)

        if (region != null && region.regionName.isNotBlank() && region.regionName != workRegionCode) {
            return true
        }

        val cleanCode = workRegionCode.replace(".", "")
        val allRegions = administrativeRegionRepository.getAllRegions()
        val matched = allRegions.firstOrNull {
            it.regionCode.replace(".", "") == cleanCode && it.regionName != workRegionCode
        }
        if (matched != null) return true

        return true
    }
}

private const val FOREGROUND_THROTTLE_MS = 30_000L

/**
 * Tujuan navigasi setelah login berhasil.
 */
enum class PostAuthDestination {
    PrivacyConsent,
    RegionSetup,
    Home,
}
