package com.stature.app.feature.profile

/**
 * Representasi state UI untuk layar Akun (`ProfileScreen`).
 */
data class ProfileUiState(
    val isLoading: Boolean = true,
    val userName: String? = null,
    val userEmail: String? = null,
    val workRegionHierarchy: String? = null,
    val lastSuccessfulSyncAt: String? = null,
    val pendingCount: Int = 0,
    val syncingCount: Int = 0,
    val failedCount: Int = 0,
    val conflictCount: Int = 0,
    val showLogoutDialog: Boolean = false,
    val isLoggingOut: Boolean = false,
    val logoutSuccess: Boolean = false,
    val hasLogoutError: Boolean = false,
    val hasLoadError: Boolean = false,
) {
    val attentionCount: Int
        get() = failedCount + conflictCount

    val totalUnsyncedCount: Int
        get() = pendingCount + syncingCount + failedCount + conflictCount
}
