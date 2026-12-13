package com.stature.app.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

// ── Color scheme (§12.2 design-system.md) ────────────────────────────────────
// Dynamic Color dinonaktifkan — warna Stature harus konsisten di semua perangkat.
// Dark mode belum ditentukan dalam dokumentasi; tidak diimplementasikan.

private val StatureLightColors = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    primaryContainer = SoftMint,
    onPrimaryContainer = DeepTeal,

    secondary = TealGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCBE5E1),
    onSecondaryContainer = DeepTeal,

    // Accent (Warm Orange) dipetakan ke tertiary Material 3.
    // onTertiary adalah Charcoal, bukan putih — kontras putih di atas orange gagal (§2.5).
    tertiary = WarmOrange,
    onTertiary = Charcoal,
    tertiaryContainer = Color(0xFFFCE6CD),
    onTertiaryContainer = Color(0xFF5A3410),

    background = OffWhite,
    onBackground = Charcoal,

    surface = SurfaceWhite,
    onSurface = Charcoal,
    surfaceVariant = SoftMint,
    onSurfaceVariant = TextSecondary,

    outline = OutlineColor,
    outlineVariant = DividerColor,

    // Error menggunakan Strong agar teks putih lulus kontras (§2.5).
    error = ErrorStrong,
    onError = Color.White,
    errorContainer = ErrorContainer,
    onErrorContainer = OnErrorContainer,

    scrim = Charcoal,
)

// ── StatureTheme ──────────────────────────────────────────────────────────────

@Composable
fun StatureTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalStatusColors provides defaultStatusColors) {
        MaterialTheme(
            colorScheme = StatureLightColors,
            typography = StatureTypography,
            shapes = StatureShapes,
            content = content,
        )
    }
}
