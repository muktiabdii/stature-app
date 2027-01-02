package com.stature.app.domain.usecase

import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/**
 * Menyimpan status persetujuan privasi untuk akun yang terverifikasi aktif/grace period (MOB-12 / OF-12).
 */
class SavePrivacyConsentUseCase @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
) {
    suspend operator fun invoke(accepted: Boolean = true): Boolean {
        val verifiedUserId = when (val status = checkSessionUseCase()) {
            is SessionStatus.Active -> status.user.userId
            is SessionStatus.OfflineGracePeriod -> status.user.userId
            is SessionStatus.Expired,
            is SessionStatus.Unauthenticated,
            -> return false
        }
        userPreferencesRepository.setPrivacyConsentAccepted(verifiedUserId, accepted)
        return true
    }
}
