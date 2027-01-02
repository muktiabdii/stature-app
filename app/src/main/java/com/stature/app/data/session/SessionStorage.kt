package com.stature.app.data.session

import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.SessionSnapshot
import com.stature.app.domain.model.TransitionPhase

/**
 * Status transisi sesi yang disimpan secara persisten agar tahan terhadap
 * exception, cancellation, maupun penghentian proses aplikasi.
 */
enum class SessionTransitionState {
    IDLE,
    LOGIN_IN_PROGRESS,
    LOGOUT_IN_PROGRESS,
    ACCOUNT_SWITCH_IN_PROGRESS,
    REGION_CHANGE_IN_PROGRESS,
}

/**
 * Kontrak penyimpanan kredensial, metadata siklus hidup sesi, durable data ownership,
 * fase transisi persisten, serta metadata wilayah kerja.
 */
interface SessionStorage {

    fun readSessionSnapshot(): SessionSnapshot
    fun readToken(): String?
    fun readExpiresAt(): String?
    fun readSessionUserId(): String?
    fun readSessionGeneration(): Long
    fun readTransitionState(): SessionTransitionState
    fun readDataOwnership(): DataOwnership

    fun persistDataOwnership(ownership: DataOwnership): Boolean
    fun persistWorkRegionMetadata(lastWorkRegionCode: String?, hasMismatch: Boolean): Boolean
    fun persistTransitionPhase(phase: TransitionPhase): Boolean

    fun beginLoginTransition(
        expectedGeneration: Long,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long?

    fun completeLoginTransition(
        expectedGeneration: Long,
        userId: String,
    ): Boolean

    fun beginAccountSwitchTransition(expectedGeneration: Long): Long?
    fun stageAccountSwitchCredentials(
        expectedGeneration: Long,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long?

    fun completeAccountSwitchTransition(
        expectedGeneration: Long,
        userId: String,
        newWorkRegionCode: String,
    ): Boolean

    fun beginRegionChangeTransition(expectedGeneration: Long): Long?
    fun stageRegionChangeCredentials(
        expectedGeneration: Long,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long?

    fun completeRegionChangeTransition(
        expectedGeneration: Long,
        userId: String,
        newWorkRegionCode: String,
    ): Boolean

    fun beginLogoutTransition(): Long
    fun clearCredentials(): Boolean
    fun clearCredentialsIfGeneration(expectedGeneration: Long): Boolean
    fun invalidateCorruptedSession(): Boolean
    fun completeLogoutTransition(): Boolean
    fun resetCleanAccountSwitchRecovery(): Boolean
    fun resetCleanRegionChangeRecovery(ownerUserId: String): Boolean
}
