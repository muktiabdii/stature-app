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
import kotlinx.coroutines.delay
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
 * State tambahan form skrining: input manual usia & jenis kelamin (sesuai Hi-Fi),
 * serta penanda dialog / bottom sheet yang sedang tampil.
 */
data class ScreeningFormExtras(
    val ageInput: String = "",
    val ageError: String? = null,
    /** "MALE" atau "FEMALE"; diisi awal dari profil anak lalu bisa diubah di form. */
    val genderInput: String = "",
    val showLocationPermissionDialog: Boolean = false,
    val showRegionSheet: Boolean = false,
    val showCalculationErrorDialog: Boolean = false,
    val isSessionExpired: Boolean = false,
) {
    val ageMonths: Int? get() = ageInput.toIntOrNull()
    val isAgeValid: Boolean get() = ageMonths?.let { it in MIN_AGE_MONTHS..MAX_AGE_MONTHS } == true
}

private const val MIN_AGE_MONTHS = 0
private const val MAX_AGE_MONTHS = 60
private const val AGE_RANGE_ERROR = "Usia harus antara 0 sampai 60 bulan."
private const val HEIGHT_ERROR = "Tinggi badan harus lebih dari 0."
private const val SESSION_EXPIRED_MESSAGE =
    "Waktu masuk habis. Sambungkan internet dan masuk kembali untuk melanjutkan skrining."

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

    private val _extras = MutableStateFlow(ScreeningFormExtras())
    val extras: StateFlow<ScreeningFormExtras> = _extras.asStateFlow()

    private var permissionPromptShown = false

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
            // Jenis kelamin awal mengikuti profil anak, tetapi tetap bisa diubah di form.
            _extras.update { current ->
                if (current.genderInput.isBlank()) current.copy(genderInput = child.gender.name) else current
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
        val parsed = newText.trim().replace(',', '.').toFloatOrNull()
        val error = if (newText.isNotBlank() && (parsed == null || parsed <= 0f)) HEIGHT_ERROR else null
        _uiState.update {
            it.copy(
                heightCmInput = newText,
                heightError = error,
                errorMessage = null,
            )
        }
    }

    // ---- Input manual usia & jenis kelamin ----

    fun onAgeInputChanged(newText: String) {
        val digits = newText.filter(Char::isDigit).take(3)
        _extras.update { it.copy(ageInput = digits, ageError = ageErrorFor(digits)) }
    }

    fun onAgeIncrement() {
        val next = ((_extras.value.ageMonths ?: 0) + 1).coerceAtMost(999)
        onAgeInputChanged(next.toString())
    }

    fun onAgeDecrement() {
        val current = _extras.value.ageMonths ?: return
        onAgeInputChanged((current - 1).coerceAtLeast(MIN_AGE_MONTHS).toString())
    }

    fun onGenderChanged(gender: String) {
        _extras.update { it.copy(genderInput = gender) }
    }

    private fun ageErrorFor(digits: String): String? {
        val months = digits.toIntOrNull() ?: return null
        return if (months in MIN_AGE_MONTHS..MAX_AGE_MONTHS) null else AGE_RANGE_ERROR
    }

    // ---- Dialog izin lokasi, pemilih wilayah, dan dialog gagal hitung ----

    /** Menampilkan dialog izin lokasi sekali saja per sesi layar. */
    fun promptLocationPermissionOnce() {
        if (permissionPromptShown) return
        permissionPromptShown = true
        _extras.update { it.copy(showLocationPermissionDialog = true) }
    }

    fun onDismissLocationPermissionDialog() {
        _extras.update { it.copy(showLocationPermissionDialog = false) }
    }

    fun onChooseManualFromPermissionDialog() {
        _extras.update { it.copy(showLocationPermissionDialog = false, showRegionSheet = true) }
    }

    fun onOpenRegionSheet() {
        _extras.update { it.copy(showRegionSheet = true) }
    }

    fun onDismissRegionSheet() {
        _extras.update { it.copy(showRegionSheet = false) }
    }

    fun onUseManualRegion() {
        _uiState.update { it.copy(locationMode = LocationMode.MANUAL) }
        _extras.update { it.copy(showRegionSheet = false) }
    }

    fun onDismissCalculationErrorDialog() {
        _extras.update { it.copy(showCalculationErrorDialog = false) }
    }

    fun onRetryCalculation() {
        _extras.update { it.copy(showCalculationErrorDialog = false) }
        submitScreening()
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

        if (!_extras.value.isAgeValid) {
            _extras.update { it.copy(ageError = it.ageError ?: "Usia wajib diisi.") }
            return
        }

        val heightFloat = currentState.heightCmInput.trim().replace(',', '.').toFloatOrNull()
        if (heightFloat == null || !heightFloat.isFinite() || heightFloat <= 0f) {
            _uiState.update { it.copy(heightError = HEIGHT_ERROR) }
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
            val startTime = System.currentTimeMillis()
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }

            val result = performScreeningUseCase(
                childId = childIdArg,
                heightCm = heightCm,
                locationInput = locationInput,
                confirmedHeightWarning = confirmedWarning,
                customAgeMonths = _extras.value.ageMonths,
            )

            val elapsedTime = System.currentTimeMillis() - startTime
            val minLoadingMillis = 1000L
            if (elapsedTime < minLoadingMillis) {
                delay(minLoadingMillis - elapsedTime)
            }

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
                                    errorMessage = SESSION_EXPIRED_MESSAGE,
                                )
                            }
                            _extras.update { it.copy(isSessionExpired = true) }
                        }
                        // Sesuai Hi-Fi: gagal hitung/simpan ditampilkan sebagai dialog "Coba Lagi".
                        is PerformScreeningError.InferenceFailed,
                        is PerformScreeningError.SaveFailed,
                        -> {
                            _uiState.update { it.copy(isSubmitting = false) }
                            _extras.update { it.copy(showCalculationErrorDialog = true) }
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
