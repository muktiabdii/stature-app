package com.stature.app.feature.auth.region

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.result.AppResult
import com.stature.app.core.common.util.awaitMinimumLoadingDuration
import com.stature.app.core.common.util.defaultMonotonicMillis
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "RegionSetupVM"
private const val REGION_SETUP_MIN_LOADING_DURATION_MS = 5_000L
private const val ESTIMATED_PROGRESS_MAX = 0.90f
private const val PROGRESS_TOTAL_STEPS = 50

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
    private var progressJob: Job? = null
    internal var elapsedMillisProvider: () -> Long = ::defaultMonotonicMillis
    internal val isProgressJobActive: Boolean
        get() = progressJob?.isActive == true

    init {
        startRegionDownload()
    }

    fun startRegionDownload() {
        // Cegah request download ganda jika coroutine pengunduhan masih aktif
        if (downloadJob?.isActive == true) {
            return
        }

        downloadJob = viewModelScope.launch {
            try {
                val startedAtMillis = elapsedMillisProvider()
                _uiState.update { it.copy(status = RegionSetupStatus.Loading, progress = 0.0f) }

                // Estimasi visual progres 0% -> 90% selama penyiapan (API tidak menyediakan progres aktual).
                progressJob?.cancel()
                progressJob = launch {
                    val stepDelay = REGION_SETUP_MIN_LOADING_DURATION_MS / PROGRESS_TOTAL_STEPS
                    val progressStep = ESTIMATED_PROGRESS_MAX / PROGRESS_TOTAL_STEPS

                    for (i in 1..PROGRESS_TOTAL_STEPS) {
                        delay(stepDelay)
                        _uiState.update { currentState ->
                            if (currentState.status is RegionSetupStatus.Loading) {
                                currentState.copy(
                                    progress = (i * progressStep).coerceAtMost(ESTIMATED_PROGRESS_MAX),
                                )
                            } else {
                                currentState
                            }
                        }
                    }
                }

                val result = syncAdministrativeRegionsUseCase()
                val roomCount = administrativeRegionRepository.countRegions()

                when (result) {
                    is AppResult.Success -> {
                        val activeRegionName = resolveActiveRegionName()
                        if (activeRegionName != null) {
                            awaitMinimumLoadingDuration(
                                startedAtMillis = startedAtMillis,
                                minimumDurationMillis = REGION_SETUP_MIN_LOADING_DURATION_MS,
                                nowMillis = elapsedMillisProvider,
                            )
                            progressJob?.cancel()
                            _uiState.update {
                                it.copy(
                                    progress = 1.0f,
                                    status = RegionSetupStatus.Success(activeRegionName = activeRegionName),
                                )
                            }
                        } else {
                            progressJob?.cancel()
                            _uiState.update {
                                it.copy(
                                    progress = 0.0f,
                                    status = RegionSetupStatus.Error(kind = RegionSetupErrorKind.REGION_MISSING),
                                )
                            }
                        }
                    }
                    is AppResult.Failure -> {
                        val activeRegionName = resolveActiveRegionName()
                        if (roomCount > 0 && activeRegionName != null) {
                            awaitMinimumLoadingDuration(
                                startedAtMillis = startedAtMillis,
                                minimumDurationMillis = REGION_SETUP_MIN_LOADING_DURATION_MS,
                                nowMillis = elapsedMillisProvider,
                            )
                            progressJob?.cancel()
                            _uiState.update {
                                it.copy(
                                    progress = 1.0f,
                                    status = RegionSetupStatus.Success(activeRegionName = activeRegionName),
                                )
                            }
                        } else {
                            progressJob?.cancel()
                            _uiState.update {
                                it.copy(
                                    progress = 0.0f,
                                    status = RegionSetupStatus.Error(kind = result.error.toRegionSetupErrorKind()),
                                )
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                progressJob?.cancel()
                Log.e(TAG, "RegionSetupViewModel: exception in startRegionDownload()", e)
                _uiState.update {
                    it.copy(
                        progress = 0.0f,
                        status = RegionSetupStatus.Error(kind = RegionSetupErrorKind.UNKNOWN),
                    )
                }
            } finally {
                progressJob?.cancel()
                progressJob = null
            }
        }
    }

    private fun NetworkError.toRegionSetupErrorKind(): RegionSetupErrorKind = when (this) {
        is NetworkError.NoConnectivity -> RegionSetupErrorKind.NO_CONNECTIVITY
        is NetworkError.Timeout -> RegionSetupErrorKind.TIMEOUT
        is NetworkError.ServerError -> RegionSetupErrorKind.SERVER_ERROR
        is NetworkError.Unauthorized,
        is NetworkError.Forbidden,
        -> RegionSetupErrorKind.AUTH_ERROR
        is NetworkError.ClientError,
        is NetworkError.Unknown,
        -> RegionSetupErrorKind.UNKNOWN
    }

    private suspend fun resolveActiveRegionName(): String? {
        val user = localUserRepository.getLocalUser()
        val workRegionCode = user?.workRegionCode ?: return null

        var region = administrativeRegionRepository.getRegionByCode(workRegionCode)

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

        if (region != null && region.regionName.isNotBlank() && region.regionName != workRegionCode) {
            return region.regionName
        }

        // Jika master wilayah terunduh (> 1 entitas), coba selesaikan hierarki nama wilayahnya
        if (administrativeRegionRepository.countRegions() > 1) {
            val hierarchy = administrativeRegionRepository.resolveRegionHierarchy(workRegionCode)
            if (hierarchy.isNotBlank()) {
                return hierarchy
            }
            return workRegionCode
        }

        return null
    }
}
