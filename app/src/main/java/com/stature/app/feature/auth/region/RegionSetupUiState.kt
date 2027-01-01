package com.stature.app.feature.auth.region

/**
 * Kategori kegagalan penyiapan wilayah agar pesan UI sesuai penyebab aktual.
 */
enum class RegionSetupErrorKind {
    NO_CONNECTIVITY,
    TIMEOUT,
    SERVER_ERROR,
    AUTH_ERROR,
    REGION_MISSING,
    UNKNOWN,
}

/**
 * Status hasil penyiapan data wilayah administratif.
 */
sealed interface RegionSetupStatus {
    object Loading : RegionSetupStatus
    data class Success(val activeRegionName: String) : RegionSetupStatus
    data class Error(
        val kind: RegionSetupErrorKind = RegionSetupErrorKind.UNKNOWN,
        val errorMessage: String? = null,
    ) : RegionSetupStatus
}

/**
 * State UI untuk AdministrativeRegionSetupScreen.
 */
data class RegionSetupUiState(
    val status: RegionSetupStatus = RegionSetupStatus.Loading,
    val progress: Float = 0.0f,
)
