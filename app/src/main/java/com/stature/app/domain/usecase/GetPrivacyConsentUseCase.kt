package com.stature.app.domain.usecase

import com.stature.app.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Memeriksa apakah persetujuan privasi sudah disetujui oleh pengguna (MOB-12).
 */
class GetPrivacyConsentUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    suspend operator fun invoke(): Boolean {
        return userPreferencesRepository.getPrivacyConsentAccepted()
    }
}
