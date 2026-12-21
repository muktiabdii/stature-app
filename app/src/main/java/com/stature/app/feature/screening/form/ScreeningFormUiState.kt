package com.stature.app.feature.screening.form

import com.stature.app.domain.model.Gender
import com.stature.app.feature.screening.form.components.LocationMode

/**
 * UI State untuk form skrining antropometri.
 */
data class ScreeningFormUiState(
    val childId: String = "",
    val childName: String = "",
    val gender: Gender = Gender.MALE,
    val dateOfBirthIso: String = "",
    val displayDateOfBirth: String = "",
    val ageMonths: Int? = null,
    val ageText: String? = null,
    val isChildInactive: Boolean = false,
    val isAgeInvalid: Boolean = false,

    val heightCmInput: String = "",
    val heightError: String? = null,

    val locationMode: LocationMode = LocationMode.GPS,
    val gpsLatitude: Double? = null,
    val gpsLongitude: Double? = null,
    val isFetchingGps: Boolean = false,
    val gpsErrorText: String? = null,

    val workRegionCode: String = "",
    val workRegionText: String = "",

    val showHeightWarningDialog: Boolean = false,
    val pendingHeightCmWarning: Float? = null,

    val isLoadingChild: Boolean = true,
    val isSubmitting: Boolean = false,
    val submissionSuccessScreeningId: String? = null,
    val errorMessage: String? = null,
) {
    /** Form valid dan tombol submit aktif jika kondisi dasar terpenuhi. */
    val isFormValid: Boolean
        get() {
            if (isLoadingChild || isChildInactive || isAgeInvalid || isSubmitting) return false
            val heightFloat = heightCmInput.trim().toFloatOrNull() ?: return false
            if (!heightFloat.isFinite() || (heightFloat <= 0f)) return false

            return when (locationMode) {
                LocationMode.GPS -> gpsLatitude != null && gpsLongitude != null
                LocationMode.MANUAL -> workRegionCode.isNotBlank()
            }
        }
}
