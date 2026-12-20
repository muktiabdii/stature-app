package com.stature.app.feature.auth.region

/**
 * Status hasil penyiapan data wilayah administratif.
 */
sealed interface RegionSetupStatus {
    object Loading : RegionSetupStatus
    data class Success(val activeRegionName: String) : RegionSetupStatus
    data class Error(val errorMessage: String? = null) : RegionSetupStatus
}

/**
 * State UI untuk AdministrativeRegionSetupScreen.
 */
data class RegionSetupUiState(
    val status: RegionSetupStatus = RegionSetupStatus.Loading,
    val progress: Float = 0.0f,
)
