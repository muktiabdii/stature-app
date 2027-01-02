package com.stature.app.data.remote.interceptor

/**
 * Abstraksi sumber access token untuk [TokenInterceptor].
 *
 * Implementasi aktif: [SecureTokenProvider] yang membaca token terenkripsi
 * dari [com.stature.app.data.session.SessionStorage].
 */
interface TokenProvider {
    /**
     * Mengembalikan access token yang tersimpan dan masih aktif, atau null jika pengguna
     * belum login, sedang logout, atau token kedaluwarsa.
     */
    fun getToken(): String?

    /**
     * Mengembalikan access token hanya jika snapshot sesi saat ini masih aktif,
     * tidak sedang logout, belum kedaluwarsa, dan cocok dengan [expectedGeneration]
     * serta [expectedUserId].
     */
    fun getTokenForSession(expectedGeneration: Long, expectedUserId: String?): String?
}
