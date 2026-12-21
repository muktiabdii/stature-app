package com.stature.app.feature.child.list

import com.stature.app.domain.model.Child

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
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)
