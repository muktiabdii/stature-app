package com.stature.app.data.remote.interceptor

import javax.inject.Inject

/**
 * Implementasi stub [TokenProvider] untuk Fase 4.1.
 *
 * Selalu mengembalikan null sehingga header Authorization tidak dikirim.
 * Akan diganti dengan implementasi berbasis secure storage pada Fase 4.2.
 */
class NoOpTokenProvider @Inject constructor() : TokenProvider {
    override fun getToken(): String? = null
    override fun getTokenForSession(expectedGeneration: Long, expectedUserId: String?): String? = null
}
