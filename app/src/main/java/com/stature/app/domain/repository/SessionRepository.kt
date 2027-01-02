package com.stature.app.domain.repository

import com.stature.app.domain.model.SessionSnapshot

/**
 * Abstraksi akses data sesi untuk domain layer.
 *
 * Menyembunyikan detail penyimpanan (SecureTokenStorage, SharedPreferences)
 * dari use case sehingga domain tidak bergantung pada data layer.
 */
interface SessionRepository {

    /**
     * Mengembalikan access token yang tersimpan, atau null jika tidak tersedia
     * atau tidak dapat didekripsi.
     */
    fun readToken(): String?

    /**
     * Mengembalikan string ISO 8601 UTC dari expires_at yang tersimpan,
     * atau null jika tidak tersedia atau tidak dapat didekripsi.
     */
    fun readExpiresAt(): String?

    /**
     * Mengembalikan snapshot atomik dari metadata sesi saat ini termasuk
     * generasi sesi, `user_id` terikat, dan status transisi logout.
     */
    fun readSessionSnapshot(): SessionSnapshot
}
