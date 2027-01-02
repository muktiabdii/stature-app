package com.stature.app.domain.model

import java.time.Instant
import java.time.format.DateTimeParseException

/**
 * Status kepemilikan data operasional lokal (`children`, `screenings`,
 * `pending_server_changes`, `sync_state("CHILDREN")`) yang disimpan secara durable
 * terpisah dari identitas sesi aktif.
 */
enum class DataOwnershipState {
    NONE,
    OWNED,
    UNVERIFIED,
}

/**
 * Fase persisten dari transisi account switching / work region transition
 * agar recovery tidak pernah menebak dari jumlah baris database (Checkpoint 7.2C.1).
 */
enum class TransitionPhase {
    NONE,
    CLEANUP_PENDING,
    CLEANUP_COMMITTED,
    CREDENTIALS_STAGED,
}

/**
 * Metadata kepemilikan data operasional lokal yang bertahan melewati logout
 * dan pembersihan kredensial.
 */
data class DataOwnership(
    val state: DataOwnershipState = DataOwnershipState.NONE,
    val ownerUserId: String? = null,
)

/**
 * Snapshot konsisten dari metadata sesi yang dibaca secara atomik dari storage sesi.
 */
data class SessionSnapshot(
    val generation: Long = 0L,
    val token: String? = null,
    val expiresAt: String? = null,
    val userId: String? = null,
    val isLogoutInProgress: Boolean = false,
    val isLoginInProgress: Boolean = false,
    val isAccountSwitchInProgress: Boolean = false,
    val isRegionChangeInProgress: Boolean = false,
    val transitionPhase: TransitionPhase = TransitionPhase.NONE,
    val hasCorruptedCredentials: Boolean = false,
    val dataOwnership: DataOwnership = DataOwnership(),
    val lastWorkRegionCode: String? = null,
    val hasWorkRegionMismatch: Boolean = false,
) {
    /** True bila ada transisi sesi (login, logout, account switching, atau region change) aktif. */
    val isTransitionInProgress: Boolean
        get() = isLogoutInProgress ||
            isLoginInProgress ||
            isAccountSwitchInProgress ||
            isRegionChangeInProgress

    /**
     * Memeriksa apakah snapshot ini masih aktif dan cocok secara KETAT dengan konteks sesi
     * yang ditangkap (OF-15 & OF-17: tidak ada bypass `userId == null`).
     */
    fun isActiveFor(
        expectedGeneration: Long,
        expectedUserId: String?,
        now: Instant,
    ): Boolean {
        if (isTransitionInProgress) return false
        if (hasCorruptedCredentials) return false
        if (generation != expectedGeneration) return false
        if (token.isNullOrBlank()) return false
        if (expectedUserId.isNullOrBlank() || userId.isNullOrBlank()) return false
        if (userId != expectedUserId) return false
        val parsedExpiresAt = parseExpiresAtSafely(expiresAt) ?: return false
        return now.isBefore(parsedExpiresAt)
    }

    /**
     * Mem-parse [expiresAt] ISO 8601 UTC secara aman tanpa melempar exception.
     */
    fun parsedExpiresAtOrNull(): Instant? = parseExpiresAtSafely(expiresAt)

    private fun parseExpiresAtSafely(value: String?): Instant? {
        if (value == null) return null
        return try {
            Instant.parse(value)
        } catch (_: DateTimeParseException) {
            null
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Konteks autentikasi immutable yang ditangkap pada awal operasi sinkronisasi.
 */
data class SessionAuthContext(
    val generation: Long,
    val userId: String,
)
