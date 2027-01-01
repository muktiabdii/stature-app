package com.stature.app.feature.child.list

import androidx.annotation.StringRes
import com.stature.app.domain.model.Child
import java.time.LocalDate

/**
 * Filter status profil anak pada daftar.
 */
enum class ChildStatusFilter {
    ALL,
    ACTIVE,
    INACTIVE,
}

/**
 * UI State untuk layar Daftar Profil Anak (Child List).
 */
data class ChildListUiState(
    val children: List<Child> = emptyList(),
    val searchQuery: String = "",
    val statusFilter: ChildStatusFilter = ChildStatusFilter.ALL,
    val todayDate: LocalDate? = null,
    val isLoading: Boolean = false,
    val isSessionExpired: Boolean = false,
    val errorMessage: String? = null,
    @param:StringRes val errorMessageRes: Int? = null,
)
