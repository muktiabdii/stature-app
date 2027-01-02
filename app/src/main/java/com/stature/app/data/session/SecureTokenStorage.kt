package com.stature.app.data.session

import android.content.Context
import android.util.Base64
import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.SessionSnapshot
import com.stature.app.domain.model.TransitionPhase
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Menyimpan dan membaca access token, metadata siklus hidup sesi, fase transisi,
 * durable data ownership, serta metadata wilayah kerja menggunakan Android Keystore
 * dan SharedPreferences dengan synchronous `commit()`.
 */
@Singleton
class SecureTokenStorage @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : SessionStorage {

    private val lock = Any()

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun readSessionSnapshot(): SessionSnapshot = synchronized(lock) {
        val tokenResult = readEncryptedLocked(KEY_IV, KEY_CIPHERTEXT)
        val expiresResult = readEncryptedLocked(KEY_EXPIRES_AT_IV, KEY_EXPIRES_AT_CT)
        val transitionState = readTransitionStateLocked()

        SessionSnapshot(
            generation = prefs.getLong(KEY_SESSION_GENERATION, 0L),
            token = tokenResult.value,
            expiresAt = expiresResult.value,
            userId = prefs.getString(KEY_SESSION_USER_ID, null),
            isLogoutInProgress = transitionState == SessionTransitionState.LOGOUT_IN_PROGRESS,
            isLoginInProgress = transitionState == SessionTransitionState.LOGIN_IN_PROGRESS,
            isAccountSwitchInProgress = transitionState == SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS,
            isRegionChangeInProgress = transitionState == SessionTransitionState.REGION_CHANGE_IN_PROGRESS,
            transitionPhase = readTransitionPhaseLocked(),
            hasCorruptedCredentials = tokenResult.corrupted || expiresResult.corrupted,
            dataOwnership = readDataOwnershipLocked(),
            lastWorkRegionCode = prefs.getString(KEY_LAST_WORK_REGION_CODE, null),
            hasWorkRegionMismatch = prefs.getBoolean(KEY_WORK_REGION_MISMATCH, false),
        )
    }

    override fun readToken(): String? = synchronized(lock) {
        readEncryptedLocked(KEY_IV, KEY_CIPHERTEXT).value
    }

    override fun readExpiresAt(): String? = synchronized(lock) {
        readEncryptedLocked(KEY_EXPIRES_AT_IV, KEY_EXPIRES_AT_CT).value
    }

    override fun readSessionUserId(): String? = synchronized(lock) {
        prefs.getString(KEY_SESSION_USER_ID, null)
    }

    override fun readSessionGeneration(): Long = synchronized(lock) {
        prefs.getLong(KEY_SESSION_GENERATION, 0L)
    }

    override fun readTransitionState(): SessionTransitionState = synchronized(lock) {
        readTransitionStateLocked()
    }

    override fun readDataOwnership(): DataOwnership = synchronized(lock) {
        readDataOwnershipLocked()
    }

    override fun persistDataOwnership(ownership: DataOwnership): Boolean = synchronized(lock) {
        val editor = prefs.edit().putString(KEY_DATA_OWNER_STATE, ownership.state.name)
        when (ownership.state) {
            DataOwnershipState.OWNED -> {
                val ownerId = ownership.ownerUserId
                if (ownerId.isNullOrBlank()) return false
                editor.putString(KEY_DATA_OWNER_USER_ID, ownerId)
            }
            DataOwnershipState.NONE,
            DataOwnershipState.UNVERIFIED,
            -> editor.remove(KEY_DATA_OWNER_USER_ID)
        }
        editor.commit()
    }

    override fun persistWorkRegionMetadata(
        lastWorkRegionCode: String?,
        hasMismatch: Boolean,
    ): Boolean = synchronized(lock) {
        val editor = prefs.edit().putBoolean(KEY_WORK_REGION_MISMATCH, hasMismatch)
        if (lastWorkRegionCode.isNullOrBlank()) {
            editor.remove(KEY_LAST_WORK_REGION_CODE)
        } else {
            editor.putString(KEY_LAST_WORK_REGION_CODE, lastWorkRegionCode)
        }
        editor.commit()
    }

    override fun persistTransitionPhase(phase: TransitionPhase): Boolean = synchronized(lock) {
        prefs.edit().putString(KEY_TRANSITION_PHASE, phase.name).commit()
    }

    override fun beginLoginTransition(
        expectedGeneration: Long,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long? = synchronized(lock) {
        val currentGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L)
        val currentTransition = readTransitionStateLocked()
        if (currentGeneration != expectedGeneration || currentTransition != SessionTransitionState.IDLE) {
            return null
        }

        val (tokenIv, tokenCt) = KeystoreTokenEncryption.encrypt(token.toByteArray(Charsets.UTF_8))
        val (expiresIv, expiresCt) = KeystoreTokenEncryption.encrypt(expiresAt.toByteArray(Charsets.UTF_8))
        val nextGeneration = currentGeneration + 1L

        val committed = prefs.edit()
            .putString(KEY_IV, Base64.encodeToString(tokenIv, Base64.NO_WRAP))
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(tokenCt, Base64.NO_WRAP))
            .putString(KEY_EXPIRES_AT_IV, Base64.encodeToString(expiresIv, Base64.NO_WRAP))
            .putString(KEY_EXPIRES_AT_CT, Base64.encodeToString(expiresCt, Base64.NO_WRAP))
            .putString(KEY_SESSION_USER_ID, userId)
            .putLong(KEY_SESSION_GENERATION, nextGeneration)
            .putString(KEY_TRANSITION_STATE, SessionTransitionState.LOGIN_IN_PROGRESS.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.NONE.name)
            .commit()

        if (!committed) {
            prefs.edit()
                .putLong(KEY_SESSION_GENERATION, nextGeneration + 1L)
                .putString(KEY_TRANSITION_STATE, SessionTransitionState.LOGOUT_IN_PROGRESS.name)
                .putString(KEY_TRANSITION_PHASE, TransitionPhase.NONE.name)
                .commit()
            return null
        }
        nextGeneration
    }

    override fun completeLoginTransition(
        expectedGeneration: Long,
        userId: String,
    ): Boolean = synchronized(lock) {
        val currentGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L)
        val currentTransition = readTransitionStateLocked()
        val currentUserId = prefs.getString(KEY_SESSION_USER_ID, null)
        if (currentGeneration != expectedGeneration ||
            currentTransition != SessionTransitionState.LOGIN_IN_PROGRESS ||
            currentUserId != userId
        ) {
            return false
        }

        prefs.edit()
            .putString(KEY_DATA_OWNER_STATE, DataOwnershipState.OWNED.name)
            .putString(KEY_DATA_OWNER_USER_ID, userId)
            .putString(KEY_TRANSITION_STATE, SessionTransitionState.IDLE.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.NONE.name)
            .commit()
    }

    override fun beginAccountSwitchTransition(expectedGeneration: Long): Long? =
        beginDestructiveTransitionLocked(expectedGeneration, SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS)

    override fun stageAccountSwitchCredentials(
        expectedGeneration: Long,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long? = stageCredentialsForTransitionLocked(
        expectedGeneration = expectedGeneration,
        expectedState = SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS,
        token = token,
        expiresAt = expiresAt,
        userId = userId,
    )

    override fun completeAccountSwitchTransition(
        expectedGeneration: Long,
        userId: String,
        newWorkRegionCode: String,
    ): Boolean = completeDestructiveTransitionLocked(
        expectedGeneration = expectedGeneration,
        expectedState = SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS,
        userId = userId,
        newWorkRegionCode = newWorkRegionCode,
    )

    override fun beginRegionChangeTransition(expectedGeneration: Long): Long? =
        beginDestructiveTransitionLocked(expectedGeneration, SessionTransitionState.REGION_CHANGE_IN_PROGRESS)

    override fun stageRegionChangeCredentials(
        expectedGeneration: Long,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long? = stageCredentialsForTransitionLocked(
        expectedGeneration = expectedGeneration,
        expectedState = SessionTransitionState.REGION_CHANGE_IN_PROGRESS,
        token = token,
        expiresAt = expiresAt,
        userId = userId,
    )

    override fun completeRegionChangeTransition(
        expectedGeneration: Long,
        userId: String,
        newWorkRegionCode: String,
    ): Boolean = completeDestructiveTransitionLocked(
        expectedGeneration = expectedGeneration,
        expectedState = SessionTransitionState.REGION_CHANGE_IN_PROGRESS,
        userId = userId,
        newWorkRegionCode = newWorkRegionCode,
    )

    override fun beginLogoutTransition(): Long = synchronized(lock) {
        val nextGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L) + 1L
        val committed = prefs.edit()
            .putLong(KEY_SESSION_GENERATION, nextGeneration)
            .putString(KEY_TRANSITION_STATE, SessionTransitionState.LOGOUT_IN_PROGRESS.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.NONE.name)
            .commit()
        if (!committed) {
            throw IllegalStateException("Failed to persist logout transition marker")
        }
        nextGeneration
    }

    override fun clearCredentials(): Boolean = synchronized(lock) { clearCredentialsLocked() }

    override fun clearCredentialsIfGeneration(expectedGeneration: Long): Boolean = synchronized(lock) {
        val currentGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L)
        if (currentGeneration != expectedGeneration) return false
        clearCredentialsLocked()
    }

    override fun invalidateCorruptedSession(): Boolean = synchronized(lock) {
        val nextGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L) + 1L
        val cleared = prefs.edit()
            .remove(KEY_IV)
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_EXPIRES_AT_IV)
            .remove(KEY_EXPIRES_AT_CT)
            .remove(KEY_SESSION_USER_ID)
            .putLong(KEY_SESSION_GENERATION, nextGeneration)
            .putString(KEY_TRANSITION_STATE, SessionTransitionState.IDLE.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.NONE.name)
            .commit()
        if (!cleared) {
            prefs.edit()
                .putLong(KEY_SESSION_GENERATION, nextGeneration + 1L)
                .putString(KEY_TRANSITION_STATE, SessionTransitionState.LOGOUT_IN_PROGRESS.name)
                .commit()
            return false
        }
        true
    }

    override fun completeLogoutTransition(): Boolean = synchronized(lock) {
        prefs.edit()
            .putString(KEY_TRANSITION_STATE, SessionTransitionState.IDLE.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.NONE.name)
            .commit()
    }

    override fun resetCleanAccountSwitchRecovery(): Boolean = synchronized(lock) {
        val nextGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L) + 1L
        prefs.edit()
            .remove(KEY_IV)
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_EXPIRES_AT_IV)
            .remove(KEY_EXPIRES_AT_CT)
            .remove(KEY_SESSION_USER_ID)
            .remove(KEY_DATA_OWNER_USER_ID)
            .remove(KEY_LAST_WORK_REGION_CODE)
            .putBoolean(KEY_WORK_REGION_MISMATCH, false)
            .putString(KEY_DATA_OWNER_STATE, DataOwnershipState.NONE.name)
            .putLong(KEY_SESSION_GENERATION, nextGeneration)
            .putString(KEY_TRANSITION_STATE, SessionTransitionState.IDLE.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.NONE.name)
            .commit()
    }

    override fun resetCleanRegionChangeRecovery(ownerUserId: String): Boolean = synchronized(lock) {
        val nextGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L) + 1L
        prefs.edit()
            .remove(KEY_IV)
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_EXPIRES_AT_IV)
            .remove(KEY_EXPIRES_AT_CT)
            .remove(KEY_SESSION_USER_ID)
            .remove(KEY_LAST_WORK_REGION_CODE)
            .putBoolean(KEY_WORK_REGION_MISMATCH, false)
            .putString(KEY_DATA_OWNER_STATE, DataOwnershipState.OWNED.name)
            .putString(KEY_DATA_OWNER_USER_ID, ownerUserId)
            .putLong(KEY_SESSION_GENERATION, nextGeneration)
            .putString(KEY_TRANSITION_STATE, SessionTransitionState.IDLE.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.NONE.name)
            .commit()
    }

    private fun beginDestructiveTransitionLocked(
        expectedGeneration: Long,
        targetState: SessionTransitionState,
    ): Long? = synchronized(lock) {
        val currentGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L)
        val currentTransition = readTransitionStateLocked()
        if (currentGeneration != expectedGeneration || currentTransition != SessionTransitionState.IDLE) {
            return null
        }
        val nextGeneration = currentGeneration + 1L
        val committed = prefs.edit()
            .putLong(KEY_SESSION_GENERATION, nextGeneration)
            .putString(KEY_TRANSITION_STATE, targetState.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.CLEANUP_PENDING.name)
            .commit()
        if (!committed) {
            prefs.edit()
                .putLong(KEY_SESSION_GENERATION, nextGeneration + 1L)
                .putString(KEY_TRANSITION_STATE, targetState.name)
                .putString(KEY_TRANSITION_PHASE, TransitionPhase.CLEANUP_PENDING.name)
                .commit()
            return null
        }
        nextGeneration
    }

    private fun stageCredentialsForTransitionLocked(
        expectedGeneration: Long,
        expectedState: SessionTransitionState,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long? = synchronized(lock) {
        val currentGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L)
        val currentTransition = readTransitionStateLocked()
        if (currentGeneration != expectedGeneration || currentTransition != expectedState) {
            return null
        }
        val (tokenIv, tokenCt) = KeystoreTokenEncryption.encrypt(token.toByteArray(Charsets.UTF_8))
        val (expiresIv, expiresCt) = KeystoreTokenEncryption.encrypt(expiresAt.toByteArray(Charsets.UTF_8))
        val nextGeneration = currentGeneration + 1L

        val committed = prefs.edit()
            .putString(KEY_IV, Base64.encodeToString(tokenIv, Base64.NO_WRAP))
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(tokenCt, Base64.NO_WRAP))
            .putString(KEY_EXPIRES_AT_IV, Base64.encodeToString(expiresIv, Base64.NO_WRAP))
            .putString(KEY_EXPIRES_AT_CT, Base64.encodeToString(expiresCt, Base64.NO_WRAP))
            .putString(KEY_SESSION_USER_ID, userId)
            .putLong(KEY_SESSION_GENERATION, nextGeneration)
            .putString(KEY_TRANSITION_STATE, expectedState.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.CREDENTIALS_STAGED.name)
            .commit()
        if (!committed) return null
        nextGeneration
    }

    private fun completeDestructiveTransitionLocked(
        expectedGeneration: Long,
        expectedState: SessionTransitionState,
        userId: String,
        newWorkRegionCode: String,
    ): Boolean = synchronized(lock) {
        val currentGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L)
        val currentTransition = readTransitionStateLocked()
        val currentUserId = prefs.getString(KEY_SESSION_USER_ID, null)
        if (currentGeneration != expectedGeneration ||
            currentTransition != expectedState ||
            currentUserId != userId
        ) {
            return false
        }

        prefs.edit()
            .putString(KEY_DATA_OWNER_STATE, DataOwnershipState.OWNED.name)
            .putString(KEY_DATA_OWNER_USER_ID, userId)
            .putString(KEY_LAST_WORK_REGION_CODE, newWorkRegionCode)
            .putBoolean(KEY_WORK_REGION_MISMATCH, false)
            .putString(KEY_TRANSITION_STATE, SessionTransitionState.IDLE.name)
            .putString(KEY_TRANSITION_PHASE, TransitionPhase.NONE.name)
            .commit()
    }

    private fun clearCredentialsLocked(): Boolean {
        val nextGeneration = prefs.getLong(KEY_SESSION_GENERATION, 0L) + 1L
        return prefs.edit()
            .remove(KEY_IV)
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_EXPIRES_AT_IV)
            .remove(KEY_EXPIRES_AT_CT)
            .remove(KEY_SESSION_USER_ID)
            .putLong(KEY_SESSION_GENERATION, nextGeneration)
            .commit()
    }

    private fun readTransitionStateLocked(): SessionTransitionState {
        val raw = prefs.getString(KEY_TRANSITION_STATE, null) ?: return SessionTransitionState.IDLE
        return when (raw) {
            SessionTransitionState.LOGIN_IN_PROGRESS.name -> SessionTransitionState.LOGIN_IN_PROGRESS
            SessionTransitionState.LOGOUT_IN_PROGRESS.name -> SessionTransitionState.LOGOUT_IN_PROGRESS
            SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS.name -> SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS
            SessionTransitionState.REGION_CHANGE_IN_PROGRESS.name -> SessionTransitionState.REGION_CHANGE_IN_PROGRESS
            SessionTransitionState.IDLE.name -> SessionTransitionState.IDLE
            else -> SessionTransitionState.LOGOUT_IN_PROGRESS
        }
    }

    private fun readTransitionPhaseLocked(): TransitionPhase {
        val raw = prefs.getString(KEY_TRANSITION_PHASE, null) ?: return TransitionPhase.NONE
        return when (raw) {
            TransitionPhase.CLEANUP_PENDING.name -> TransitionPhase.CLEANUP_PENDING
            TransitionPhase.CLEANUP_COMMITTED.name -> TransitionPhase.CLEANUP_COMMITTED
            TransitionPhase.CREDENTIALS_STAGED.name -> TransitionPhase.CREDENTIALS_STAGED
            else -> TransitionPhase.NONE
        }
    }

    private fun readDataOwnershipLocked(): DataOwnership {
        val rawState = prefs.getString(KEY_DATA_OWNER_STATE, null) ?: return DataOwnership()
        return when (rawState) {
            DataOwnershipState.NONE.name -> DataOwnership(DataOwnershipState.NONE, null)
            DataOwnershipState.UNVERIFIED.name -> DataOwnership(DataOwnershipState.UNVERIFIED, null)
            DataOwnershipState.OWNED.name -> {
                val ownerId = prefs.getString(KEY_DATA_OWNER_USER_ID, null)
                if (ownerId.isNullOrBlank()) {
                    DataOwnership(DataOwnershipState.UNVERIFIED, null)
                } else {
                    DataOwnership(DataOwnershipState.OWNED, ownerId)
                }
            }
            else -> DataOwnership(DataOwnershipState.UNVERIFIED, null)
        }
    }

    private fun readEncryptedLocked(ivKey: String, ctKey: String): DecryptedValue {
        val ivBase64 = prefs.getString(ivKey, null)
        val ctBase64 = prefs.getString(ctKey, null)
        if (ivBase64 == null && ctBase64 == null) {
            return DecryptedValue(value = null, corrupted = false)
        }
        if (ivBase64 == null || ctBase64 == null) {
            return DecryptedValue(value = null, corrupted = true)
        }
        return try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(ctBase64, Base64.NO_WRAP)
            val plaintext = KeystoreTokenEncryption.decrypt(iv, ciphertext)
                ?: return DecryptedValue(value = null, corrupted = true)
            DecryptedValue(value = String(plaintext, Charsets.UTF_8), corrupted = false)
        } catch (_: Exception) {
            DecryptedValue(value = null, corrupted = true)
        }
    }

    private data class DecryptedValue(
        val value: String?,
        val corrupted: Boolean,
    )

    companion object {
        private const val PREFS_NAME = "stature_secure_token"
        private const val KEY_IV = "token_iv"
        private const val KEY_CIPHERTEXT = "token_ct"
        private const val KEY_EXPIRES_AT_IV = "expires_at_iv"
        private const val KEY_EXPIRES_AT_CT = "expires_at_ct"
        private const val KEY_SESSION_USER_ID = "session_user_id"
        private const val KEY_SESSION_GENERATION = "session_generation"
        private const val KEY_TRANSITION_STATE = "session_transition_state"
        private const val KEY_TRANSITION_PHASE = "session_transition_phase"
        private const val KEY_DATA_OWNER_STATE = "data_owner_state"
        private const val KEY_DATA_OWNER_USER_ID = "last_data_owner_user_id"
        private const val KEY_LAST_WORK_REGION_CODE = "last_work_region_code"
        private const val KEY_WORK_REGION_MISMATCH = "work_region_mismatch"
    }
}
