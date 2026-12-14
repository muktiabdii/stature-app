package com.stature.app.data.remote.interceptor

import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

/**
 * OkHttp interceptor yang menambahkan header `Authorization: Bearer <token>`
 * pada setiap request jika token tersedia.
 *
 * Token dibaca dari [TokenProvider] pada setiap request (bukan saat konstruksi)
 * agar selalu menggunakan nilai terbaru setelah login atau token refresh.
 *
 * Request ke endpoint login tidak membutuhkan token, tetapi tidak dirugikan
 * jika header ada; server akan mengabaikannya.
 */
class TokenInterceptor @Inject constructor(
    private val tokenProvider: TokenProvider,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokenProvider.getToken()
        val request = if (token != null) {
            chain.request()
                .newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            chain.request()
        }
        return chain.proceed(request)
    }
}
