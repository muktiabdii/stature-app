package com.stature.app.feature.child.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.R
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.util.DateTimeUtils
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetChildScreeningsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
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
    private val checkSessionUseCase: CheckSessionUseCase,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val childIdArg: String = checkNotNull(savedStateHandle.get<String>("childId"))

    private val _uiState = MutableStateFlow(ChildDetailUiState(isLoading = true))
    val uiState: StateFlow<ChildDetailUiState> = _uiState.asStateFlow()

    private var childJob: Job? = null
    private var screeningsJob: Job? = null

    init {
        refreshSessionStatus()
        observeChildDataAndScreenings()
    }

    /**
     * Memperbarui status sesi pengguna menggunakan [CheckSessionUseCase] agar tombol
     * Mulai Skrining konsisten dengan pembatasan sesi pada HomeScreen.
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

    fun observeChildDataAndScreenings() {
        childJob?.cancel()
        screeningsJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = true,
                isNotFound = false,
                errorMessage = null,
                errorMessageRes = null,
                historyErrorMessageRes = null,
            )
        }

        // Coroutine 1: Observasi profil anak
        childJob = viewModelScope.launch(dispatchers.io) {
            getChildDetailUseCase(childIdArg)
                .catch {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isNotFound = false,
                            errorMessage = null,
                            errorMessageRes = R.string.child_detail_load_error_message,
                        )
                    }
                }
                .collect { child ->
                    if (child != null) {
                        val regionHierarchy = runCatching {
                            administrativeRegionRepository.resolveRegionHierarchy(child.assignedRegionCode)
                        }.getOrDefault("")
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
                                errorMessage = null,
                                errorMessageRes = null,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                child = null,
                                isLoading = false,
                                isNotFound = true,
                                errorMessage = null,
                                errorMessageRes = null,
                            )
                        }
                    }
                }
        }

        // Coroutine 2: Observasi riwayat skrining anak secara independen
        screeningsJob = viewModelScope.launch(dispatchers.io) {
            getChildScreeningsUseCase(childIdArg)
                .catch {
                    _uiState.update {
                        it.copy(historyErrorMessageRes = R.string.child_detail_history_load_error)
                    }
                }
                .collect { screeningsList ->
                    _uiState.update {
                        it.copy(
                            screenings = screeningsList,
                            historyErrorMessageRes = null,
                        )
                    }
                }
        }
    }
}
