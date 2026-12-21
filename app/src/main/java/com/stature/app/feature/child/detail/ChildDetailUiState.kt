package com.stature.app.feature.child.detail

import com.stature.app.domain.model.Child

/**
 * UI State untuk layar Detail Profil Anak.
 */
data class ChildDetailUiState(
    val child: Child? = null,
    val displayDateOfBirth: String = "",
    val ageText: String? = null,
    val workRegionText: String = "",
    val isLoading: Boolean = true,
    val isNotFound: Boolean = false,
    val errorMessage: String? = null,
) {
    val isActive: Boolean
        get() = child?.recordStatus.equals("ACTIVE", ignoreCase = true)
}
