package com.stature.app.navigation

import kotlinx.serialization.Serializable

// ── Route definitions ─────────────────────────────────────────────────────────
// Type-safe routes menggunakan @Serializable sesuai Navigation Compose 2.8+.
//
// Konvensi:
//   - Destination tanpa argumen → `object`
//   - Destination dengan argumen → `data class`
//
// Tambahkan argumen pada class yang memerlukannya saat fitur diimplementasikan.
// Jangan mendefinisikan route sebelum ada kebutuhan nyata.

/** Startup / Splash route. */
@Serializable
object Splash

/** Auth flow — login. */
@Serializable
object Auth

/** Persetujuan privasi pada penggunaan pertama. */
@Serializable
object PrivacyConsent

/** Penyiapan data wilayah administratif setelah persetujuan privasi (Fase 4.4.2). */
@Serializable
object RegionSetup

/** Beranda setelah login dan inisialisasi selesai. */
@Serializable
object Home

/** Daftar dan detail profil anak. */
@Serializable
object Child

/** Alur skrining antropometri. */
@Serializable
object Screening

/** Riwayat skrining. */
@Serializable
object History

/** Pusat status sinkronisasi. */
@Serializable
object Sync

/** Profil dan pengaturan akun Nakes. */
@Serializable
object Profile
