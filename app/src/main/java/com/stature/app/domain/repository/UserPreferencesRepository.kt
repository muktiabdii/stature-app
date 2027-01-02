package com.stature.app.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Abstraksi akses data preferensi pengguna dan status konfigurasi lokal.
 *
 * Privacy consent terikat pada `userId` (OF-12 / Checkpoint 7.2C) sehingga
 * tidak pernah diwariskan ke akun lain maupun dari key global legacy.
 */
interface UserPreferencesRepository {

    /**
     * Mengembalikan Flow boolean status persetujuan privasi untuk [userId].
     */
    fun isPrivacyConsentAccepted(userId: String): Flow<Boolean>

    /**
     * Mengembalikan status persetujuan privasi untuk [userId] (suspend).
     */
    suspend fun getPrivacyConsentAccepted(userId: String): Boolean

    /**
     * Menyimpan status persetujuan privasi untuk [userId].
     */
    suspend fun setPrivacyConsentAccepted(userId: String, accepted: Boolean)
}
