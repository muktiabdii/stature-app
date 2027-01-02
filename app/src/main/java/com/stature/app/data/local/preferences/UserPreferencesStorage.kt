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
 *
 * **OF-12 (Checkpoint 7.2C):**
 * Privacy consent disimpan **per akun** (`privacy_consent_accepted_user_<userId>`).
 * Key boolean global lama (`privacy_consent_accepted`) TIDAK diwariskan kepada
 * akun manapun tanpa persetujuan eksplisit per akun.
 */
@Singleton
class UserPreferencesStorage @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private fun consentKeyForUser(userId: String): Preferences.Key<Boolean> =
        booleanPreferencesKey("privacy_consent_accepted_user_${userId.trim()}")

    fun isPrivacyConsentAccepted(userId: String): Flow<Boolean> {
        val normalizedId = userId.trim()
        if (normalizedId.isEmpty()) {
            return kotlinx.coroutines.flow.flowOf(false)
        }
        val key = consentKeyForUser(normalizedId)
        return context.userPreferencesDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { preferences ->
                preferences[key] ?: false
            }
    }

    suspend fun getPrivacyConsentAccepted(userId: String): Boolean {
        return isPrivacyConsentAccepted(userId).first()
    }

    suspend fun setPrivacyConsentAccepted(userId: String, accepted: Boolean) {
        val normalizedId = userId.trim()
        require(normalizedId.isNotEmpty()) { "userId must not be blank when persisting privacy consent" }
        val key = consentKeyForUser(normalizedId)
        context.userPreferencesDataStore.edit { preferences ->
            preferences[key] = accepted
        }
    }
}
