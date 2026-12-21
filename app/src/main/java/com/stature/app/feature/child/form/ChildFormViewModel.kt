package com.stature.app.feature.child.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.usecase.CreateChildUseCase
import com.stature.app.domain.usecase.EditChildUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val childIdArg: String? = savedStateHandle.get<String>("childId")
    val isEditMode: Boolean = !childIdArg.isNullOrBlank()

    private val _uiState = MutableStateFlow(ChildFormUiState(childId = childIdArg))
    val uiState: StateFlow<ChildFormUiState> = _uiState.asStateFlow()

    init {
        if (isEditMode && childIdArg != null) {
            loadChildForEdit(childIdArg)
        }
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
        _uiState.update { it.copy(dateOfBirth = dob, dobError = null) }
    }

    fun onGenderChanged(gender: String) {
        _uiState.update { it.copy(gender = gender) }
    }

    fun onAddressChanged(address: String) {
        _uiState.update { it.copy(address = address, addressError = null) }
    }

    fun saveChild() {
        val currentState = _uiState.value
        if (currentState.isSaving) return

        val nameError = if (currentState.name.isBlank()) "Nama anak tidak boleh kosong" else null
        val dobError = if (currentState.dateOfBirth.isBlank()) "Tanggal lahir tidak boleh kosong" else null
        val addressError = if (currentState.address.isBlank()) "Alamat tidak boleh kosong" else null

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
                _uiState.update { it.copy(isSaving = true, errorMessage = null) }
                val localUser = localUserRepository.getLocalUser()
                val userId = localUser?.userId ?: "system"
                val regionCode = localUser?.workRegionCode ?: "3573010001"

                if (isEditMode && childIdArg != null) {
                    editChildUseCase(
                        childId = childIdArg,
                        name = currentState.name.trim(),
                        dateOfBirth = currentState.dateOfBirth.trim(),
                        gender = currentState.gender,
                        address = currentState.address.trim(),
                        updatedByUserId = userId,
                    )
                } else {
                    createChildUseCase(
                        name = currentState.name.trim(),
                        dateOfBirth = currentState.dateOfBirth.trim(),
                        gender = currentState.gender,
                        address = currentState.address.trim(),
                        createdByUserId = userId,
                        assignedRegionCode = regionCode,
                    )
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
