package com.stature.app.feature.child.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.model.Child
import com.stature.app.domain.usecase.GetChildrenUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel untuk mengelola daftar profil anak (Fase Fitur 1).
 */
@HiltViewModel
class ChildListViewModel @Inject constructor(
    private val getChildrenUseCase: GetChildrenUseCase,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChildListUiState(isLoading = true))
    val uiState: StateFlow<ChildListUiState> = _uiState.asStateFlow()

    private var allChildrenCache: List<Child> = emptyList()

    init {
        observeChildren()
    }

    private fun observeChildren() {
        viewModelScope.launch(dispatchers.io) {
            try {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
                getChildrenUseCase().collect { children ->
                    allChildrenCache = children
                    updateFilteredList()
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Gagal memuat daftar anak",
                    )
                }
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
        _uiState.update { it.copy(children = filtered, isLoading = false) }
    }
}
