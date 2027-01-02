package com.stature.app.data.remote.interceptor

import com.stature.app.core.common.clock.AppClock
import com.stature.app.data.session.SessionStorage
import javax.inject.Inject

/**
 * Implementasi [TokenProvider] yang membaca snapshot sesi secara atomik dari [SessionStorage]
 * dan hanya mengembalikan token jika sesi aktif (tidak sedang logout, belum kedaluwarsa,
 * serta cocok dengan generasi/pemilik sesi bila diminta).
 *
 * Token kedaluwarsa tidak dikirim ke API meskipun sesi masih dalam
 * OFFLINE_GRACE_PERIOD — grace period hanya berlaku untuk fungsi lokal,
 * bukan akses API (domain-rules.md §1).
 */
class SecureTokenProvider @Inject constructor(
    private val sessionStorage: SessionStorage,
    private val clock: AppClock,
) : TokenProvider {

    override fun getToken(): String? {
        val snapshot = sessionStorage.readSessionSnapshot()
        if (snapshot.isTransitionInProgress || snapshot.hasCorruptedCredentials) return null
        val token = snapshot.token?.takeIf { it.isNotBlank() } ?: return null
        if (snapshot.userId.isNullOrBlank()) return null
        val expiresAt = snapshot.parsedExpiresAtOrNull() ?: return null
        return if (clock.now().isBefore(expiresAt)) token else null
    }

    override fun getTokenForSession(expectedGeneration: Long, expectedUserId: String?): String? {
        val snapshot = sessionStorage.readSessionSnapshot()
        return if (snapshot.isActiveFor(expectedGeneration, expectedUserId, clock.now())) {
            snapshot.token
        } else {
            null
        }
    }
}
