package com.stature.app.data.remote.interceptor

/**
 * Abstraksi sumber access token untuk [TokenInterceptor].
 *
 * Fase 4.1 menyediakan implementasi stub [NoOpTokenProvider] yang selalu
 * mengembalikan null. Fase 4.2 akan menggantinya dengan implementasi berbasis
 * DataStore + Android Keystore via Hilt binding di [com.stature.app.core.di.NetworkModule].
 */
interface TokenProvider {
    /**
     * Mengembalikan access token yang tersimpan, atau null jika pengguna
     * belum login atau token belum tersedia.
     */
    fun getToken(): String?
}
