package com.stature.app.feature.screening.select

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.model.Child
import com.stature.app.domain.usecase.GetActiveChildrenUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

private val JAKARTA_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

/**
 * ViewModel untuk layar Pilih Anak (`SelectChildScreen`).
 *
 * Mengobservasi daftar profil anak berstatus `ACTIVE` melalui [GetActiveChildrenUseCase]
 * dan memastikan hanya satu anak yang dapat dipilih dalam satu waktu.
 */
@HiltViewModel
class SelectChildViewModel @Inject constructor(
    private val getActiveChildrenUseCase: GetActiveChildrenUseCase,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SelectChildUiState(isLoading = true))
    val uiState: StateFlow<SelectChildUiState> = _uiState.asStateFlow()

    private var activeChildrenCache: List<Child> = emptyList()

    init {
        observeActiveChildren()
    }

    private fun observeActiveChildren() {
        viewModelScope.launch(dispatchers.io) {
            getActiveChildrenUseCase()
                .catch { e ->
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            errorMessage = e.localizedMessage,
                        )
                    }
                }
                .collect { activeChildren ->
                    activeChildrenCache = activeChildren
                    publishFilteredState()
                }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        publishFilteredState()
    }

    /**
     * Single-select: memilih anak baru otomatis menggantikan pilihan sebelumnya.
     * Mengetuk anak yang sudah terpilih akan membatalkan pilihan.
     */
    fun onChildClicked(childId: String) {
        if (activeChildrenCache.none { it.childId == childId }) return
        _uiState.update { state ->
            val nextSelection = if (state.selectedChildId == childId) null else childId
            state.copy(selectedChildId = nextSelection)
        }
    }

    private fun publishFilteredState() {
        val current = _uiState.value
        val query = current.searchQuery.trim()
        val filtered = if (query.isEmpty()) {
            activeChildrenCache
        } else {
            activeChildrenCache.filter { it.name.contains(query, ignoreCase = true) }
        }
        val validSelection = current.selectedChildId?.takeIf { selectedId ->
            activeChildrenCache.any { it.childId == selectedId }
        }
        val today = clock.now().atZone(JAKARTA_ZONE).toLocalDate()

        _uiState.update {
            it.copy(
                isLoading = false,
                children = filtered,
                hasAnyActiveChild = activeChildrenCache.isNotEmpty(),
                selectedChildId = validSelection,
                todayDate = today,
                errorMessage = null,
            )
        }
    }
}
