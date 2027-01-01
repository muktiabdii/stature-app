package com.stature.app.feature.child.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.R
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.core.common.util.DateTimeUtils
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.CreateChildUseCase
import com.stature.app.domain.usecase.EditChildUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.SaveChildError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * ViewModel untuk form tambah dan edit profil anak.
 */
@HiltViewModel
class ChildFormViewModel @Inject constructor(
    private val createChildUseCase: CreateChildUseCase,
    private val editChildUseCase: EditChildUseCase,
    private val getChildDetailUseCase: GetChildDetailUseCase,
    private val checkSessionUseCase: CheckSessionUseCase,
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
        refreshSessionStatus()
        loadWorkRegionInfo()
        if (isEditMode && childIdArg != null) {
            loadChildForEdit(childIdArg)
        }
    }

    /**
     * Memeriksa status sesi melalui [CheckSessionUseCase] saat form dibuka atau kembali aktif.
     */
    fun refreshSessionStatus() {
        viewModelScope.launch(dispatchers.io) {
            val isExpired = when (checkSessionUseCase()) {
                is SessionStatus.Active,
                is SessionStatus.OfflineGracePeriod,
                -> false
                is SessionStatus.Expired,
                is SessionStatus.Unauthenticated,
                -> true
            }
            _uiState.update { it.copy(isSessionExpired = isExpired) }
        }
    }

    private fun loadWorkRegionInfo() {
        viewModelScope.launch(dispatchers.io) {
            val user = localUserRepository.getLocalUser()
            val regionCode = user?.workRegionCode ?: return@launch
            val hierarchy = administrativeRegionRepository.resolveRegionHierarchy(regionCode)
            _uiState.update { it.copy(workRegionText = hierarchy) }
        }
    }

    fun loadChildForEdit(childId: String) {
        viewModelScope.launch(dispatchers.io) {
            try {
                _uiState.update {
                    it.copy(
                        isLoading = true,
                        editLoadFailed = false,
                        editNotFound = false,
                        errorMessage = null,
                        errorMessageRes = null,
                    )
                }
                val child = getChildDetailUseCase(childId).firstOrNull()
                if (child != null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            editLoadFailed = false,
                            editNotFound = false,
                            name = child.name,
                            dateOfBirth = child.dateOfBirth,
                            displayDateOfBirth = DateTimeUtils.formatIndonesianDate(child.dateOfBirth),
                            ageText = DateTimeUtils.calculateAgeText(child.dateOfBirth, clock),
                            gender = child.gender.name,
                            address = child.address,
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            editLoadFailed = true,
                            editNotFound = true,
                            errorMessage = null,
                            errorMessageRes = R.string.child_form_edit_not_found_title,
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        editLoadFailed = true,
                        editNotFound = false,
                        errorMessage = null,
                        errorMessageRes = R.string.child_form_load_error,
                    )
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
                displayDateOfBirth = DateTimeUtils.formatIndonesianDate(dob),
                ageText = DateTimeUtils.calculateAgeText(dob, clock),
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

    fun saveChild() {
        val currentState = _uiState.value
        if (currentState.isSaving || currentState.isSessionExpired) return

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
                dobError = "Format tanggal lahir tidak valid."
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
                val localUser = localUserRepository.getLocalUser()
                if (localUser == null) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            isSessionExpired = true,
                            errorMessage = null,
                            errorMessageRes = null,
                        )
                    }
                    return@launch
                }

                _uiState.update { it.copy(isSaving = true, errorMessage = null, errorMessageRes = null) }
                val userId = localUser.userId
                val regionCode = localUser.workRegionCode

                val result = if (isEditMode && childIdArg != null) {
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

                when (result) {
                    is AppResult.Success -> {
                        _uiState.update { it.copy(isSaving = false, saveSuccess = true) }
                    }
                    is AppResult.Failure -> when (result.error) {
                        SaveChildError.UserNotAuthenticated -> {
                            _uiState.update {
                                it.copy(
                                    isSaving = false,
                                    isSessionExpired = true,
                                    errorMessage = null,
                                    errorMessageRes = null,
                                )
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = null,
                        errorMessageRes = R.string.child_form_save_error,
                    )
                }
            }
        }
    }
}
