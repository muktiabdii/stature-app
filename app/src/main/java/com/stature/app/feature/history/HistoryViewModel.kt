package com.stature.app.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.R
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.usecase.GetAllActiveScreeningsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZoneId
import javax.inject.Inject

/**
 * ViewModel untuk mengelola layar Pusat Riwayat Skrining Global.
 */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val getAllActiveScreeningsUseCase: GetAllActiveScreeningsUseCase,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState(isLoading = true))
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        observeAllActiveScreenings()
        startMidnightTicker()
    }

    private fun observeAllActiveScreenings() {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, errorMessageRes = null) }
            getAllActiveScreeningsUseCase()
                .catch {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null,
                            errorMessageRes = R.string.history_load_error,
                        )
                    }
                }
                .collect { items ->
                    val todayDate = clock.now().atZone(ZoneId.of("Asia/Jakarta")).toLocalDate()
                    _uiState.update {
                        it.copy(
                            screenings = items,
                            todayDate = todayDate,
                            isLoading = false,
                            errorMessage = null,
                            errorMessageRes = null,
                        )
                    }
                }
        }
    }

    private fun startMidnightTicker() {
        viewModelScope.launch(dispatchers.io) {
            val jakartaZone = ZoneId.of("Asia/Jakarta")
            while (isActive) {
                val nowZdt = clock.now().atZone(jakartaZone)
                val todayDate = nowZdt.toLocalDate()
                _uiState.update { it.copy(todayDate = todayDate) }

                val nextMidnightZdt = todayDate.plusDays(1).atStartOfDay(jakartaZone)
                val delayMs = Duration.between(nowZdt, nextMidnightZdt).toMillis().coerceAtLeast(1000L)
                delay(delayMs)
            }
        }
    }
}
