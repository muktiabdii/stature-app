package com.stature.app.domain.usecase

import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.session.SessionCommitGate
import com.stature.app.domain.sync.SyncTrigger
import javax.inject.Inject

/**
 * Use case untuk mengedit profil anak yang memperbarui data, set status PENDING, dan membuat change_id baru.
 *
 * Hanya mengizinkan operasi ketika sesi berstatus [SessionStatus.Active] atau
 * [SessionStatus.OfflineGracePeriod] tanpa `work_region_mismatch` maupun transisi sesi.
 * Validasi ulang akhir dan penulisan Room dijalankan di dalam [SessionCommitGate]
 * terikat pada `sessionGeneration` awal (Checkpoint 7.2C.1 / OF-21).
 */
class EditChildUseCase @Inject constructor(
    private val childRepository: ChildRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val sessionRepository: SessionRepository,
    private val syncTrigger: SyncTrigger,
    private val commitGate: SessionCommitGate,
) {
    suspend operator fun invoke(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        updatedByUserId: String,
    ): AppResult<Unit, SaveChildError> {
        val initialSnapshot = sessionRepository.readSessionSnapshot()
        if (initialSnapshot.isTransitionInProgress ||
            initialSnapshot.hasCorruptedCredentials ||
            initialSnapshot.hasWorkRegionMismatch
        ) {
            return AppResult.Failure(SaveChildError.UserNotAuthenticated)
        }

        val initialSession = checkSessionUseCase()
        val initialUser = when (initialSession) {
            is SessionStatus.Active -> initialSession.user
            is SessionStatus.OfflineGracePeriod -> initialSession.user
            is SessionStatus.Expired,
            is SessionStatus.Unauthenticated,
            -> return AppResult.Failure(SaveChildError.UserNotAuthenticated)
        }

        if (initialSnapshot.userId != initialUser.userId ||
            (updatedByUserId.isNotBlank() && updatedByUserId != initialUser.userId)
        ) {
            return AppResult.Failure(SaveChildError.UserNotAuthenticated)
        }

        val committedSession = commitGate.withLock {
            val currentSnapshot = sessionRepository.readSessionSnapshot()
            if (currentSnapshot.isTransitionInProgress ||
                currentSnapshot.hasCorruptedCredentials ||
                currentSnapshot.hasWorkRegionMismatch ||
                currentSnapshot.generation != initialSnapshot.generation
            ) {
                return@withLock null
            }

            val currentSession = checkSessionUseCase()
            val currentUser = when (currentSession) {
                is SessionStatus.Active -> currentSession.user
                is SessionStatus.OfflineGracePeriod -> currentSession.user
                is SessionStatus.Expired,
                is SessionStatus.Unauthenticated,
                -> return@withLock null
            }
            if (currentSnapshot.userId != currentUser.userId || currentUser.userId != initialUser.userId) {
                return@withLock null
            }

            childRepository.editChild(
                childId = childId,
                name = name,
                dateOfBirth = dateOfBirth,
                gender = gender,
                address = address,
                updatedByUserId = currentUser.userId,
            )
            currentSession
        } ?: return AppResult.Failure(SaveChildError.UserNotAuthenticated)

        val postSnapshot = sessionRepository.readSessionSnapshot()
        if (committedSession is SessionStatus.Active &&
            !postSnapshot.isTransitionInProgress &&
            !postSnapshot.hasWorkRegionMismatch &&
            postSnapshot.generation == initialSnapshot.generation
        ) {
            syncTrigger.triggerOneTimeSync()
        }
        return AppResult.Success(Unit)
    }
}
