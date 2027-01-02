package com.stature.app.domain.usecase

import com.stature.app.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Memeriksa apakah persetujuan privasi sudah disetujui oleh akun [userId] (MOB-12 / OF-12).
 */
class GetPrivacyConsentUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    suspend operator fun invoke(userId: String): Boolean {
        if (userId.isBlank()) return false
        return userPreferencesRepository.getPrivacyConsentAccepted(userId)
    }
}
