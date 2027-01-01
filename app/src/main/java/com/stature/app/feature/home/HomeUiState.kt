package com.stature.app.feature.home

import com.stature.app.domain.model.ActiveScreeningItem
import java.time.LocalDate

/**
 * Mode status sesi yang ditampilkan di Beranda (Design System §2.4 & docs/domain-rules.md §1).
 */
enum class HomeSessionMode {
    ACTIVE,
    OFFLINE_GRACE_PERIOD,
    EXPIRED,
    UNAUTHENTICATED,
}

/**
 * Representasi state UI untuk layar Beranda (`HomeScreen`).
 */
data class HomeUiState(
    val isLoading: Boolean = true,
    val userName: String? = null,
    val workRegionName: String? = null,
    val isOnline: Boolean = true,
    val sessionMode: HomeSessionMode = HomeSessionMode.ACTIVE,
    val graceDaysRemaining: Int? = null,
    val pendingCount: Int = 0,
    val syncingCount: Int = 0,
    val failedCount: Int = 0,
    val conflictCount: Int = 0,
    val isSyncing: Boolean = false,
    val lastSuccessfulSyncAt: String? = null,
    val recentScreenings: List<ActiveScreeningItem> = emptyList(),
    val todayDate: LocalDate? = null,
    val hasEnqueueError: Boolean = false,
    val hasLoadError: Boolean = false,
) {
    val firstName: String?
        get() = userName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.substringBefore(' ')

    val canStartScreening: Boolean
        get() = sessionMode == HomeSessionMode.ACTIVE ||
            sessionMode == HomeSessionMode.OFFLINE_GRACE_PERIOD

    val attentionCount: Int
        get() = failedCount + conflictCount

    val totalUnsyncedCount: Int
        get() = pendingCount + syncingCount + failedCount + conflictCount

    val canSendNow: Boolean
        get() = isOnline &&
            sessionMode == HomeSessionMode.ACTIVE &&
            !isSyncing &&
            pendingCount > 0
}
