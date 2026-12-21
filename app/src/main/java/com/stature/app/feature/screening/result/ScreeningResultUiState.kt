package com.stature.app.feature.screening.result

import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus

/**
 * UI State untuk layar Hasil Skrining Antropometri.
 */
data class ScreeningResultUiState(
    val screeningId: String = "",
    val childId: String = "",
    val childName: String = "",
    val gender: Gender = Gender.MALE,
    val displayDateOfBirth: String = "",
    val ageMonths: Int = 0,
    val ageText: String = "",
    val heightCm: Double = 0.0,
    val heightCmText: String = "",
    val classification: NutritionalStatus? = null,
    val screenedAtFormatted: String = "",
    val locationSource: String = "GPS",
    val locationNameText: String = "",
    val syncStatusRaw: String = "PENDING",
    val syncStatusText: String = "Menunggu dikirim",
    val isLoading: Boolean = true,
    val isNotFound: Boolean = false,
    val errorMessage: String? = null,
)
