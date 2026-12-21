package com.stature.app.domain.usecase

import com.stature.app.domain.repository.ChildRepository
import javax.inject.Inject

/**
 * Use case untuk mengedit profil anak yang memperbarui data, set status PENDING, dan membuat change_id baru.
 */
class EditChildUseCase @Inject constructor(
    private val childRepository: ChildRepository,
) {
    suspend operator fun invoke(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        updatedByUserId: String,
    ) {
        childRepository.editChild(
            childId = childId,
            name = name,
            dateOfBirth = dateOfBirth,
            gender = gender,
            address = address,
            updatedByUserId = updatedByUserId,
        )
    }
}
