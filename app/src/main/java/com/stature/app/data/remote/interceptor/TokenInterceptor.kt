package com.stature.app.data.remote.interceptor

import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject

/**
 * OkHttp interceptor yang menambahkan header `Authorization: Bearer <token>`
 * pada setiap request yang membutuhkan autentikasi.
 *
 * **Invarian (Checkpoint 7.2B.1 / OF-15):**
 * - Endpoint `/auth/login` tidak pernah menerima header `Authorization` lama.
 * - Endpoint `/sync/` **wajib** memiliki [SessionRequestTag] non-null; jika tidak ada,
 *   interceptor menolak secara fail-closed dengan [SessionInvalidatedException].
 * - Untuk request bertag, validasi snapshot sesi, pembacaan token, dan pembentukan header
 *   berasal dari satu snapshot atomik di [TokenProvider.getTokenForSession].
 */
class TokenInterceptor @Inject constructor(
    private val tokenProvider: TokenProvider,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val path = originalRequest.url.encodedPath
        val sessionTag = originalRequest.tag(SessionRequestTag::class.java)

        val request = when {
            path.endsWith("/auth/login") -> originalRequest

            path.contains("/sync/") && sessionTag == null -> {
                throw SessionInvalidatedException(
                    "Sync request missing required SessionRequestTag",
                )
            }

            sessionTag != null -> {
                val boundToken = tokenProvider.getTokenForSession(
                    expectedGeneration = sessionTag.generation,
                    expectedUserId = sessionTag.userId,
                ) ?: throw SessionInvalidatedException(
                    "Session mismatch or invalidated for bound request",
                )
                originalRequest.newBuilder()
                    .header("Authorization", "Bearer $boundToken")
                    .build()
            }

            else -> {
                val token = tokenProvider.getToken()
                if (token != null) {
                    originalRequest.newBuilder()
                        .header("Authorization", "Bearer $token")
                        .build()
                } else {
                    originalRequest
                }
            }
        }
        return chain.proceed(request)
    }
}
