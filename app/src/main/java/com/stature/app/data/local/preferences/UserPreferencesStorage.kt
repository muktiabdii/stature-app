package com.stature.app.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

/**
 * Penyimpanan preferensi pengguna berbasis DataStore Preferences.
 */
@Singleton
class UserPreferencesStorage @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val privacyConsentKey = booleanPreferencesKey("privacy_consent_accepted")

    val isPrivacyConsentAccepted: Flow<Boolean> = context.userPreferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[privacyConsentKey] ?: false
        }

    suspend fun getPrivacyConsentAccepted(): Boolean {
        return isPrivacyConsentAccepted.first()
    }

    suspend fun setPrivacyConsentAccepted(accepted: Boolean) {
        context.userPreferencesDataStore.edit { preferences ->
            preferences[privacyConsentKey] = accepted
        }
    }
}
