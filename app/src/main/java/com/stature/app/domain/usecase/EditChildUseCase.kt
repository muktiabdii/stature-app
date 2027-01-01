package com.stature.app.domain.usecase

import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.sync.SyncTrigger
import javax.inject.Inject

/**
 * Use case untuk mengedit profil anak yang memperbarui data, set status PENDING, dan membuat change_id baru.
 *
 * Hanya mengizinkan operasi ketika sesi berstatus [SessionStatus.Active] atau
 * [SessionStatus.OfflineGracePeriod], serta memastikan `updatedByUserId`
 * konsisten dengan identitas pengguna dari sesi yang tervalidasi.
 */
class EditChildUseCase @Inject constructor(
    private val childRepository: ChildRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val syncTrigger: SyncTrigger,
) {
    suspend operator fun invoke(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        updatedByUserId: String,
    ): AppResult<Unit, SaveChildError> {
        val sessionUser = when (val sessionStatus = checkSessionUseCase()) {
            is SessionStatus.Active -> sessionStatus.user
            is SessionStatus.OfflineGracePeriod -> sessionStatus.user
            is SessionStatus.Expired,
            is SessionStatus.Unauthenticated,
            -> return AppResult.Failure(SaveChildError.UserNotAuthenticated)
        }

        if (updatedByUserId.isNotBlank() && updatedByUserId != sessionUser.userId) {
            return AppResult.Failure(SaveChildError.UserNotAuthenticated)
        }

        childRepository.editChild(
            childId = childId,
            name = name,
            dateOfBirth = dateOfBirth,
            gender = gender,
            address = address,
            updatedByUserId = sessionUser.userId,
        )
        syncTrigger.triggerOneTimeSync()
        return AppResult.Success(Unit)
    }
}
