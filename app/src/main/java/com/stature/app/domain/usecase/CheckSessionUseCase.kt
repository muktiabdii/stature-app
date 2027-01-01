package com.stature.app.domain.usecase

import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.clock.SessionClock
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.repository.SessionRepository
import java.time.Instant
import java.time.format.DateTimeParseException
import javax.inject.Inject

/**
 * Memeriksa status sesi Nakes berdasarkan token, expiresAt, dan local_user.
 *
 * Aturan (domain-rules.md §1):
 * - Token tersedia dan [expiresAt] belum lewat → [SessionStatus.Active].
 * - Token tersedia tetapi [expiresAt] sudah lewat ≤ 7 hari → [SessionStatus.OfflineGracePeriod].
 * - [expiresAt] sudah lewat > 7 hari → [SessionStatus.Expired].
 * - Token, expiresAt, atau local_user tidak tersedia/tidak valid → [SessionStatus.Unauthenticated].
 *
 * Catatan: use case ini tidak memvalidasi tanda tangan JWT. Status [SessionStatus.Active]
 * hanya berarti token tersedia dan belum melewati [expiresAt] dari response server.
 * Server tetap menjadi otoritas terakhir untuk validitas token.
 *
 * Grace period dihitung dari [expiresAt], bukan dari waktu login atau waktu
 * perangkat offline (domain-rules.md §1).
 *
 * Dispatcher diatur oleh pemanggil (ViewModel); use case ini tidak menetapkan
 * dispatcher sendiri.
 */
class CheckSessionUseCase @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val localUserRepository: LocalUserRepository,
    @param:SessionClock private val clock: AppClock,
) {
    suspend operator fun invoke(): SessionStatus {
        // Baca token — null berarti belum pernah login atau storage tidak dapat didekripsi
        val token = sessionRepository.readToken()
            ?: return SessionStatus.Unauthenticated

        // Baca dan parse expiresAt — null atau format tidak valid berarti data tidak lengkap
        val expiresAtString = sessionRepository.readExpiresAt()
            ?: return SessionStatus.Unauthenticated

        val expiresAt = parseInstantSafely(expiresAtString)
            ?: return SessionStatus.Unauthenticated

        // Baca local_user — harus ada untuk sesi yang valid
        val localUser: LocalUser = localUserRepository.getLocalUser()
            ?: return SessionStatus.Unauthenticated

        val now = clock.now()

        return when {
            // Token masih berlaku
            now.isBefore(expiresAt) -> SessionStatus.Active(localUser)

            // Token kedaluwarsa tapi dalam masa tenggang 7 hari
            now.isBefore(expiresAt.plus(GRACE_PERIOD)) -> SessionStatus.OfflineGracePeriod(localUser)

            // Masa tenggang habis
            else -> SessionStatus.Expired
        }
    }

    /**
     * Mem-parse string ISO 8601 UTC ke [Instant] secara aman.
     * Mengembalikan null jika format tidak valid daripada melempar exception.
     */
    private fun parseInstantSafely(value: String): Instant? = try {
        Instant.parse(value)
    } catch (_: DateTimeParseException) {
        null
    } catch (_: Exception) {
        null
    }

    companion object {
        private val GRACE_PERIOD = java.time.Duration.ofDays(7)
    }
}
