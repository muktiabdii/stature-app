package com.stature.app.feature.child.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.R
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetChildrenUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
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
 * ViewModel untuk mengelola daftar profil anak (Fase Fitur 1).
 */
@HiltViewModel
class ChildListViewModel @Inject constructor(
    private val getChildrenUseCase: GetChildrenUseCase,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChildListUiState(isLoading = true))
    val uiState: StateFlow<ChildListUiState> = _uiState.asStateFlow()

    private var allChildrenCache: List<Child> = emptyList()
    private var observeJob: Job? = null

    init {
        refreshSessionStatus()
        observeChildren()
        startMidnightTicker()
    }

    /**
     * Memperbarui status sesi pengguna menggunakan [CheckSessionUseCase] agar tombol
     * Tambah Anak mengikuti pembatasan masa tenggang 7 hari.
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

    fun observeChildren() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, errorMessageRes = null) }
            getChildrenUseCase()
                .catch {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null,
                            errorMessageRes = R.string.child_list_load_error_message,
                        )
                    }
                }
                .collect { children ->
                    allChildrenCache = children
                    updateFilteredList()
                }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        updateFilteredList()
    }

    fun onStatusFilterChanged(filter: ChildStatusFilter) {
        _uiState.update { it.copy(statusFilter = filter) }
        updateFilteredList()
    }

    private fun updateFilteredList() {
        val currentState = _uiState.value
        val filtered = allChildrenCache.filter { child ->
            val matchesQuery = currentState.searchQuery.isBlank() ||
                child.name.contains(currentState.searchQuery, ignoreCase = true)
            val matchesFilter = when (currentState.statusFilter) {
                ChildStatusFilter.ALL -> true
                ChildStatusFilter.ACTIVE -> child.recordStatus.equals("ACTIVE", ignoreCase = true)
                ChildStatusFilter.INACTIVE -> child.recordStatus.equals("INACTIVE", ignoreCase = true)
            }
            matchesQuery && matchesFilter
        }
        _uiState.update {
            it.copy(
                children = filtered,
                isLoading = false,
                errorMessage = null,
                errorMessageRes = null,
            )
        }
    }

    private fun startMidnightTicker() {
        viewModelScope.launch(dispatchers.io) {
            val systemZone = ZoneId.systemDefault()
            while (isActive) {
                val nowZdt = clock.now().atZone(systemZone)
                val todayDate = nowZdt.toLocalDate()
                _uiState.update { it.copy(todayDate = todayDate) }

                val nextMidnightZdt = todayDate.plusDays(1).atStartOfDay(systemZone)
                val delayMs = Duration.between(nowZdt, nextMidnightZdt).toMillis().coerceAtLeast(1000L)
                delay(delayMs)
            }
        }
    }
}
