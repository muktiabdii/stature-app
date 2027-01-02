package com.stature.app.domain.usecase

import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.clock.SessionClock
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.repository.SessionRepository
import java.time.Duration
import javax.inject.Inject

/**
 * Memeriksa status sesi Nakes berdasarkan snapshot atomik, `local_user`, dan durable ownership.
 *
 * Aturan (domain-rules.md §1 & Checkpoint 7.2B.1):
 * - Fail-closed ([SessionStatus.Unauthenticated]) jika:
 *   - Sedang dalam transisi login/logout (`LOGIN_IN_PROGRESS` / `LOGOUT_IN_PROGRESS`).
 *   - Kredensial terdeteksi korup (`hasCorruptedCredentials`).
 *   - `token`, `expiresAt`, atau `session_user_id` tidak tersedia / tidak valid (OF-17: tidak ada bypass legacy).
 *   - Jumlah baris `local_user` != 1.
 *   - `session_user_id != local_user.userId`.
 *   - Durable ownership berstatus `UNVERIFIED`, atau `OWNED` oleh user berbeda.
 * - Jika valid dan `expiresAt` belum lewat → [SessionStatus.Active].
 * - Jika valid dan lewat ≤ 7 hari → [SessionStatus.OfflineGracePeriod].
 * - Jika lewat > 7 hari → [SessionStatus.Expired].
 */
class CheckSessionUseCase @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val localUserRepository: LocalUserRepository,
    @param:SessionClock private val clock: AppClock,
) {
    suspend operator fun invoke(): SessionStatus {
        val snapshot = sessionRepository.readSessionSnapshot()

        if (snapshot.isTransitionInProgress || snapshot.hasCorruptedCredentials) {
            return SessionStatus.Unauthenticated
        }

        val token = snapshot.token
        if (token.isNullOrBlank()) {
            return SessionStatus.Unauthenticated
        }

        // OF-17: sesi tanpa session_user_id ditolak secara fail-closed (re-auth wajib).
        val sessionUserId = snapshot.userId
        if (sessionUserId.isNullOrBlank()) {
            return SessionStatus.Unauthenticated
        }

        val expiresAt = snapshot.parsedExpiresAtOrNull()
            ?: return SessionStatus.Unauthenticated

        val localUsers = localUserRepository.getAllLocalUsers()
        if (localUsers.size != 1) {
            return SessionStatus.Unauthenticated
        }
        val localUser: LocalUser = localUsers.single()

        if (sessionUserId != localUser.userId) {
            return SessionStatus.Unauthenticated
        }

        val ownership = snapshot.dataOwnership
        if (ownership.state == DataOwnershipState.UNVERIFIED) {
            return SessionStatus.Unauthenticated
        }
        if (ownership.state == DataOwnershipState.OWNED && ownership.ownerUserId != localUser.userId) {
            return SessionStatus.Unauthenticated
        }

        val now = clock.now()
        return when {
            now.isBefore(expiresAt) -> SessionStatus.Active(localUser)
            now.isBefore(expiresAt.plus(GRACE_PERIOD)) -> SessionStatus.OfflineGracePeriod(localUser)
            else -> SessionStatus.Expired
        }
    }

    companion object {
        private val GRACE_PERIOD = Duration.ofDays(7)
    }
}
