package com.stature.app.navigation

import kotlinx.serialization.Serializable

// ── Route definitions ─────────────────────────────────────────────────────────
// Type-safe routes menggunakan @Serializable sesuai Navigation Compose 2.8+.
//
// Konvensi:
//   - Destination tanpa argumen → `object`
//   - Destination dengan argumen → `data class`

/** Auth flow — login. */
@Serializable
object Auth

/** Persetujuan privasi pada penggunaan pertama. */
@Serializable
object PrivacyConsent

/** Layar fail-closed saat wilayah kerja akun tidak cocok dengan data lokal (Checkpoint 7.2C.1). */
@Serializable
object WorkRegionMismatch

/** Penyiapan data wilayah administratif setelah persetujuan privasi (Fase 4.4.2). */
@Serializable
object RegionSetup

/** Beranda setelah login dan inisialisasi selesai. */
@Serializable
object Home

/** Daftar profil anak. */
@Serializable
object ChildList

/** Tambah profil anak. */
@Serializable
object ChildAdd

/** Detail profil anak berdasarkan childId. */
@Serializable
data class ChildDetail(val childId: String)

/** Edit profil anak berdasarkan childId. */
@Serializable
data class ChildEdit(val childId: String)

/** Pilih satu anak aktif sebelum membuka formulir skrining dari Beranda. */
@Serializable
object ScreeningSelectChild

/** Alur skrining antropometri untuk anak tertentu. */
@Serializable
data class Screening(val childId: String)

/** Hasil skrining antropometri berdasarkan screeningId. */
@Serializable
data class ScreeningResult(val screeningId: String)

/** Detail riwayat skrining antropometri berdasarkan screeningId. */
@Serializable
data class ScreeningDetail(val screeningId: String)

/** Riwayat skrining. */
@Serializable
object History

/** Pusat status sinkronisasi. */
@Serializable
object Sync

/** Layar penyelesaian konflik OCC profil anak berdasarkan childId (Tahap 5.9). */
@Serializable
data class ConflictResolution(val childId: String)

/** Profil dan pengaturan akun Nakes. */
@Serializable
object Profile

/** Informasi privasi dan pengelolaan data pada aplikasi Stature. */
@Serializable
object PrivacyInfo
