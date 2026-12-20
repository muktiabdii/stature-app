package com.stature.app.feature.auth.region

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "StatureRegionSetup"

/**
 * ViewModel untuk mengelola alur penyiapan data wilayah administratif (Fase 4.4.2).
 */
@HiltViewModel
class RegionSetupViewModel @Inject constructor(
    private val syncAdministrativeRegionsUseCase: SyncAdministrativeRegionsUseCase,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val localUserRepository: LocalUserRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegionSetupUiState())
    val uiState: StateFlow<RegionSetupUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null
    private var lastDownloadStartTime: Long = 0L

    init {
        startRegionDownload()
    }

    fun startRegionDownload() {
        // Cegah request download ganda jika coroutine pengunduhan masih aktif
        if (downloadJob?.isActive == true) {
            Log.d(TAG, "RegionSetupViewModel: downloadJob is active, ignoring duplicate request")
            return
        }

        downloadJob = viewModelScope.launch {
            lastDownloadStartTime = System.currentTimeMillis()
            _uiState.update { it.copy(status = RegionSetupStatus.Loading, progress = 0.0f) }
            Log.d(TAG, "RegionSetupViewModel: starting region download at $lastDownloadStartTime...")

            // Coroutine terpisah untuk menganimasikan progres 0% -> 90% secara halus selama 5 detik minimal loading
            val progressJob = launch {
                val totalSteps = 50
                val targetProgress = 0.90f
                val stepDelay = MIN_LOADING_DURATION_MS / totalSteps // ~100ms per step
                val progressStep = targetProgress / totalSteps

                for (i in 1..totalSteps) {
                    delay(stepDelay)
                    _uiState.update { currentState ->
                        if (currentState.status is RegionSetupStatus.Loading) {
                            currentState.copy(progress = (i * progressStep).coerceAtMost(targetProgress))
                        } else {
                            currentState
                        }
                    }
                }
            }

            val result = syncAdministrativeRegionsUseCase()

            val elapsedTime = System.currentTimeMillis() - lastDownloadStartTime
            val remainingDelay = MIN_LOADING_DURATION_MS - elapsedTime
            if (remainingDelay > 0) {
                Log.d(TAG, "RegionSetupViewModel: download took ${elapsedTime}ms, waiting remaining ${remainingDelay}ms for 5s min loading")
                delay(remainingDelay)
            }

            // Tunggu animasi progres mencapai 90%
            progressJob.join()

            val roomCount = administrativeRegionRepository.countRegions()
            val user = localUserRepository.getLocalUser()
            val workRegionCode = user?.workRegionCode
            val regionEntity = workRegionCode?.let { administrativeRegionRepository.getRegionByCode(it) }

            Log.d(TAG, "StatureRegionSetup [DIAGNOSTIC]: syncResult=${result is AppResult.Success}")
            Log.d(TAG, "StatureRegionSetup [DIAGNOSTIC]: total Room regionCount=$roomCount")
            Log.d(TAG, "StatureRegionSetup [DIAGNOSTIC]: localUser workRegionCode=$workRegionCode")
            Log.d(TAG, "StatureRegionSetup [DIAGNOSTIC]: regionEntity found in Room=${regionEntity != null}")
            Log.d(TAG, "StatureRegionSetup [DIAGNOSTIC]: regionEntity regionCode=${regionEntity?.regionCode}, regionName=${regionEntity?.regionName}")

            when (result) {
                is AppResult.Success -> {
                    val activeRegionName = resolveActiveRegionName()
                    if (activeRegionName != null) {
                        Log.d(TAG, "StatureRegionSetup [SUCCESS]: region setup completed with name='$activeRegionName'")
                        _uiState.update { it.copy(progress = 1.0f) }
                        delay(400) // Animasi halus ke 100% sebelum menampilkan Success state
                        _uiState.update {
                            it.copy(status = RegionSetupStatus.Success(activeRegionName = activeRegionName))
                        }
                    } else {
                        Log.e(TAG, "StatureRegionSetup [ERROR_REASON]: Sync API returned Success, but active region name for code '$workRegionCode' could not be resolved from Room (regionEntity=$regionEntity)")
                        _uiState.update {
                            it.copy(status = RegionSetupStatus.Error(errorMessage = null))
                        }
                    }
                }
                is AppResult.Failure -> {
                    Log.w(TAG, "StatureRegionSetup [FAILURE]: region sync failed with ${result.error}")
                    val activeRegionName = resolveActiveRegionName()
                    if (roomCount > 0 && activeRegionName != null) {
                        Log.d(TAG, "StatureRegionSetup [SUCCESS_OFFLINE]: Sync API failed, but local region data exists ($roomCount regions) and regionName='$activeRegionName' resolved")
                        _uiState.update { it.copy(progress = 1.0f) }
                        delay(400)
                        _uiState.update {
                            it.copy(status = RegionSetupStatus.Success(activeRegionName = activeRegionName))
                        }
                    } else {
                        Log.e(TAG, "StatureRegionSetup [ERROR_REASON]: Sync API failed (${result.error}) and no valid local region name could be resolved for '$workRegionCode' (roomCount=$roomCount)")
                        _uiState.update {
                            it.copy(status = RegionSetupStatus.Error(errorMessage = null))
                        }
                    }
                }
            }
        }
    }

    private suspend fun resolveActiveRegionName(): String? {
        val user = localUserRepository.getLocalUser()
        val workRegionCode = user?.workRegionCode ?: return null

        // 1. Coba lookup langsung berdasarkan workRegionCode persis
        var region = administrativeRegionRepository.getRegionByCode(workRegionCode)

        // 2. Jika tidak ditemukan atau regionName masih sama dengan kode (placeholder),
        // periksa apakah ada variasi format (misal tanpa titik "3573010002" vs "35.73.01.1002")
        if (region == null || region.regionName == workRegionCode) {
            val cleanCode = workRegionCode.replace(".", "")
            val allRegions = administrativeRegionRepository.getAllRegions()
            val matchedRegion = allRegions.firstOrNull {
                it.regionCode.replace(".", "") == cleanCode && it.regionName != workRegionCode
            }
            if (matchedRegion != null) {
                region = matchedRegion
            }
        }

        Log.d(TAG, "RegionSetupViewModel: resolveActiveRegionName for code '$workRegionCode', resolved region=$region")

        if (region != null && region.regionName.isNotBlank() && region.regionName != workRegionCode) {
            return region.regionName
        }
        return null
    }

    companion object {
        /** Durasi minimal loading state pada setup/retry wilayah (5 detik). */
        private const val MIN_LOADING_DURATION_MS = 5000L
    }
}
