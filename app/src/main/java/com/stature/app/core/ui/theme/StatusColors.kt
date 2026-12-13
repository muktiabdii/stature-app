package com.stature.app.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ── Status color tokens (§2.2 design-system.md) ──────────────────────────────
// StatusColors menyimpan warna status yang tidak memiliki slot di Material 3
// ColorScheme (Success, Warning, Information). Diakses via LocalStatusColors.
//
// Catatan Warning: onWarning adalah Charcoal, bukan putih — lihat §2.2.

@Immutable
data class StatusColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,

    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,

    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
)

val defaultStatusColors = StatusColors(
    success = SuccessStrong,
    onSuccess = SurfaceWhite,
    successContainer = SuccessContainer,
    onSuccessContainer = OnSuccessContainer,

    warning = WarningBase,
    onWarning = Charcoal,          // Warning: selalu Charcoal, bukan putih
    warningContainer = WarningContainer,
    onWarningContainer = OnWarningContainer,

    info = InfoStrong,
    onInfo = SurfaceWhite,
    infoContainer = InfoContainer,
    onInfoContainer = OnInfoContainer,
)

val LocalStatusColors = staticCompositionLocalOf { defaultStatusColors }
