package com.stature.app.feature.screening.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.location.LocationError
import com.stature.app.domain.location.LocationProvider
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.PerformScreeningError
import com.stature.app.domain.usecase.PerformScreeningUseCase
import com.stature.app.domain.usecase.ScreeningLocationInput
import com.stature.app.feature.screening.form.components.LocationMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/**
 * ViewModel untuk mengelola alur dan state form skrining antropometri.
 */
@HiltViewModel
class ScreeningFormViewModel @Inject constructor(
    private val getChildDetailUseCase: GetChildDetailUseCase,
    private val performScreeningUseCase: PerformScreeningUseCase,
    private val locationProvider: LocationProvider,
    private val localUserRepository: LocalUserRepository,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val childIdArg: String = checkNotNull(savedStateHandle.get<String>("childId"))

    private val _uiState = MutableStateFlow(ScreeningFormUiState(childId = childIdArg))
    val uiState: StateFlow<ScreeningFormUiState> = _uiState.asStateFlow()

    init {
        loadChildAndRegionData()
        fetchGpsLocation()
    }

    private fun loadChildAndRegionData() {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoadingChild = true) }
            val child = getChildDetailUseCase(childIdArg).firstOrNull()
            val user = localUserRepository.getLocalUser()

            if (child == null) {
                _uiState.update {
                    it.copy(
                        isLoadingChild = false,
                        errorMessage = "Profil anak tidak ditemukan.",
                    )
                }
                return@launch
            }

            val today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
            val dobDate = try {
                LocalDate.parse(child.dateOfBirth.trim())
            } catch (_: Exception) {
                null
            }

            val (ageMonths, ageText, isAgeInvalid) = if (dobDate != null && !dobDate.isAfter(today)) {
                val period = Period.between(dobDate, today)
                val months = (period.years * 12) + period.months
                val invalid = months !in 0..60
                val text = when {
                    period.years > 0 && period.months > 0 -> "${period.years} tahun ${period.months} bulan ($months bulan)"
                    period.years > 0 -> "${period.years} tahun ($months bulan)"
                    else -> "$months bulan"
                }
                Triple(months, text, invalid)
            } else {
                Triple(null, null, true)
            }

            val workRegionCode = user?.workRegionCode.orEmpty()
            val workRegionText = if (workRegionCode.isNotBlank()) {
                resolveRegion3Levels(workRegionCode)
            } else {
                ""
            }

            _uiState.update {
                it.copy(
                    isLoadingChild = false,
                    childName = child.name,
                    gender = child.gender,
                    dateOfBirthIso = child.dateOfBirth,
                    displayDateOfBirth = formatIndonesianDate(child.dateOfBirth),
                    ageMonths = ageMonths,
                    ageText = ageText,
                    isChildInactive = child.recordStatus != "ACTIVE",
                    isAgeInvalid = isAgeInvalid,
                    workRegionCode = workRegionCode,
                    workRegionText = workRegionText,
                )
            }
        }
    }

    fun fetchGpsLocation() {
        if (_uiState.value.isFetchingGps) return

        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isFetchingGps = true, gpsErrorText = null) }
            when (val result = locationProvider.getCurrentLocation()) {
                is AppResult.Success -> {
                    val coords = result.value
                    _uiState.update {
                        it.copy(
                            isFetchingGps = false,
                            gpsLatitude = coords.latitude,
                            gpsLongitude = coords.longitude,
                            gpsErrorText = null,
                        )
                    }
                }
                is AppResult.Failure -> {
                    val message = when (result.error) {
                        is LocationError.PermissionDenied -> "Izin lokasi belum diberikan. Aktifkan izin atau gunakan Wilayah Manual."
                        is LocationError.GpsDisabled -> "Layanan GPS perangkat tidak aktif. Aktifkan GPS atau gunakan Wilayah Manual."
                        is LocationError.LocationUnavailable -> "Lokasi GPS belum dapat dideteksi. Coba lagi atau gunakan Wilayah Manual."
                        is LocationError.Unknown -> "Gagal mengambil koordinat GPS."
                    }
                    _uiState.update {
                        it.copy(
                            isFetchingGps = false,
                            gpsLatitude = null,
                            gpsLongitude = null,
                            gpsErrorText = message,
                        )
                    }
                }
            }
        }
    }

    fun onHeightInputChanged(newText: String) {
        _uiState.update {
            it.copy(
                heightCmInput = newText,
                heightError = null,
                errorMessage = null,
            )
        }
    }

    fun onLocationModeChanged(mode: LocationMode) {
        _uiState.update { it.copy(locationMode = mode) }
    }

    fun onDismissHeightWarningDialog() {
        _uiState.update {
            it.copy(
                showHeightWarningDialog = false,
                pendingHeightCmWarning = null,
            )
        }
    }

    fun onConfirmHeightWarningAndSubmit() {
        val heightCm = _uiState.value.pendingHeightCmWarning ?: return
        _uiState.update {
            it.copy(
                showHeightWarningDialog = false,
                pendingHeightCmWarning = null,
            )
        }
        executeSubmit(heightCm = heightCm, confirmedWarning = true)
    }

    fun submitScreening() {
        val currentState = _uiState.value
        if (currentState.isSubmitting) return

        val heightFloat = currentState.heightCmInput.trim().toFloatOrNull()
        if (heightFloat == null || !heightFloat.isFinite() || heightFloat <= 0f) {
            _uiState.update {
                it.copy(heightError = "Tinggi badan harus berupa angka lebih besar dari 0 cm.")
            }
            return
        }

        executeSubmit(heightCm = heightFloat, confirmedWarning = false)
    }

    private fun executeSubmit(heightCm: Float, confirmedWarning: Boolean) {
        val currentState = _uiState.value

        val locationInput = when (currentState.locationMode) {
            LocationMode.GPS -> {
                val lat = currentState.gpsLatitude
                val lon = currentState.gpsLongitude
                if (lat == null || lon == null) {
                    _uiState.update {
                        it.copy(errorMessage = "Koordinat GPS belum berhasil diperoleh. Coba ambil ulang lokasi atau pilih Wilayah Manual.")
                    }
                    return
                }
                ScreeningLocationInput.Gps(lat, lon)
            }
            LocationMode.MANUAL -> {
                if (currentState.workRegionCode.isBlank()) {
                    _uiState.update {
                        it.copy(errorMessage = "Wilayah kerja manual Nakes belum disiapkan.")
                    }
                    return
                }
                ScreeningLocationInput.Manual(currentState.workRegionCode)
            }
        }

        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }

            val result = performScreeningUseCase(
                childId = childIdArg,
                heightCm = heightCm,
                locationInput = locationInput,
                confirmedHeightWarning = confirmedWarning,
            )

            when (result) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            submissionSuccessScreeningId = result.value.screeningId,
                        )
                    }
                }
                is AppResult.Failure -> {
                    when (val err = result.error) {
                        is PerformScreeningError.HeightWarningRequired -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    showHeightWarningDialog = true,
                                    pendingHeightCmWarning = err.heightCm,
                                )
                            }
                        }
                        is PerformScreeningError.InvalidHeight -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    heightError = err.message,
                                )
                            }
                        }
                        is PerformScreeningError.InvalidLocation -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    errorMessage = err.message,
                                )
                            }
                        }
                        is PerformScreeningError.InvalidAge -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    errorMessage = err.message,
                                )
                            }
                        }
                        is PerformScreeningError.ChildInactive -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    errorMessage = "Profil anak dinonaktifkan dan tidak dapat digunakan untuk skrining baru.",
                                )
                            }
                        }
                        is PerformScreeningError.ChildNotFound -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    errorMessage = "Profil anak tidak ditemukan.",
                                )
                            }
                        }
                        is PerformScreeningError.UserNotAuthenticated -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    errorMessage = "Pengguna belum login.",
                                )
                            }
                        }
                        is PerformScreeningError.InferenceFailed -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    errorMessage = "Gagal menjalankan inferensi model stunting: ${err.cause.localizedMessage}",
                                )
                            }
                        }
                        is PerformScreeningError.SaveFailed -> {
                            _uiState.update {
                                it.copy(
                                    isSubmitting = false,
                                    errorMessage = "Gagal menyimpan hasil skrining ke database lokal: ${err.cause.localizedMessage}",
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun resolveRegion3Levels(villageCode: String): String {
        val village = administrativeRegionRepository.getRegionByCode(villageCode) ?: return villageCode
        val district = village.parentCode?.let { administrativeRegionRepository.getRegionByCode(it) }
        val regency = district?.parentCode?.let { administrativeRegionRepository.getRegionByCode(it) }

        val villageName = if (village.regionName.startsWith("Kel") || village.regionName.startsWith("Desa")) {
            village.regionName
        } else {
            "Kel. ${village.regionName}"
        }
        val districtName = if (district?.regionName?.startsWith("Kec") == true) {
            district.regionName
        } else if (district != null) {
            "Kec. ${district.regionName}"
        } else null
        val regencyName = regency?.regionName

        val parts = listOfNotNull(villageName, districtName, regencyName)
        return if (parts.isNotEmpty()) parts.joinToString(", ") else villageCode
    }

    private fun formatIndonesianDate(isoDate: String): String {
        if (isoDate.isBlank()) return ""
        return try {
            val date = LocalDate.parse(isoDate)
            val formatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("id-ID"))
            date.format(formatter)
        } catch (_: Exception) {
            isoDate
        }
    }
}
