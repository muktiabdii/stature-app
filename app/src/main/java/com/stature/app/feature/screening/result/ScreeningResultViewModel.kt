package com.stature.app.feature.screening.result

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetScreeningDetailUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/**
 * ViewModel untuk layar Hasil Skrining Antropometri.
 */
@HiltViewModel
class ScreeningResultViewModel @Inject constructor(
    private val getScreeningDetailUseCase: GetScreeningDetailUseCase,
    private val getChildDetailUseCase: GetChildDetailUseCase,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val screeningIdArg: String = checkNotNull(savedStateHandle.get<String>("screeningId"))

    private val _uiState = MutableStateFlow(ScreeningResultUiState(screeningId = screeningIdArg))
    val uiState: StateFlow<ScreeningResultUiState> = _uiState.asStateFlow()

    init {
        loadScreeningResult()
    }

    private fun loadScreeningResult() {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val screening = getScreeningDetailUseCase(screeningIdArg)
                if (screening == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isNotFound = true,
                            errorMessage = "Catatan skrining tidak ditemukan di HP ini.",
                        )
                    }
                    return@launch
                }

                val child = getChildDetailUseCase(screening.childId).firstOrNull()
                val childName = child?.name ?: "Anak"

                val screenedAtFormatted = formatScreenedAt(screening.screenedAt)
                val locationNameText = resolveLocationNameText(
                    locationSource = screening.locationSource,
                    latitude = screening.latitude,
                    longitude = screening.longitude,
                    manualRegionCode = screening.manualRegionCode,
                )

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isNotFound = false,
                        errorMessage = null,
                        childId = screening.childId,
                        childName = childName,
                        gender = screening.gender,
                        ageMonths = screening.ageMonths,
                        ageText = "${screening.ageMonths} bulan",
                        heightCm = screening.heightCm,
                        heightCmText = "%.1f cm".format(Locale.forLanguageTag("id-ID"), screening.heightCm),
                        classification = screening.classification,
                        screenedAtFormatted = screenedAtFormatted,
                        locationSource = screening.locationSource,
                        locationNameText = locationNameText,
                        syncStatusRaw = screening.syncStatus.uppercase(),
                        lastSyncError = screening.lastSyncError,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isNotFound = true,
                        errorMessage = "Gagal memuat hasil skrining. Coba lagi.",
                    )
                }
            }
        }
    }

    private suspend fun resolveLocationNameText(
        locationSource: String,
        latitude: Double?,
        longitude: Double?,
        manualRegionCode: String?,
    ): String {
        return when {
            locationSource.equals("MANUAL", ignoreCase = true) && !manualRegionCode.isNullOrBlank() -> {
                val region = administrativeRegionRepository.resolveRegionHierarchy(manualRegionCode)
                "$region (Dipilih manual)"
            }
            locationSource.equals("MANUAL", ignoreCase = true) -> {
                "Dipilih manual"
            }
            else -> {
                "Lokasi GPS"
            }
        }
    }

    private fun formatScreenedAt(isoUtc: String): String {
        if (isoUtc.isBlank()) return ""
        return try {
            val instant = Instant.parse(isoUtc)
            val zdt = instant.atZone(ZoneId.of("Asia/Jakarta"))
            val formatter = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm 'WIB'", Locale.forLanguageTag("id-ID"))
            zdt.format(formatter)
        } catch (_: Exception) {
            isoUtc
        }
    }
}
