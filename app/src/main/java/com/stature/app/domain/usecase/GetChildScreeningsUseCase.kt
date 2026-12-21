package com.stature.app.domain.usecase

import com.stature.app.domain.model.Screening
import com.stature.app.domain.repository.ScreeningRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Use case untuk mengobservasi riwayat skrining dari satu profil anak.
 *
 * Mengembalikan [Flow] yang memancarkan daftar [Screening] terurut dari yang terbaru.
 */
class GetChildScreeningsUseCase @Inject constructor(
    private val screeningRepository: ScreeningRepository,
) {
    operator fun invoke(childId: String): Flow<List<Screening>> {
        return screeningRepository.observeScreeningsByChildId(childId)
    }
}
