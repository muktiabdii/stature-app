package com.stature.app.feature.screening.detail

import androidx.annotation.StringRes
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus

/**
 * UI State untuk layar Detail Riwayat Skrining Antropometri.
 */
data class ScreeningDetailUiState(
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
    val lastSyncError: String? = null,
    val syncAttemptCount: Int? = null,
    val isChildInactive: Boolean = false,
    val isOnline: Boolean = true,
    val canAccessSyncApi: Boolean = false,
    val isSessionBlocked: Boolean = false,
    val isSessionUnauthenticated: Boolean = false,
    val isRetrying: Boolean = false,
    val hasRetryError: Boolean = false,
    val isLoading: Boolean = true,
    val isNotFound: Boolean = false,
    @param:StringRes val errorMessageRes: Int? = null,
)
