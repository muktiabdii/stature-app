package com.stature.app.data.remote.interceptor

import com.stature.app.data.session.SecureTokenStorage
import javax.inject.Inject

/**
 * Implementasi [TokenProvider] yang membaca token dari [SecureTokenStorage].
 *
 * Token dibaca pada setiap pemanggilan agar selalu mencerminkan state terbaru
 * setelah login atau logout tanpa perlu recreate interceptor. Pemanggilan
 * synchronous kompatibel dengan OkHttp interceptor chain.
 *
 * Jika token tidak ada atau tidak dapat didekripsi, mengembalikan null sehingga
 * [TokenInterceptor] tidak menambahkan header Authorization.
 */
class SecureTokenProvider @Inject constructor(
    private val tokenStorage: SecureTokenStorage,
) : TokenProvider {

    override fun getToken(): String? = tokenStorage.readToken()
}
