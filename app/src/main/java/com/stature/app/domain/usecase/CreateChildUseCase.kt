package com.stature.app.domain.usecase

import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.sync.SyncTrigger
import javax.inject.Inject

/**
 * Use case untuk membuat profil anak baru dengan status PENDING dan change_id baru.
 */
class CreateChildUseCase @Inject constructor(
    private val childRepository: ChildRepository,
    private val syncTrigger: SyncTrigger,
) {
    suspend operator fun invoke(
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        createdByUserId: String,
        assignedRegionCode: String,
    ) {
        childRepository.createChild(
            name = name,
            dateOfBirth = dateOfBirth,
            gender = gender,
            address = address,
            createdByUserId = createdByUserId,
            assignedRegionCode = assignedRegionCode,
        )
        syncTrigger.triggerOneTimeSync()
    }
}
