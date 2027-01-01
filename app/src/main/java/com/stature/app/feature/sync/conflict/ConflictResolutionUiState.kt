package com.stature.app.feature.sync.conflict

import com.stature.app.domain.model.Child
import com.stature.app.domain.model.PendingServerChange

/**
 * Pilihan penyelesaian konflik OCC profil anak.
 */
enum class ConflictResolutionOption {
    USE_SERVER,
    KEEP_LOCAL,
}

/**
 * Representasi error eksplisit untuk pemuatan dan penyelesaian konflik OCC.
 */
sealed class ConflictResolutionError {
    data object ChildNotFound : ConflictResolutionError()
    data object NotInConflict : ConflictResolutionError()
    data object SnapshotNotFound : ConflictResolutionError()
    data class InvalidSnapshot(val reason: String? = null) : ConflictResolutionError()
    data object SessionInvalid : ConflictResolutionError()
    data class UnexpectedError(val message: String? = null) : ConflictResolutionError()
}

/**
 * Pasangan data lokal dan snapshot server terbaru untuk perbandingan konflik.
 */
data class ConflictData(
    val localChild: Child,
    val serverSnapshot: PendingServerChange,
)

/**
 * Status utama konten layar penyelesaian konflik.
 */
sealed class ConflictContentState {
    data object Loading : ConflictContentState()
    data class Ready(val data: ConflictData) : ConflictContentState()
    data class Error(val error: ConflictResolutionError) : ConflictContentState()
}

/**
 * UI State untuk layar penyelesaian konflik OCC profil anak.
 */
data class ConflictResolutionUiState(
    val contentState: ConflictContentState = ConflictContentState.Loading,
    val pendingConfirmation: ConflictResolutionOption? = null,
    val resolvingOption: ConflictResolutionOption? = null,
    val resolutionError: ConflictResolutionError? = null,
    val resolvedOption: ConflictResolutionOption? = null,
    val isSessionBlocked: Boolean = false,
    val isSessionUnauthenticated: Boolean = false,
) {
    val isResolving: Boolean
        get() = resolvingOption != null
}
