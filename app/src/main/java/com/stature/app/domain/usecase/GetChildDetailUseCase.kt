package com.stature.app.domain.usecase

import com.stature.app.domain.model.Child
import com.stature.app.domain.repository.ChildRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Use case untuk mengambil detail profil anak secara reaktif berdasarkan child_id.
 */
class GetChildDetailUseCase @Inject constructor(
    private val childRepository: ChildRepository,
) {
    operator fun invoke(childId: String): Flow<Child?> {
        return childRepository.observeChildById(childId)
    }
}
