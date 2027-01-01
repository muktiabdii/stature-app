package com.stature.app.feature.history

import androidx.annotation.StringRes
import com.stature.app.domain.model.ActiveScreeningItem
import java.time.LocalDate

/**
 * UI State untuk layar Pusat Riwayat Skrining Global.
 */
data class HistoryUiState(
    val screenings: List<ActiveScreeningItem> = emptyList(),
    val todayDate: LocalDate? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    @param:StringRes val errorMessageRes: Int? = null,
)
