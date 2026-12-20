package com.stature.app.navigation

/**
 * State inisialisasi awal aplikasi (Startup State).
 */
sealed interface AppStartupState {

    /** Sedang memeriksa status sesi dan preferensi pengguna. */
    object Loading : AppStartupState

    /** Pengguna belum terautentikasi atau sesi telah kedaluwarsa (>7 hari). Navigasi ke Auth/LoginScreen. */
    object Unauthenticated : AppStartupState

    /** Pengguna terautentikasi tetapi belum memberikan persetujuan privasi. Navigasi ke PrivacyConsentScreen. */
    object RequiresPrivacyConsent : AppStartupState

    /** Persetujuan privasi disetujui tetapi master data wilayah belum tersimpan di lokal. Navigasi ke AdministrativeRegionSetupScreen. */
    object RequiresRegionSetup : AppStartupState

    /** Pengguna terautentikasi, persetujuan privasi diberikan, dan data wilayah lokal tersedia. Navigasi ke Home. */
    object Ready : AppStartupState
}
