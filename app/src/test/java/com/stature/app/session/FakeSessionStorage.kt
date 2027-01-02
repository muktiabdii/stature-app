package com.stature.app.session

import com.stature.app.data.session.SessionStorage
import com.stature.app.data.session.SessionTransitionState
import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.SessionSnapshot
import com.stature.app.domain.model.TransitionPhase

internal class FakeSessionStorage(
    initialToken: String? = "token-user-1",
    initialExpiresAt: String? = TEST_EXPIRES_AT.toString(),
    initialUserId: String? = TEST_USER_ID,
    initialGeneration: Long = 1L,
    initialTransitionState: SessionTransitionState = SessionTransitionState.IDLE,
    initialTransitionPhase: TransitionPhase = TransitionPhase.NONE,
    initialOwnership: DataOwnership = DataOwnership(),
    initialCorrupted: Boolean = false,
    initialLastWorkRegionCode: String? = null,
    initialWorkRegionMismatch: Boolean = false,
) : SessionStorage {

    var token: String? = initialToken
    var expiresAt: String? = initialExpiresAt
    var userId: String? = initialUserId
    var generation: Long = initialGeneration
    var transitionState: SessionTransitionState = initialTransitionState
    var transitionPhase: TransitionPhase = initialTransitionPhase
    var dataOwnership: DataOwnership = initialOwnership
    var hasCorruptedCredentials: Boolean = initialCorrupted
    var lastWorkRegionCode: String? = initialLastWorkRegionCode
    var hasWorkRegionMismatch: Boolean = initialWorkRegionMismatch

    var failBeginLogout: Boolean = false
    var persistOwnershipCommitResult: Boolean = true
    var persistWorkRegionCommitResult: Boolean = true
    var persistTransitionPhaseCommitResult: Boolean = true
    var beginLoginCommitResult: Boolean = true
    var completeLoginCommitResult: Boolean = true
    var beginAccountSwitchCommitResult: Boolean = true
    var stageAccountSwitchCommitResult: Boolean = true
    var completeAccountSwitchCommitResult: Boolean = true
    var beginRegionChangeCommitResult: Boolean = true
    var stageRegionChangeCommitResult: Boolean = true
    var completeRegionChangeCommitResult: Boolean = true
    var clearCredentialsCommitResult: Boolean = true
    var completeLogoutCommitResult: Boolean = true
    var resetCleanSwitchRecoveryCommitResult: Boolean = true
    var resetCleanRegionRecoveryCommitResult: Boolean = true

    var beginLogoutCallCount: Int = 0
    var clearCredentialsCallCount: Int = 0
    var completeLogoutCallCount: Int = 0
    var invalidateCorruptedCallCount: Int = 0

    override fun readSessionSnapshot(): SessionSnapshot = SessionSnapshot(
        generation = generation,
        token = if (hasCorruptedCredentials) null else token,
        expiresAt = if (hasCorruptedCredentials) null else expiresAt,
        userId = userId,
        isLogoutInProgress = transitionState == SessionTransitionState.LOGOUT_IN_PROGRESS,
        isLoginInProgress = transitionState == SessionTransitionState.LOGIN_IN_PROGRESS,
        isAccountSwitchInProgress = transitionState == SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS,
        isRegionChangeInProgress = transitionState == SessionTransitionState.REGION_CHANGE_IN_PROGRESS,
        transitionPhase = transitionPhase,
        hasCorruptedCredentials = hasCorruptedCredentials,
        dataOwnership = dataOwnership,
        lastWorkRegionCode = lastWorkRegionCode,
        hasWorkRegionMismatch = hasWorkRegionMismatch,
    )

    override fun readToken(): String? = if (hasCorruptedCredentials) null else token
    override fun readExpiresAt(): String? = if (hasCorruptedCredentials) null else expiresAt
    override fun readSessionUserId(): String? = userId
    override fun readSessionGeneration(): Long = generation
    override fun readTransitionState(): SessionTransitionState = transitionState
    override fun readDataOwnership(): DataOwnership = dataOwnership

    override fun persistDataOwnership(ownership: DataOwnership): Boolean {
        if (!persistOwnershipCommitResult) return false
        dataOwnership = ownership
        return true
    }

    override fun persistWorkRegionMetadata(lastWorkRegionCode: String?, hasMismatch: Boolean): Boolean {
        if (!persistWorkRegionCommitResult) return false
        this.lastWorkRegionCode = lastWorkRegionCode?.takeIf { it.isNotBlank() }
        this.hasWorkRegionMismatch = hasMismatch
        return true
    }

    override fun persistTransitionPhase(phase: TransitionPhase): Boolean {
        if (!persistTransitionPhaseCommitResult) return false
        this.transitionPhase = phase
        return true
    }

    override fun beginLoginTransition(
        expectedGeneration: Long,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long? {
        if (generation != expectedGeneration || transitionState != SessionTransitionState.IDLE) {
            return null
        }
        val nextGeneration = generation + 1L
        if (!beginLoginCommitResult) {
            generation = nextGeneration + 1L
            transitionState = SessionTransitionState.LOGOUT_IN_PROGRESS
            transitionPhase = TransitionPhase.NONE
            return null
        }
        this.token = token
        this.expiresAt = expiresAt
        this.userId = userId
        this.hasCorruptedCredentials = false
        this.generation = nextGeneration
        this.transitionState = SessionTransitionState.LOGIN_IN_PROGRESS
        this.transitionPhase = TransitionPhase.NONE
        return nextGeneration
    }

    override fun completeLoginTransition(expectedGeneration: Long, userId: String): Boolean {
        if (generation != expectedGeneration ||
            transitionState != SessionTransitionState.LOGIN_IN_PROGRESS ||
            this.userId != userId
        ) {
            return false
        }
        if (!completeLoginCommitResult) return false
        dataOwnership = DataOwnership(DataOwnershipState.OWNED, userId)
        transitionState = SessionTransitionState.IDLE
        transitionPhase = TransitionPhase.NONE
        return true
    }

    override fun beginAccountSwitchTransition(expectedGeneration: Long): Long? =
        beginDestructive(
            expectedGeneration = expectedGeneration,
            targetState = SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS,
            commitResult = beginAccountSwitchCommitResult,
        )

    override fun stageAccountSwitchCredentials(
        expectedGeneration: Long,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long? = stageCredentials(
        expectedGeneration = expectedGeneration,
        expectedState = SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS,
        token = token,
        expiresAt = expiresAt,
        userId = userId,
        commitResult = stageAccountSwitchCommitResult,
    )

    override fun completeAccountSwitchTransition(
        expectedGeneration: Long,
        userId: String,
        newWorkRegionCode: String,
    ): Boolean = completeDestructive(
        expectedGeneration = expectedGeneration,
        expectedState = SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS,
        userId = userId,
        newWorkRegionCode = newWorkRegionCode,
        commitResult = completeAccountSwitchCommitResult,
    )

    override fun beginRegionChangeTransition(expectedGeneration: Long): Long? =
        beginDestructive(
            expectedGeneration = expectedGeneration,
            targetState = SessionTransitionState.REGION_CHANGE_IN_PROGRESS,
            commitResult = beginRegionChangeCommitResult,
        )

    override fun stageRegionChangeCredentials(
        expectedGeneration: Long,
        token: String,
        expiresAt: String,
        userId: String,
    ): Long? = stageCredentials(
        expectedGeneration = expectedGeneration,
        expectedState = SessionTransitionState.REGION_CHANGE_IN_PROGRESS,
        token = token,
        expiresAt = expiresAt,
        userId = userId,
        commitResult = stageRegionChangeCommitResult,
    )

    override fun completeRegionChangeTransition(
        expectedGeneration: Long,
        userId: String,
        newWorkRegionCode: String,
    ): Boolean = completeDestructive(
        expectedGeneration = expectedGeneration,
        expectedState = SessionTransitionState.REGION_CHANGE_IN_PROGRESS,
        userId = userId,
        newWorkRegionCode = newWorkRegionCode,
        commitResult = completeRegionChangeCommitResult,
    )

    override fun beginLogoutTransition(): Long {
        beginLogoutCallCount++
        if (failBeginLogout) {
            throw IllegalStateException("Simulated commit failure at beginLogoutTransition")
        }
        generation += 1L
        transitionState = SessionTransitionState.LOGOUT_IN_PROGRESS
        transitionPhase = TransitionPhase.NONE
        return generation
    }

    override fun clearCredentials(): Boolean {
        clearCredentialsCallCount++
        if (!clearCredentialsCommitResult) return false
        token = null
        expiresAt = null
        userId = null
        hasCorruptedCredentials = false
        generation += 1L
        return true
    }

    override fun clearCredentialsIfGeneration(expectedGeneration: Long): Boolean {
        if (generation != expectedGeneration) return false
        return clearCredentials()
    }

    override fun invalidateCorruptedSession(): Boolean {
        invalidateCorruptedCallCount++
        val nextGen = generation + 1L
        if (!clearCredentialsCommitResult) {
            generation = nextGen + 1L
            transitionState = SessionTransitionState.LOGOUT_IN_PROGRESS
            return false
        }
        token = null
        expiresAt = null
        userId = null
        hasCorruptedCredentials = false
        generation = nextGen
        transitionState = SessionTransitionState.IDLE
        transitionPhase = TransitionPhase.NONE
        return true
    }

    override fun completeLogoutTransition(): Boolean {
        completeLogoutCallCount++
        if (!completeLogoutCommitResult) return false
        transitionState = SessionTransitionState.IDLE
        transitionPhase = TransitionPhase.NONE
        return true
    }

    override fun resetCleanAccountSwitchRecovery(): Boolean {
        if (!resetCleanSwitchRecoveryCommitResult) return false
        token = null
        expiresAt = null
        userId = null
        hasCorruptedCredentials = false
        dataOwnership = DataOwnership(DataOwnershipState.NONE, null)
        lastWorkRegionCode = null
        hasWorkRegionMismatch = false
        generation += 1L
        transitionState = SessionTransitionState.IDLE
        transitionPhase = TransitionPhase.NONE
        return true
    }

    override fun resetCleanRegionChangeRecovery(ownerUserId: String): Boolean {
        if (!resetCleanRegionRecoveryCommitResult) return false
        token = null
        expiresAt = null
        userId = null
        hasCorruptedCredentials = false
        dataOwnership = DataOwnership(DataOwnershipState.OWNED, ownerUserId)
        lastWorkRegionCode = null
        hasWorkRegionMismatch = false
        generation += 1L
        transitionState = SessionTransitionState.IDLE
        transitionPhase = TransitionPhase.NONE
        return true
    }

    private fun beginDestructive(
        expectedGeneration: Long,
        targetState: SessionTransitionState,
        commitResult: Boolean,
    ): Long? {
        if (generation != expectedGeneration || transitionState != SessionTransitionState.IDLE) {
            return null
        }
        val nextGeneration = generation + 1L
        if (!commitResult) {
            generation = nextGeneration + 1L
            transitionState = targetState
            transitionPhase = TransitionPhase.CLEANUP_PENDING
            return null
        }
        generation = nextGeneration
        transitionState = targetState
        transitionPhase = TransitionPhase.CLEANUP_PENDING
        return nextGeneration
    }

    private fun stageCredentials(
        expectedGeneration: Long,
        expectedState: SessionTransitionState,
        token: String,
        expiresAt: String,
        userId: String,
        commitResult: Boolean,
    ): Long? {
        if (generation != expectedGeneration || transitionState != expectedState) {
            return null
        }
        if (!commitResult) return null
        this.token = token
        this.expiresAt = expiresAt
        this.userId = userId
        this.hasCorruptedCredentials = false
        this.generation += 1L
        this.transitionPhase = TransitionPhase.CREDENTIALS_STAGED
        return this.generation
    }

    private fun completeDestructive(
        expectedGeneration: Long,
        expectedState: SessionTransitionState,
        userId: String,
        newWorkRegionCode: String,
        commitResult: Boolean,
    ): Boolean {
        if (generation != expectedGeneration ||
            transitionState != expectedState ||
            this.userId != userId
        ) {
            return false
        }
        if (!commitResult) return false
        dataOwnership = DataOwnership(DataOwnershipState.OWNED, userId)
        lastWorkRegionCode = newWorkRegionCode
        hasWorkRegionMismatch = false
        transitionState = SessionTransitionState.IDLE
        transitionPhase = TransitionPhase.NONE
        return true
    }
}
