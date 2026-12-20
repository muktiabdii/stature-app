package com.stature.app.domain.usecase

import com.stature.app.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Menyimpan status persetujuan privasi pengguna (MOB-12).
 */
class SavePrivacyConsentUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    suspend operator fun invoke(accepted: Boolean = true) {
        userPreferencesRepository.setPrivacyConsentAccepted(accepted)
    }
}
