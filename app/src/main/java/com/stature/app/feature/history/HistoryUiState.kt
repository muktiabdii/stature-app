package com.stature.app.feature.history

import com.stature.app.domain.model.ActiveScreeningItem

/**
 * UI State untuk layar Pusat Riwayat Skrining Global.
 */
data class HistoryUiState(
    val screenings: List<ActiveScreeningItem> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)
