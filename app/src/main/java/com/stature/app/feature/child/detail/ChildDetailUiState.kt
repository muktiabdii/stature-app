package com.stature.app.feature.child.detail

import androidx.annotation.StringRes
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.Screening

/**
 * UI State untuk layar Detail Profil Anak.
 */
data class ChildDetailUiState(
    val child: Child? = null,
    val screenings: List<Screening> = emptyList(),
    val displayDateOfBirth: String = "",
    val ageText: String? = null,
    val workRegionText: String = "",
    val isLoading: Boolean = true,
    val isNotFound: Boolean = false,
    val isSessionExpired: Boolean = false,
    val errorMessage: String? = null,
    @param:StringRes val errorMessageRes: Int? = null,
    @param:StringRes val historyErrorMessageRes: Int? = null,
) {
    val isActive: Boolean
        get() = child?.recordStatus.equals("ACTIVE", ignoreCase = true)
}
