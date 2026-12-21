package com.stature.app.domain.usecase

import com.stature.app.domain.model.Child
import com.stature.app.domain.repository.ChildRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Use case untuk mengambil profil anak yang berstatus ACTIVE saja, diurutkan berdasarkan nama.
 */
class GetActiveChildrenUseCase @Inject constructor(
    private val childRepository: ChildRepository,
) {
    operator fun invoke(): Flow<List<Child>> {
        return childRepository.observeActiveChildren()
    }
}
