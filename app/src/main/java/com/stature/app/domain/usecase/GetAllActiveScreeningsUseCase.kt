package com.stature.app.domain.usecase

import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.repository.ScreeningRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Use case untuk mengobservasi seluruh riwayat skrining dari semua anak berstatus ACTIVE.
 *
 * Mengembalikan [Flow] yang memancarkan daftar [ActiveScreeningItem] terurut dari yang terbaru.
 */
class GetAllActiveScreeningsUseCase @Inject constructor(
    private val screeningRepository: ScreeningRepository,
) {
    operator fun invoke(): Flow<List<ActiveScreeningItem>> {
        return screeningRepository.observeAllActiveScreenings()
    }
}
