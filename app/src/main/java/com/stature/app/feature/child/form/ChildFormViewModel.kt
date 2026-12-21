package com.stature.app.feature.child.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.usecase.CreateChildUseCase
import com.stature.app.domain.usecase.EditChildUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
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
 * ViewModel untuk form tambah dan edit profil anak.
 */
@HiltViewModel
class ChildFormViewModel @Inject constructor(
    private val createChildUseCase: CreateChildUseCase,
    private val editChildUseCase: EditChildUseCase,
    private val getChildDetailUseCase: GetChildDetailUseCase,
    private val localUserRepository: LocalUserRepository,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val childIdArg: String? = savedStateHandle.get<String>("childId")
    val isEditMode: Boolean = !childIdArg.isNullOrBlank()

    private val _uiState = MutableStateFlow(ChildFormUiState(childId = childIdArg))
    val uiState: StateFlow<ChildFormUiState> = _uiState.asStateFlow()

    init {
        loadWorkRegionInfo()
        if (isEditMode && childIdArg != null) {
            loadChildForEdit(childIdArg)
        }
    }

    private fun loadWorkRegionInfo() {
        viewModelScope.launch(dispatchers.io) {
            val user = localUserRepository.getLocalUser()
            val regionCode = user?.workRegionCode ?: return@launch
            val hierarchy = resolveRegion3Levels(regionCode)
            _uiState.update { it.copy(workRegionText = hierarchy) }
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

    private fun loadChildForEdit(childId: String) {
        viewModelScope.launch(dispatchers.io) {
            try {
                _uiState.update { it.copy(isLoading = true) }
                val child = getChildDetailUseCase(childId).firstOrNull()
                if (child != null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            name = child.name,
                            dateOfBirth = child.dateOfBirth,
                            displayDateOfBirth = formatIndonesianDate(child.dateOfBirth),
                            ageText = calculateAgeText(child.dateOfBirth),
                            gender = child.gender.name,
                            address = child.address,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = "Profil anak tidak ditemukan")
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage)
                }
            }
        }
    }

    fun onNameChanged(name: String) {
        _uiState.update { it.copy(name = name, nameError = null) }
    }

    fun onDateOfBirthChanged(dob: String) {
        _uiState.update {
            it.copy(
                dateOfBirth = dob,
                displayDateOfBirth = formatIndonesianDate(dob),
                ageText = calculateAgeText(dob),
                dobError = null,
            )
        }
    }

    fun onGenderChanged(gender: String) {
        _uiState.update { it.copy(gender = gender) }
    }

    fun onAddressChanged(address: String) {
        _uiState.update { it.copy(address = address, addressError = null) }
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

    fun saveChild() {
        val currentState = _uiState.value
        if (currentState.isSaving) return

        val nameTrimmed = currentState.name.trim()
        val dobTrimmed = currentState.dateOfBirth.trim()
        val addressTrimmed = currentState.address.trim()

        val nameError = if (nameTrimmed.isBlank()) "Nama anak tidak boleh kosong" else null

        var dobError: String? = null
        if (dobTrimmed.isBlank()) {
            dobError = "Tanggal lahir tidak boleh kosong"
        } else {
            try {
                val dob = LocalDate.parse(dobTrimmed)
                val today = clock.now().atZone(ZoneId.systemDefault()).toLocalDate()
                if (dob.isAfter(today)) {
                    dobError = "Tanggal lahir tidak boleh di masa depan"
                }
            } catch (_: Exception) {
                dobError = "Format tanggal lahir tidak valid (YYYY-MM-DD)"
            }
        }

        val addressError = if (addressTrimmed.isBlank()) "Alamat tidak boleh kosong" else null

        if (nameError != null || dobError != null || addressError != null) {
            _uiState.update {
                it.copy(
                    nameError = nameError,
                    dobError = dobError,
                    addressError = addressError,
                )
            }
            return
        }

        viewModelScope.launch(dispatchers.io) {
            try {
                val startTime = System.currentTimeMillis()
                _uiState.update { it.copy(isSaving = true, errorMessage = null) }
                val localUser = localUserRepository.getLocalUser()
                val userId = localUser?.userId ?: "system"
                val regionCode = localUser?.workRegionCode ?: "3573010001"

                if (isEditMode && childIdArg != null) {
                    editChildUseCase(
                        childId = childIdArg,
                        name = nameTrimmed,
                        dateOfBirth = dobTrimmed,
                        gender = currentState.gender,
                        address = addressTrimmed,
                        updatedByUserId = userId,
                    )
                } else {
                    createChildUseCase(
                        name = nameTrimmed,
                        dateOfBirth = dobTrimmed,
                        gender = currentState.gender,
                        address = addressTrimmed,
                        createdByUserId = userId,
                        assignedRegionCode = regionCode,
                    )
                }

                // Menjaga durasi loading minimal 800ms agar animasi tombol terlihat halus dan tidak fluktuatif.
                val elapsedTime = System.currentTimeMillis() - startTime
                val minLoadingMillis = 800L
                if (elapsedTime < minLoadingMillis) {
                    delay(minLoadingMillis - elapsedTime)
                }

                _uiState.update { it.copy(isSaving = false, saveSuccess = true) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.localizedMessage ?: "Gagal menyimpan profil anak",
                    )
                }
            }
        }
    }
}
