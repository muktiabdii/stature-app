package com.stature.app.feature.child.form

import androidx.annotation.StringRes

/**
 * UI State untuk form tambah dan edit profil anak.
 */
data class ChildFormUiState(
    val childId: String? = null,
    val name: String = "",
    val dateOfBirth: String = "",
    val displayDateOfBirth: String = "",
    val ageText: String? = null,
    val gender: String = "MALE",
    val address: String = "",
    val workRegionText: String = "",
    val nameError: String? = null,
    val dobError: String? = null,
    val addressError: String? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val saveSuccess: Boolean = false,
    val editLoadFailed: Boolean = false,
    val editNotFound: Boolean = false,
    val isSessionExpired: Boolean = false,
    val errorMessage: String? = null,
    @param:StringRes val errorMessageRes: Int? = null,
) {
    val isEditMode: Boolean
        get() = !childId.isNullOrBlank()
}
