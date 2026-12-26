package com.stature.app.domain.usecase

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
 */
class ResolveChildConflictUseCase @Inject constructor(
    private val childRepository: ChildRepository,
) {
    /**
     * Opsi A: Terima dan gunakan data dari server.
     */
    suspend fun resolveUseServerData(childId: String): ResolveConflictResult {
        return childRepository.resolveConflictUseServerData(childId)
    }

    /**
     * Opsi B: Tinjau, pertahankan, dan kirim ulang perubahan data lokal Nakes.
     */
    suspend fun resolveReapplyLocalData(childId: String): ResolveConflictResult {
        return childRepository.resolveConflictReapplyLocalData(childId)
    }
}
