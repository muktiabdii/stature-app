package com.stature.app.domain.usecase

import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.sync.SyncTrigger
import javax.inject.Inject

/**
 * Use case untuk membuat profil anak baru dengan status PENDING dan change_id baru.
 *
 * Hanya mengizinkan operasi ketika sesi berstatus [SessionStatus.Active] atau
 * [SessionStatus.OfflineGracePeriod], serta memastikan `createdByUserId` dan
 * `assignedRegionCode` berasal dari sesi yang tervalidasi.
 */
class CreateChildUseCase @Inject constructor(
    private val childRepository: ChildRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val syncTrigger: SyncTrigger,
) {
    suspend operator fun invoke(
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        createdByUserId: String,
        assignedRegionCode: String,
    ): AppResult<Unit, SaveChildError> {
        val sessionUser = when (val sessionStatus = checkSessionUseCase()) {
            is SessionStatus.Active -> sessionStatus.user
            is SessionStatus.OfflineGracePeriod -> sessionStatus.user
            is SessionStatus.Expired,
            is SessionStatus.Unauthenticated,
            -> return AppResult.Failure(SaveChildError.UserNotAuthenticated)
        }

        if (createdByUserId.isNotBlank() && createdByUserId != sessionUser.userId) {
            return AppResult.Failure(SaveChildError.UserNotAuthenticated)
        }

        childRepository.createChild(
            name = name,
            dateOfBirth = dateOfBirth,
            gender = gender,
            address = address,
            createdByUserId = sessionUser.userId,
            assignedRegionCode = sessionUser.workRegionCode,
        )
        syncTrigger.triggerOneTimeSync()
        return AppResult.Success(Unit)
    }
}
