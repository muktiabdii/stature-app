package com.stature.app.feature.child.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.usecase.GetChildDetailUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel untuk mengelola layar detail profil anak.
 */
@HiltViewModel
class ChildDetailViewModel @Inject constructor(
    private val getChildDetailUseCase: GetChildDetailUseCase,
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val childIdArg: String = checkNotNull(savedStateHandle.get<String>("childId"))

    private val _uiState = MutableStateFlow(ChildDetailUiState(isLoading = true))
    val uiState: StateFlow<ChildDetailUiState> = _uiState.asStateFlow()

    init {
        observeChildDetail()
    }

    private fun observeChildDetail() {
        viewModelScope.launch(dispatchers.io) {
            try {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                getChildDetailUseCase(childIdArg).collect { child ->
                    _uiState.update {
                        it.copy(
                            child = child,
                            isLoading = false,
                            isNotFound = child == null,
                        )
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
    }
}
