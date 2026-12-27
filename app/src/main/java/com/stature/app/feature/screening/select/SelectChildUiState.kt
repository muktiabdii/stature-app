package com.stature.app.feature.screening.select

import com.stature.app.domain.model.Child
import java.time.LocalDate

/**
 * Representasi state UI untuk layar Pilih Anak sebelum skrining.
 *
 * Hanya mengizinkan pemilihan maksimal 1 profil anak aktif ([selectedChildId]).
 */
data class SelectChildUiState(
    val isLoading: Boolean = true,
    val children: List<Child> = emptyList(),
    val hasAnyActiveChild: Boolean = false,
    val searchQuery: String = "",
    val selectedChildId: String? = null,
    val todayDate: LocalDate? = null,
    val errorMessage: String? = null,
) {
    val canProceed: Boolean
        get() = selectedChildId != null
}
