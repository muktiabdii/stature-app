package com.stature.app.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.usecase.GetAllActiveScreeningsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel untuk mengelola layar Pusat Riwayat Skrining Global.
 */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val getAllActiveScreeningsUseCase: GetAllActiveScreeningsUseCase,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState(isLoading = true))
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        observeAllActiveScreenings()
    }

    private fun observeAllActiveScreenings() {
        viewModelScope.launch(dispatchers.io) {
            try {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                getAllActiveScreeningsUseCase().collect { items ->
                    _uiState.update {
                        it.copy(
                            screenings = items,
                            isLoading = false,
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Gagal memuat riwayat skrining",
                    )
                }
            }
        }
    }
}
