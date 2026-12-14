package com.stature.app.data.remote.interceptor

import com.stature.app.core.common.clock.AppClock
import com.stature.app.data.session.SecureTokenStorage
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.inject.Inject

/**
 * Implementasi [TokenProvider] yang membaca token dari [SecureTokenStorage]
 * dan hanya mengembalikannya jika token masih berlaku berdasarkan [expiresAt].
 *
 * Token dibaca pada setiap pemanggilan agar selalu mencerminkan state terbaru
 * setelah login atau logout tanpa perlu recreate interceptor. Pemanggilan
 * synchronous kompatibel dengan OkHttp interceptor chain.
 *
 * Token dikembalikan null jika:
 * - Token tidak ada atau tidak dapat didekripsi.
 * - expiresAt tidak ada, tidak dapat didekripsi, atau tidak dapat di-parse.
 * - Waktu sekarang sudah melewati expiresAt (token kedaluwarsa).
 *
 * Token kedaluwarsa tidak dikirim ke API meskipun sesi masih dalam
 * OFFLINE_GRACE_PERIOD — grace period hanya berlaku untuk fungsi lokal,
 * bukan akses API (domain-rules.md §1).
 */
class SecureTokenProvider @Inject constructor(
    private val tokenStorage: SecureTokenStorage,
    private val clock: AppClock,
) : TokenProvider {

    override fun getToken(): String? {
        val token = tokenStorage.readToken() ?: return null
        val expiresAt = readExpiresAtInstant() ?: return null
        return if (clock.now().isBefore(expiresAt)) token else null
    }

    private fun readExpiresAtInstant(): Instant? {
        val raw = tokenStorage.readExpiresAt() ?: return null
        return try {
            Instant.parse(raw)
        } catch (_: DateTimeParseException) {
            null
        } catch (_: Exception) {
            null
        }
    }
}
