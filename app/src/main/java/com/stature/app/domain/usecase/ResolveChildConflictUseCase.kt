package com.stature.app.domain.usecase

import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.ResolveConflictResult
import javax.inject.Inject

/**
 * Use case untuk menyelesaikan konflik OCC pada profil anak (Tahap 5.6).
 *
 * Menyediakan dua pilihan penyelesaian dari Nakes:
 * 1. [resolveUseServerData]: Menerapkan data snapshot dari server dan mengatur status menjadi SYNCED.
 * 2. [resolveReapplyLocalData]: Mempertahankan data editan lokal Nakes, menggunakan serverVersion snapshot
 *    sebagai base_version baru untuk request push berikutnya, menghasilkan pending_change_id baru, dan mengatur status menjadi PENDING.
 *
 * Resolusi konflik lokal hanya diizinkan pada [SessionStatus.Active] dan [SessionStatus.OfflineGracePeriod]
 * (sesuai kebijakan fungsi lokal penuh saat masa tenggang di domain-rules.md §1).
 * [SessionStatus.Expired] dan [SessionStatus.Unauthenticated] ditolak sebelum mutasi lokal.
 */
class ResolveChildConflictUseCase @Inject constructor(
    private val childRepository: ChildRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
) {
    /**
     * Opsi A: Terima dan gunakan data dari server.
     */
    suspend fun resolveUseServerData(childId: String): ResolveConflictResult {
        if (!hasValidLocalSession()) {
            return ResolveConflictResult.UserNotAuthenticated
        }
        return childRepository.resolveConflictUseServerData(childId)
    }

    /**
     * Opsi B: Tinjau, pertahankan, dan kirim ulang perubahan data lokal Nakes.
     */
    suspend fun resolveReapplyLocalData(childId: String): ResolveConflictResult {
        if (!hasValidLocalSession()) {
            return ResolveConflictResult.UserNotAuthenticated
        }
        return childRepository.resolveConflictReapplyLocalData(childId)
    }

    private suspend fun hasValidLocalSession(): Boolean {
        val sessionUser = when (val status = checkSessionUseCase()) {
            is SessionStatus.Active -> status.user
            is SessionStatus.OfflineGracePeriod -> status.user
            SessionStatus.Expired, SessionStatus.Unauthenticated -> return false
        }
        return sessionUser.userId.isNotBlank()
    }
}
