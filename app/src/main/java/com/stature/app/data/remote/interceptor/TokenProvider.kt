package com.stature.app.data.remote.interceptor

/**
 * Abstraksi sumber access token untuk [TokenInterceptor].
 *
 * Implementasi aktif: [SecureTokenProvider] yang membaca token terenkripsi
 * dari [com.stature.app.data.session.SecureTokenStorage].
 */
interface TokenProvider {
    /**
     * Mengembalikan access token yang tersimpan, atau null jika pengguna
     * belum login atau token belum tersedia.
     */
    fun getToken(): String?
}
