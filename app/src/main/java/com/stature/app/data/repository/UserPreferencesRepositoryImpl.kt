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

    override fun isPrivacyConsentAccepted(): Flow<Boolean> =
        preferencesStorage.isPrivacyConsentAccepted

    override suspend fun getPrivacyConsentAccepted(): Boolean =
        preferencesStorage.getPrivacyConsentAccepted()

    override suspend fun setPrivacyConsentAccepted(accepted: Boolean) =
        preferencesStorage.setPrivacyConsentAccepted(accepted)
}
