package com.stature.app.feature.auth.privacy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.domain.usecase.SavePrivacyConsentUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel untuk mengelola persetujuan privasi pengguna (MOB-12).
 */
@HiltViewModel
class PrivacyConsentViewModel @Inject constructor(
    private val savePrivacyConsentUseCase: SavePrivacyConsentUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrivacyConsentUiState())
    val uiState: StateFlow<PrivacyConsentUiState> = _uiState.asStateFlow()

    fun acceptConsent() {
        if (_uiState.value.isLoading || _uiState.value.isConsentSaved) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val saved = savePrivacyConsentUseCase(accepted = true)
            _uiState.update { it.copy(isLoading = false, isConsentSaved = saved) }
        }
    }
}
