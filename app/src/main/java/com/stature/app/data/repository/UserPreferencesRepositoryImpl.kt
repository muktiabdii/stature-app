package com.stature.app.data.repository

import com.stature.app.data.local.preferences.UserPreferencesStorage
import com.stature.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow

/**
 * Implementasi [UserPreferencesRepository] yang mendelegasikan ke [UserPreferencesStorage].
 */
internal class UserPreferencesRepositoryImpl(
    private val preferencesStorage: UserPreferencesStorage,
) : UserPreferencesRepository {

    override fun isPrivacyConsentAccepted(userId: String): Flow<Boolean> =
        preferencesStorage.isPrivacyConsentAccepted(userId)

    override suspend fun getPrivacyConsentAccepted(userId: String): Boolean =
        preferencesStorage.getPrivacyConsentAccepted(userId)

    override suspend fun setPrivacyConsentAccepted(userId: String, accepted: Boolean) =
        preferencesStorage.setPrivacyConsentAccepted(userId, accepted)
}
