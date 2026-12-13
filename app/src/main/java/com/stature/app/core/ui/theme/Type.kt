package com.stature.app.core.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ── Font family ───────────────────────────────────────────────────────────────
// TODO: Ganti FontFamily.Default dengan PlusJakartaSans setelah aset font
//       (plus_jakarta_sans_regular/medium/semibold/bold.ttf) ditempatkan di res/font/.
//       Contoh deklarasi (uncomment saat font tersedia):
//
// val PlusJakartaSans = FontFamily(
//     Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
//     Font(R.font.plus_jakarta_sans_medium,  FontWeight.Medium),
//     Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
//     Font(R.font.plus_jakarta_sans_bold,    FontWeight.Bold),
// )
//
// Lalu ganti setiap fontFamily = StatureFont di bawah.

private val StatureFont = FontFamily.Default

// ── Typography scale (Material 3 mapping) ────────────────────────────────────
val StatureTypography = androidx.compose.material3.Typography(
    headlineLarge = TextStyle(
        fontFamily = StatureFont,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = StatureFont,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = StatureFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = StatureFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = StatureFont,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = StatureFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = StatureFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = StatureFont,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

// ── Gaya khusus di luar skala Material 3 ─────────────────────────────────────
// Digunakan pada field angka tinggi badan dan usia saat skrining.
val NumericInputStyle = TextStyle(
    fontFamily = StatureFont,
    fontWeight = FontWeight.SemiBold,
    fontSize = 32.sp,
    lineHeight = 40.sp,
    fontFeatureSettings = "tnum", // tabular figures
)
