package com.stature.app.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Abstraksi akses data preferensi pengguna dan status konfigurasi lokal.
 */
interface UserPreferencesRepository {

    /**
     * Mengembalikan Flow boolean status persetujuan privasi.
     */
    fun isPrivacyConsentAccepted(): Flow<Boolean>

    /**
     * Mengembalikan status persetujuan privasi (suspend).
     */
    suspend fun getPrivacyConsentAccepted(): Boolean

    /**
     * Menyimpan status persetujuan privasi.
     */
    suspend fun setPrivacyConsentAccepted(accepted: Boolean)
}
