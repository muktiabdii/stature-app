package com.stature.app.feature.child.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.util.DateTimeUtils
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetChildScreeningsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        // Coroutine 1: Observasi profil anak
        viewModelScope.launch(dispatchers.io) {
            try {
                getChildDetailUseCase(childIdArg).collect { child ->
                    if (child != null) {
                        val regionHierarchy = administrativeRegionRepository.resolveRegionHierarchy(child.assignedRegionCode)
                        val displayDob = DateTimeUtils.formatIndonesianDate(child.dateOfBirth)
                        val ageText = DateTimeUtils.calculateAgeText(child.dateOfBirth, clock)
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

        // Coroutine 2: Observasi riwayat skrining anak secara independen
        viewModelScope.launch(dispatchers.io) {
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
