package com.stature.app.domain.usecase

import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.ResolveConflictResult
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.session.SessionCommitGate
import javax.inject.Inject

/**
 * Use case untuk menyelesaikan konflik OCC pada profil anak (Tahap 5.6 & Checkpoint 7.2C.1).
 *
 * Resolusi konflik lokal hanya diizinkan pada [SessionStatus.Active] atau
 * [SessionStatus.OfflineGracePeriod] tanpa `work_region_mismatch` maupun transisi sesi.
 * Validasi ulang dan mutasi Room dijalankan atomik di dalam [SessionCommitGate]
 * terikat pada `sessionGeneration` awal (OF-21).
 */
class ResolveChildConflictUseCase @Inject constructor(
    private val childRepository: ChildRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val sessionRepository: SessionRepository,
    private val commitGate: SessionCommitGate,
) {
    /**
     * Opsi A: Terima dan gunakan data dari server.
     */
    suspend fun resolveUseServerData(childId: String): ResolveConflictResult {
        return executeWithSessionGuard {
            childRepository.resolveConflictUseServerData(childId)
        }
    }

    /**
     * Opsi B: Tinjau, pertahankan, dan kirim ulang perubahan data lokal Nakes.
     */
    suspend fun resolveReapplyLocalData(childId: String): ResolveConflictResult {
        return executeWithSessionGuard {
            childRepository.resolveConflictReapplyLocalData(childId)
        }
    }

    private suspend fun executeWithSessionGuard(
        action: suspend () -> ResolveConflictResult,
    ): ResolveConflictResult {
        val initialSnapshot = sessionRepository.readSessionSnapshot()
        if (initialSnapshot.isTransitionInProgress ||
            initialSnapshot.hasCorruptedCredentials ||
            initialSnapshot.hasWorkRegionMismatch
        ) {
            return ResolveConflictResult.UserNotAuthenticated
        }

        val initialUser = when (val status = checkSessionUseCase()) {
            is SessionStatus.Active -> status.user
            is SessionStatus.OfflineGracePeriod -> status.user
            SessionStatus.Expired, SessionStatus.Unauthenticated -> return ResolveConflictResult.UserNotAuthenticated
        }
        if (initialUser.userId.isBlank() || initialSnapshot.userId != initialUser.userId) {
            return ResolveConflictResult.UserNotAuthenticated
        }

        return commitGate.withLock {
            val currentSnapshot = sessionRepository.readSessionSnapshot()
            if (currentSnapshot.isTransitionInProgress ||
                currentSnapshot.hasCorruptedCredentials ||
                currentSnapshot.hasWorkRegionMismatch ||
                currentSnapshot.generation != initialSnapshot.generation
            ) {
                return@withLock ResolveConflictResult.UserNotAuthenticated
            }

            val currentUser = when (val status = checkSessionUseCase()) {
                is SessionStatus.Active -> status.user
                is SessionStatus.OfflineGracePeriod -> status.user
                SessionStatus.Expired, SessionStatus.Unauthenticated -> {
                    return@withLock ResolveConflictResult.UserNotAuthenticated
                }
            }
            if (currentSnapshot.userId != currentUser.userId || currentUser.userId != initialUser.userId) {
                return@withLock ResolveConflictResult.UserNotAuthenticated
            }

            action()
        }
    }
}
