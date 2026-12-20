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

    /** Pengguna terautentikasi dan persetujuan privasi sudah diberikan. Navigasi ke Home. */
    object Ready : AppStartupState
}
