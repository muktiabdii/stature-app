package com.stature.app.data.remote.interceptor

import com.stature.app.domain.model.SessionAuthContext

/**
 * Tag OkHttp in-memory untuk mengikat request sinkronisasi ke konteks sesi tertentu.
 *
 * Tidak pernah diserialisasi ke header atau body HTTP sehingga kontrak API tetap tidak berubah.
 */
data class SessionRequestTag(
    val generation: Long,
    val userId: String?,
) {
    companion object {
        fun from(context: SessionAuthContext): SessionRequestTag = SessionRequestTag(
            generation = context.generation,
            userId = context.userId,
        )
    }
}

/**
 * Dilempar oleh [TokenInterceptor] ketika sesi telah berubah, kedaluwarsa, atau sedang
 * dalam transisi logout sebelum request dikirim ke jaringan.
 *
 * Sengaja BUKAN turunan `IOException` agar tidak diklasifikasikan sebagai
 * `NoConnectivity` (yang akan memicu retry dan menaikkan `sync_attempt_count`).
 */
class SessionInvalidatedException(
    message: String = "Session invalidated before sending request",
) : RuntimeException(message)
