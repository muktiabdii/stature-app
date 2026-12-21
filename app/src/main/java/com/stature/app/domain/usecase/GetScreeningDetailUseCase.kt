package com.stature.app.domain.usecase

import com.stature.app.domain.model.Screening
import com.stature.app.domain.repository.ScreeningRepository
import javax.inject.Inject

/**
 * Use case untuk mengambil detail catatan skrining berdasarkan ID.
 *
 * Mengembalikan [Screening] atau null jika tidak ditemukan.
 */
class GetScreeningDetailUseCase @Inject constructor(
    private val screeningRepository: ScreeningRepository,
) {
    suspend operator fun invoke(screeningId: String): Screening? {
        return screeningRepository.getScreeningById(screeningId)
    }
}
