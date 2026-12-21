package com.stature.app.feature.child.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetChildScreeningsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/**
 * ViewModel untuk mengelola layar detail profil anak dan riwayat skriningnya.
 */
@HiltViewModel
class ChildDetailViewModel @Inject constructor(
    private val getChildDetailUseCase: GetChildDetailUseCase,
    private val getChildScreeningsUseCase: GetChildScreeningsUseCase,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val childIdArg: String = checkNotNull(savedStateHandle.get<String>("childId"))

    private val _uiState = MutableStateFlow(ChildDetailUiState(isLoading = true))
    val uiState: StateFlow<ChildDetailUiState> = _uiState.asStateFlow()

    init {
        observeChildDataAndScreenings()
    }

    private fun observeChildDataAndScreenings() {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            launch {
                try {
                    getChildDetailUseCase(childIdArg).collect { child ->
                        if (child != null) {
                            val regionHierarchy = resolveRegion3Levels(child.assignedRegionCode)
                            val displayDob = formatIndonesianDate(child.dateOfBirth)
                            val ageText = calculateAgeText(child.dateOfBirth)
                            _uiState.update {
                                it.copy(
                                    child = child,
                                    displayDateOfBirth = displayDob,
                                    ageText = ageText,
                                    workRegionText = regionHierarchy,
                                    isLoading = false,
                                    isNotFound = false,
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    child = null,
                                    isLoading = false,
                                    isNotFound = true,
                                )
                            }
                        }
                    }
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = e.localizedMessage ?: "Gagal memuat detail profil anak",
                        )
                    }
                }
            }

            launch {
                try {
                    getChildScreeningsUseCase(childIdArg).collect { screeningsList ->
                        _uiState.update {
                            it.copy(screenings = screeningsList)
                        }
                    }
                } catch (_: Exception) {
                    // Ignore background screening observation error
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

    private fun calculateAgeText(dobString: String): String? {
        if (dobString.isBlank()) return null
        return try {
            val dob = LocalDate.parse(dobString)
            val today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
            if (dob.isAfter(today)) return null

            val period = Period.between(dob, today)
            val years = period.years
            val months = period.months

            when {
                years > 0 && months > 0 -> "$years tahun $months bulan"
                years > 0 -> "$years tahun"
                else -> "$months bulan"
            }
        } catch (_: Exception) {
            null
        }
    }
}
