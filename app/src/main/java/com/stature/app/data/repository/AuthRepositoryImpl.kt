package com.stature.app.data.repository

import android.util.Log
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.mapper.toAuthResult
import com.stature.app.data.remote.api.AuthApiService
import com.stature.app.data.remote.api.NetworkErrorMapper
import com.stature.app.data.remote.dto.LoginRequestDto
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.data.session.SessionStorage
import com.stature.app.data.session.SessionTransitionState
import com.stature.app.domain.model.AuthResult
import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.model.TransitionPhase
import com.stature.app.domain.model.toLoginError
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.repository.LocalUserRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

private const val TAG = "AuthRepository"

/**
 * Ringkasan data operasional belum tersinkronisasi yang menjadi blocker pergantian akun.
 */
data class UnsyncedAccountDataSummary(
    val unsyncedChildrenCount: Int,
    val unsyncedScreeningsCount: Int,
    val pendingServerChangesCount: Int,
) {
    /** Total item operasional belum selesai (hanya akurat bila tidak ada snapshot konflik terpisah). */
    val totalCount: Int
        get() = unsyncedChildrenCount + unsyncedScreeningsCount

    val hasUnresolvedBlocker: Boolean
        get() = unsyncedChildrenCount > 0 || unsyncedScreeningsCount > 0 || pendingServerChangesCount > 0

    /** True bila terdapat snapshot `pending_server_changes` saat tabel children/screenings sendiri tidak menunjukkan jumlah unsynced yang mencakupnya. */
    val hasUnverifiedConflictSnapshot: Boolean
        get() = pendingServerChangesCount > 0 && pendingServerChangesCount > unsyncedChildrenCount
}

/**
 * Implementasi [AuthRepository] dengan pengamanan siklus hidup sesi, durable ownership guard,
 * account switching flow dengan controlled cache cleanup, dan controlled work region transition
 * pada akun sama (Checkpoint 7.2B.1, 7.2C, & 7.2C.1).
 *
 * **Lock ordering (ketat, tidak pernah ditahan saat HTTP maupun cancellation WorkManager):**
 * `transitionMutex` (Level 1) → `SessionCommitBarrier` (Level 3) →
 * `Room transaction` (Level 4) → `SecureTokenStorage.lock` (Level 5).
 */
internal class AuthRepositoryImpl(
    private val authApiService: AuthApiService,
    private val sessionStorage: SessionStorage,
    private val localUserRepository: LocalUserRepository,
    private val commitBarrier: SessionCommitBarrier,
    private val dispatchers: CoroutineDispatchers,
    private val hasOperationalData: suspend () -> Boolean,
    private val readUnsyncedSummary: suspend () -> UnsyncedAccountDataSummary,
    private val cleanupAccountScopedCache: suspend () -> Unit,
    private val cancelAllSyncWork: () -> Unit,
    private val hasOperationalRows: suspend () -> Boolean = hasOperationalData,
    private val resetChildrenSyncState: suspend () -> Unit = {},
    private val cleanupRegionScopedCache: suspend () -> Unit = cleanupAccountScopedCache,
) : AuthRepository {

    private val transitionMutex = Mutex()

    @Volatile
    private var pendingAccountSwitch: PendingAccountSwitch? = null

    @Volatile
    private var pendingWorkRegionChange: PendingWorkRegionChange? = null

    override suspend fun login(email: String, password: String): AppResult<AuthResult, LoginError> =
        withContext(dispatchers.io) {
            val startGeneration = transitionMutex.withLock {
                if (sessionStorage.readTransitionState() != SessionTransitionState.IDLE) {
                    return@withContext AppResult.Failure(LoginError.SessionRecoveryPending)
                }
                sessionStorage.readSessionGeneration()
            }

            // HTTP login berjalan TANPA menahan mutex maupun commit barrier
            val networkResult = NetworkErrorMapper.safeCall {
                authApiService.login(LoginRequestDto(email = email, password = password))
            }

            if (networkResult is AppResult.Failure) {
                return@withContext AppResult.Failure(networkResult.error.toLoginError())
            }

            val responseDto = (networkResult as AppResult.Success).value
            val user = responseDto.data.user
            if (user.role != ROLE_NAKES || user.workRegionCode == null) {
                return@withContext AppResult.Failure(LoginError.AccountNotAllowed)
            }

            val authResult = responseDto.toAuthResult()

            transitionMutex.withLock {
                commitBarrier.withLock {
                    pendingAccountSwitch = null
                    pendingWorkRegionChange = null

                    val snapshot = sessionStorage.readSessionSnapshot()
                    if (snapshot.isTransitionInProgress || snapshot.generation != startGeneration) {
                        return@withLock AppResult.Failure(LoginError.SessionRecoveryPending)
                    }

                    val existingUsers = localUserRepository.getAllLocalUsers()
                    if (existingUsers.size > 1) {
                        persistUnverifiedOwnershipSafely()
                        return@withLock AppResult.Failure(LoginError.UnverifiedLegacyData)
                    }

                    val operationalDataPresent = hasOperationalData()
                    val ownership = snapshot.dataOwnership
                    val candidateUserId = authResult.user.userId

                    // Deteksi pemilik saat ini yang terverifikasi (dari durable ownership atau single verified local_user)
                    val verifiedCurrentOwner: String? = when (ownership.state) {
                        DataOwnershipState.OWNED -> ownership.ownerUserId
                        DataOwnershipState.UNVERIFIED -> {
                            return@withLock AppResult.Failure(LoginError.UnverifiedLegacyData)
                        }
                        DataOwnershipState.NONE -> when {
                            existingUsers.size == 1 && snapshot.userId == existingUsers.single().userId -> {
                                existingUsers.single().userId
                            }
                            operationalDataPresent -> {
                                persistUnverifiedOwnershipSafely()
                                return@withLock AppResult.Failure(LoginError.UnverifiedLegacyData)
                            }
                            else -> null
                        }
                    }

                    // Existing different local_user row yang belum di-logout
                    if (existingUsers.size == 1 && existingUsers.single().userId != candidateUserId) {
                        return@withLock evaluateAccountSwitchLocked(
                            startGeneration = startGeneration,
                            previousOwnerUserId = existingUsers.single().userId,
                            authResult = authResult,
                        )
                    }

                    // Different-account login pasca-logout (OF-06 & OF-14)
                    if (verifiedCurrentOwner != null && verifiedCurrentOwner != candidateUserId) {
                        return@withLock evaluateAccountSwitchLocked(
                            startGeneration = startGeneration,
                            previousOwnerUserId = verifiedCurrentOwner,
                            authResult = authResult,
                        )
                    }

                    // Same-account login atau database kosong: controlled work region transition (OF-19)
                    val previousRegion = snapshot.lastWorkRegionCode
                    val newRegion = authResult.user.workRegionCode

                    if (verifiedCurrentOwner == candidateUserId && !previousRegion.isNullOrBlank()) {
                        if (previousRegion == newRegion) {
                            // B.1: Wilayah tidak berubah (atau backend mengembalikan user ke wilayah asal).
                            val regionMetaPersisted = sessionStorage.persistWorkRegionMetadata(
                                lastWorkRegionCode = newRegion,
                                hasMismatch = false,
                            )
                            if (!regionMetaPersisted) {
                                return@withLock AppResult.Failure(
                                    LoginError.Unknown(IllegalStateException("Failed to persist work region metadata")),
                                )
                            }
                            return@withLock activateFreshOrSameAccountSessionLocked(startGeneration, authResult)
                        }

                        // Wilayah berubah pada akun yang sama
                        val operationalRowsPresent = hasOperationalRows()
                        if (!operationalRowsPresent) {
                            // B.2: Tidak ada baris operasional (kosong atau cursor-only).
                            if (operationalDataPresent) {
                                try {
                                    resetChildrenSyncState()
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: Exception) {
                                    Log.e(TAG, "Failed resetting old region pull cursor: ${e.javaClass.simpleName}", e)
                                    return@withLock AppResult.Failure(LoginError.Unknown(e))
                                }
                            }
                            val regionMetaPersisted = sessionStorage.persistWorkRegionMetadata(
                                lastWorkRegionCode = newRegion,
                                hasMismatch = false,
                            )
                            if (!regionMetaPersisted) {
                                return@withLock AppResult.Failure(
                                    LoginError.Unknown(IllegalStateException("Failed to persist work region metadata")),
                                )
                            }
                            return@withLock activateFreshOrSameAccountSessionLocked(startGeneration, authResult)
                        }

                        // Ada baris operasional: periksa blocker unsynced / konflik
                        val summary = readUnsyncedSummary()
                        if (summary.hasUnresolvedBlocker) {
                            // B.4: Fail-closed; pertahankan previousRegion & seluruh data lama.
                            val regionMetaPersisted = sessionStorage.persistWorkRegionMetadata(
                                lastWorkRegionCode = previousRegion,
                                hasMismatch = true,
                            )
                            if (!regionMetaPersisted) {
                                return@withLock AppResult.Failure(
                                    LoginError.Unknown(IllegalStateException("Failed to persist work region mismatch")),
                                )
                            }
                            return@withLock AppResult.Failure(
                                LoginError.WorkRegionChangeBlocked(
                                    unsyncedCount = summary.totalCount,
                                    hasUnresolvedConflictSnapshot = summary.hasUnverifiedConflictSnapshot,
                                ),
                            )
                        }

                        // B.3: Seluruh data lama SYNCED (0 konflik); minta konfirmasi eksplisit di memori.
                        val confirmationId = UUID.randomUUID().toString()
                        pendingWorkRegionChange = PendingWorkRegionChange(
                            confirmationId = confirmationId,
                            startGeneration = startGeneration,
                            ownerUserId = candidateUserId,
                            previousRegionCode = previousRegion,
                            authResult = authResult,
                        )
                        return@withLock AppResult.Failure(
                            LoginError.WorkRegionChangeConfirmationRequired(confirmationId),
                        )
                    }

                    // Database benar-benar kosong atau kepemilikan sama tanpa metadata wilayah sebelumnya
                    if (snapshot.hasWorkRegionMismatch) {
                        return@withLock AppResult.Failure(
                            LoginError.WorkRegionChangeBlocked(
                                unsyncedCount = 0,
                                hasUnresolvedConflictSnapshot = false,
                            ),
                        )
                    }

                    val regionMetaPersisted = sessionStorage.persistWorkRegionMetadata(
                        lastWorkRegionCode = newRegion,
                        hasMismatch = false,
                    )
                    if (!regionMetaPersisted) {
                        return@withLock AppResult.Failure(
                            LoginError.Unknown(IllegalStateException("Failed to persist work region metadata")),
                        )
                    }

                    activateFreshOrSameAccountSessionLocked(startGeneration, authResult)
                }
            }
        }

    override suspend fun confirmAccountSwitch(confirmationId: String): AppResult<AuthResult, LoginError> =
        withContext(dispatchers.io) {
            transitionMutex.withLock {
                pendingWorkRegionChange = null
                val pending = pendingAccountSwitch
                if (pending == null || pending.confirmationId != confirmationId) {
                    return@withContext AppResult.Failure(LoginError.SessionRecoveryPending)
                }

                // 1. Validasi ulang penuh di bawah commitBarrier sebelum mulai transisi destruktif
                val switchGeneration = commitBarrier.withLock {
                    val snapshot = sessionStorage.readSessionSnapshot()
                    if (snapshot.isTransitionInProgress ||
                        snapshot.generation != pending.startGeneration ||
                        snapshot.dataOwnership.state != DataOwnershipState.OWNED ||
                        snapshot.dataOwnership.ownerUserId != pending.previousOwnerUserId
                    ) {
                        pendingAccountSwitch = null
                        return@withLock null to AppResult.Failure(LoginError.SessionRecoveryPending)
                    }

                    val summary = readUnsyncedSummary()
                    if (summary.hasUnresolvedBlocker) {
                        pendingAccountSwitch = null
                        return@withLock null to AppResult.Failure(
                            LoginError.AccountSwitchBlocked(
                                unsyncedCount = summary.totalCount,
                                hasUnresolvedConflictSnapshot = summary.hasUnverifiedConflictSnapshot,
                            ),
                        )
                    }

                    val gen = sessionStorage.beginAccountSwitchTransition(pending.startGeneration)
                    if (gen == null) {
                        pendingAccountSwitch = null
                        return@withLock null to AppResult.Failure(
                            LoginError.Unknown(IllegalStateException("Failed to persist account switch marker")),
                        )
                    }
                    gen to null
                }

                val activeSwitchGen = switchGeneration.first
                    ?: return@withContext switchGeneration.second
                        ?: AppResult.Failure(LoginError.SessionRecoveryPending)

                // 2. Batalkan background sync DI LUAR commitBarrier agar tidak ada deadlock/blocking IPC
                cancelAllSyncWork()

                // 3. Controlled Room cache cleanup atomik + aktivasi akun baru di bawah commitBarrier
                commitBarrier.withLock {
                    try {
                        cleanupAccountScopedCache()
                    } catch (ce: CancellationException) {
                        pendingAccountSwitch = null
                        throw ce
                    } catch (e: Exception) {
                        pendingAccountSwitch = null
                        Log.e(TAG, "Controlled cache cleanup failed: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    }

                    val phaseCommitted = try {
                        sessionStorage.persistTransitionPhase(TransitionPhase.CLEANUP_COMMITTED)
                    } catch (ce: CancellationException) {
                        pendingAccountSwitch = null
                        throw ce
                    } catch (e: Exception) {
                        pendingAccountSwitch = null
                        Log.e(TAG, "Failed persisting CLEANUP_COMMITTED phase: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    }
                    if (!phaseCommitted) {
                        pendingAccountSwitch = null
                        return@withLock AppResult.Failure(
                            LoginError.Unknown(IllegalStateException("Failed to persist CLEANUP_COMMITTED phase")),
                        )
                    }

                    val stagedGen = try {
                        sessionStorage.stageAccountSwitchCredentials(
                            expectedGeneration = activeSwitchGen,
                            token = pending.authResult.accessToken,
                            expiresAt = pending.authResult.expiresAt,
                            userId = pending.authResult.user.userId,
                        )
                    } catch (ce: CancellationException) {
                        pendingAccountSwitch = null
                        throw ce
                    } catch (e: Exception) {
                        pendingAccountSwitch = null
                        Log.e(TAG, "Failed staging credentials during account switch: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    } ?: run {
                        pendingAccountSwitch = null
                        return@withLock AppResult.Failure(
                            LoginError.Unknown(IllegalStateException("Failed to stage new account credentials")),
                        )
                    }

                    try {
                        localUserRepository.upsertLocalUser(
                            userId = pending.authResult.user.userId,
                            workRegionCode = pending.authResult.user.workRegionCode,
                            lastLoginAt = Instant.now().toString(),
                            name = pending.authResult.user.name,
                            email = pending.authResult.user.email,
                        )
                    } catch (ce: CancellationException) {
                        pendingAccountSwitch = null
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        throw ce
                    } catch (e: Exception) {
                        pendingAccountSwitch = null
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        Log.e(TAG, "Failed persisting new local_user after cleanup: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    }

                    val completed = try {
                        sessionStorage.completeAccountSwitchTransition(
                            expectedGeneration = stagedGen,
                            userId = pending.authResult.user.userId,
                            newWorkRegionCode = pending.authResult.user.workRegionCode,
                        )
                    } catch (ce: CancellationException) {
                        pendingAccountSwitch = null
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        throw ce
                    } catch (e: Exception) {
                        pendingAccountSwitch = null
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        Log.e(TAG, "Failed completing account switch transition: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    }

                    pendingAccountSwitch = null
                    if (!completed) {
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        return@withLock AppResult.Failure(
                            LoginError.Unknown(IllegalStateException("Failed to finalize account switch transition")),
                        )
                    }

                    AppResult.Success(pending.authResult)
                }
            }
        }

    override fun cancelAccountSwitch(confirmationId: String) {
        val current = pendingAccountSwitch
        if (current != null && current.confirmationId == confirmationId) {
            pendingAccountSwitch = null
        }
    }

    override suspend fun confirmWorkRegionChange(confirmationId: String): AppResult<AuthResult, LoginError> =
        withContext(dispatchers.io) {
            transitionMutex.withLock {
                pendingAccountSwitch = null
                val pending = pendingWorkRegionChange
                if (pending == null || pending.confirmationId != confirmationId) {
                    return@withContext AppResult.Failure(LoginError.SessionRecoveryPending)
                }

                // 1. Validasi ulang ownership, generation, wilayah asal, dan unsynced data di bawah barrier
                val transitionGen = commitBarrier.withLock {
                    val snapshot = sessionStorage.readSessionSnapshot()
                    if (snapshot.isTransitionInProgress ||
                        snapshot.generation != pending.startGeneration ||
                        snapshot.dataOwnership.state != DataOwnershipState.OWNED ||
                        snapshot.dataOwnership.ownerUserId != pending.ownerUserId ||
                        snapshot.lastWorkRegionCode != pending.previousRegionCode
                    ) {
                        pendingWorkRegionChange = null
                        return@withLock null to AppResult.Failure(LoginError.SessionRecoveryPending)
                    }

                    val summary = readUnsyncedSummary()
                    if (summary.hasUnresolvedBlocker) {
                        pendingWorkRegionChange = null
                        sessionStorage.persistWorkRegionMetadata(
                            lastWorkRegionCode = pending.previousRegionCode,
                            hasMismatch = true,
                        )
                        return@withLock null to AppResult.Failure(
                            LoginError.WorkRegionChangeBlocked(
                                unsyncedCount = summary.totalCount,
                                hasUnresolvedConflictSnapshot = summary.hasUnverifiedConflictSnapshot,
                            ),
                        )
                    }

                    val gen = sessionStorage.beginRegionChangeTransition(pending.startGeneration)
                    if (gen == null) {
                        pendingWorkRegionChange = null
                        return@withLock null to AppResult.Failure(
                            LoginError.Unknown(IllegalStateException("Failed to persist region change marker")),
                        )
                    }
                    gen to null
                }

                val activeGen = transitionGen.first
                    ?: return@withContext transitionGen.second
                        ?: AppResult.Failure(LoginError.SessionRecoveryPending)

                // 2. Batalkan background sync DI LUAR commitBarrier
                cancelAllSyncWork()

                // 3. Controlled region cache cleanup (mempertahankan owner, consent, global regions)
                commitBarrier.withLock {
                    try {
                        cleanupRegionScopedCache()
                    } catch (ce: CancellationException) {
                        pendingWorkRegionChange = null
                        throw ce
                    } catch (e: Exception) {
                        pendingWorkRegionChange = null
                        Log.e(TAG, "Controlled region cache cleanup failed: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    }

                    val phaseCommitted = try {
                        sessionStorage.persistTransitionPhase(TransitionPhase.CLEANUP_COMMITTED)
                    } catch (ce: CancellationException) {
                        pendingWorkRegionChange = null
                        throw ce
                    } catch (e: Exception) {
                        pendingWorkRegionChange = null
                        Log.e(TAG, "Failed persisting CLEANUP_COMMITTED phase: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    }
                    if (!phaseCommitted) {
                        pendingWorkRegionChange = null
                        return@withLock AppResult.Failure(
                            LoginError.Unknown(IllegalStateException("Failed to persist CLEANUP_COMMITTED phase")),
                        )
                    }

                    val stagedGen = try {
                        sessionStorage.stageRegionChangeCredentials(
                            expectedGeneration = activeGen,
                            token = pending.authResult.accessToken,
                            expiresAt = pending.authResult.expiresAt,
                            userId = pending.authResult.user.userId,
                        )
                    } catch (ce: CancellationException) {
                        pendingWorkRegionChange = null
                        throw ce
                    } catch (e: Exception) {
                        pendingWorkRegionChange = null
                        Log.e(TAG, "Failed staging credentials during region change: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    } ?: run {
                        pendingWorkRegionChange = null
                        return@withLock AppResult.Failure(
                            LoginError.Unknown(IllegalStateException("Failed to stage credentials during region change")),
                        )
                    }

                    try {
                        localUserRepository.upsertLocalUser(
                            userId = pending.authResult.user.userId,
                            workRegionCode = pending.authResult.user.workRegionCode,
                            lastLoginAt = Instant.now().toString(),
                            name = pending.authResult.user.name,
                            email = pending.authResult.user.email,
                        )
                    } catch (ce: CancellationException) {
                        pendingWorkRegionChange = null
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        throw ce
                    } catch (e: Exception) {
                        pendingWorkRegionChange = null
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        Log.e(TAG, "Failed updating local_user region after cleanup: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    }

                    val completed = try {
                        sessionStorage.completeRegionChangeTransition(
                            expectedGeneration = stagedGen,
                            userId = pending.authResult.user.userId,
                            newWorkRegionCode = pending.authResult.user.workRegionCode,
                        )
                    } catch (ce: CancellationException) {
                        pendingWorkRegionChange = null
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        throw ce
                    } catch (e: Exception) {
                        pendingWorkRegionChange = null
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        Log.e(TAG, "Failed completing region change transition: ${e.javaClass.simpleName}", e)
                        return@withLock AppResult.Failure(LoginError.Unknown(e))
                    }

                    pendingWorkRegionChange = null
                    if (!completed) {
                        sessionStorage.clearCredentialsIfGeneration(stagedGen)
                        return@withLock AppResult.Failure(
                            LoginError.Unknown(IllegalStateException("Failed to finalize region change transition")),
                        )
                    }

                    AppResult.Success(pending.authResult)
                }
            }
        }

    override fun cancelWorkRegionChange(confirmationId: String) {
        val current = pendingWorkRegionChange
        if (current != null && current.confirmationId == confirmationId) {
            pendingWorkRegionChange = null
        }
    }

    override suspend fun logout() = withContext(dispatchers.io) {
        transitionMutex.withLock {
            pendingAccountSwitch = null
            pendingWorkRegionChange = null
            logoutLocked()
        }
    }

    override suspend fun recoverPendingLogoutIfNeeded(): Boolean = withContext(dispatchers.io) {
        transitionMutex.withLock {
            pendingAccountSwitch = null
            pendingWorkRegionChange = null
            val snapshot = commitBarrier.withLock {
                sessionStorage.readSessionSnapshot()
            }
            when {
                snapshot.isAccountSwitchInProgress -> {
                    recoverAccountSwitchLocked(snapshot.transitionPhase)
                    true
                }
                snapshot.isRegionChangeInProgress -> {
                    recoverRegionChangeLocked(snapshot.transitionPhase, snapshot.dataOwnership.ownerUserId)
                    true
                }
                snapshot.isLoginInProgress || snapshot.isLogoutInProgress -> {
                    logoutLocked()
                    true
                }
                snapshot.hasCorruptedCredentials -> {
                    commitBarrier.withLock {
                        sessionStorage.invalidateCorruptedSession()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private suspend fun evaluateAccountSwitchLocked(
        startGeneration: Long,
        previousOwnerUserId: String,
        authResult: AuthResult,
    ): AppResult<AuthResult, LoginError> {
        val summary = readUnsyncedSummary()
        if (summary.hasUnresolvedBlocker) {
            return AppResult.Failure(
                LoginError.AccountSwitchBlocked(
                    unsyncedCount = summary.totalCount,
                    hasUnresolvedConflictSnapshot = summary.hasUnverifiedConflictSnapshot,
                ),
            )
        }

        // Data bersih: tahan kredensial calon pengguna HANYA di memori (tidak ditulis ke disk).
        val confirmationId = UUID.randomUUID().toString()
        pendingAccountSwitch = PendingAccountSwitch(
            confirmationId = confirmationId,
            startGeneration = startGeneration,
            previousOwnerUserId = previousOwnerUserId,
            authResult = authResult,
        )
        return AppResult.Failure(LoginError.AccountSwitchConfirmationRequired(confirmationId))
    }

    private suspend fun activateFreshOrSameAccountSessionLocked(
        startGeneration: Long,
        authResult: AuthResult,
    ): AppResult<AuthResult, LoginError> {
        val loginGeneration = try {
            sessionStorage.beginLoginTransition(
                expectedGeneration = startGeneration,
                token = authResult.accessToken,
                expiresAt = authResult.expiresAt,
                userId = authResult.user.userId,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting login transition: ${e.javaClass.simpleName}", e)
            return AppResult.Failure(LoginError.Unknown(e))
        } ?: return AppResult.Failure(
            LoginError.Unknown(IllegalStateException("Login transition commit rejected or failed")),
        )

        try {
            localUserRepository.upsertLocalUser(
                userId = authResult.user.userId,
                workRegionCode = authResult.user.workRegionCode,
                lastLoginAt = Instant.now().toString(),
                name = authResult.user.name,
                email = authResult.user.email,
            )
        } catch (ce: CancellationException) {
            rollbackFailedLoginCredentials(loginGeneration)
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "local_user persistence failed: ${e.javaClass.simpleName}", e)
            rollbackFailedLoginCredentials(loginGeneration)
            return AppResult.Failure(LoginError.Unknown(e))
        }

        val completed = try {
            sessionStorage.completeLoginTransition(
                expectedGeneration = loginGeneration,
                userId = authResult.user.userId,
            )
        } catch (ce: CancellationException) {
            rollbackFailedLoginCredentials(loginGeneration)
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Failed completing login transition: ${e.javaClass.simpleName}", e)
            rollbackFailedLoginCredentials(loginGeneration)
            return AppResult.Failure(LoginError.Unknown(e))
        }

        if (!completed) {
            rollbackFailedLoginCredentials(loginGeneration)
            return AppResult.Failure(
                LoginError.Unknown(IllegalStateException("Failed to commit login completion")),
            )
        }

        return AppResult.Success(authResult)
    }

    private suspend fun recoverAccountSwitchLocked(phase: TransitionPhase) {
        cancelAllSyncWork()
        commitBarrier.withLock {
            localUserRepository.deleteLocalUser()
            when (phase) {
                TransitionPhase.CLEANUP_COMMITTED,
                TransitionPhase.CREDENTIALS_STAGED,
                -> {
                    // Cleanup sudah ter-commit berdasarkan fase durable (bukan menebak dari count DB):
                    // kembalikan ke NONE & IDLE agar akun sah dapat login ulang dari kondisi bersih.
                    if (!sessionStorage.resetCleanAccountSwitchRecovery()) {
                        throw IllegalStateException("Failed resetting clean account switch recovery")
                    }
                }
                TransitionPhase.CLEANUP_PENDING,
                TransitionPhase.NONE,
                -> {
                    // Cleanup belum ter-commit: pertahankan data lama, cursor & ownership; hapus kredensial saja.
                    if (!sessionStorage.clearCredentials()) {
                        throw IllegalStateException("Failed clearing credentials during switch recovery")
                    }
                    if (!sessionStorage.completeLogoutTransition()) {
                        throw IllegalStateException("Failed completing switch recovery transition")
                    }
                }
            }
        }
    }

    private suspend fun recoverRegionChangeLocked(
        phase: TransitionPhase,
        ownerUserId: String?,
    ) {
        cancelAllSyncWork()
        commitBarrier.withLock {
            localUserRepository.deleteLocalUser()
            when (phase) {
                TransitionPhase.CLEANUP_COMMITTED,
                TransitionPhase.CREDENTIALS_STAGED,
                -> {
                    if (!ownerUserId.isNullOrBlank()) {
                        // Cleanup cache wilayah lama sudah ter-commit: pertahankan kepemilikan akun & consent,
                        // bersihkan metadata wilayah lama agar login berikutnya menetapkan wilayah baru.
                        if (!sessionStorage.resetCleanRegionChangeRecovery(ownerUserId)) {
                            throw IllegalStateException("Failed resetting clean region change recovery")
                        }
                    } else {
                        persistUnverifiedOwnershipSafely()
                        if (!sessionStorage.clearCredentials()) {
                            throw IllegalStateException("Failed clearing credentials during region recovery")
                        }
                        if (!sessionStorage.completeLogoutTransition()) {
                            throw IllegalStateException("Failed completing region recovery transition")
                        }
                    }
                }
                TransitionPhase.CLEANUP_PENDING,
                TransitionPhase.NONE,
                -> {
                    // Cleanup belum ter-commit: pertahankan seluruh data wilayah lama, metadata wilayah & ownership.
                    if (!sessionStorage.clearCredentials()) {
                        throw IllegalStateException("Failed clearing credentials during region recovery")
                    }
                    if (!sessionStorage.completeLogoutTransition()) {
                        throw IllegalStateException("Failed completing region recovery transition")
                    }
                }
            }
        }
    }

    private suspend fun logoutLocked() {
        commitBarrier.withLock {
            secureDataOwnershipBeforeLogout()
            sessionStorage.beginLogoutTransition()
        }

        cancelAllSyncWork()

        commitBarrier.withLock {
            localUserRepository.deleteLocalUser()

            val credentialsCleared = sessionStorage.clearCredentials()
            if (!credentialsCleared) {
                throw IllegalStateException("Failed to commit credential removal during logout")
            }

            val transitionCompleted = sessionStorage.completeLogoutTransition()
            if (!transitionCompleted) {
                throw IllegalStateException("Failed to clear logout transition marker")
            }
        }
    }

    private suspend fun secureDataOwnershipBeforeLogout() {
        val snapshot = sessionStorage.readSessionSnapshot()
        val existingUsers = localUserRepository.getAllLocalUsers()
        val operationalDataPresent = hasOperationalData()
        val currentOwnership = snapshot.dataOwnership

        val targetOwnership: DataOwnership? = when (currentOwnership.state) {
            DataOwnershipState.UNVERIFIED -> null
            DataOwnershipState.OWNED -> {
                val conflictingLocalUser = existingUsers.size > 1 ||
                    (existingUsers.size == 1 && existingUsers.single().userId != currentOwnership.ownerUserId)
                if (conflictingLocalUser) {
                    DataOwnership(DataOwnershipState.UNVERIFIED, null)
                } else {
                    null
                }
            }
            DataOwnershipState.NONE -> when {
                existingUsers.size > 1 -> DataOwnership(DataOwnershipState.UNVERIFIED, null)
                existingUsers.size == 1 && snapshot.userId == existingUsers.single().userId -> {
                    DataOwnership(DataOwnershipState.OWNED, existingUsers.single().userId)
                }
                operationalDataPresent || existingUsers.size == 1 -> {
                    DataOwnership(DataOwnershipState.UNVERIFIED, null)
                }
                else -> null
            }
        }

        if (targetOwnership != null) {
            val persisted = sessionStorage.persistDataOwnership(targetOwnership)
            if (!persisted) {
                throw IllegalStateException("Failed to persist durable data ownership before logout")
            }
        }
    }

    private fun persistUnverifiedOwnershipSafely() {
        val persisted = try {
            sessionStorage.persistDataOwnership(DataOwnership(DataOwnershipState.UNVERIFIED, null))
        } catch (_: Exception) {
            false
        }
        if (!persisted) {
            Log.e(TAG, "Failed persisting UNVERIFIED ownership marker")
        }
    }

    private fun rollbackFailedLoginCredentials(expectedGeneration: Long) {
        val cleared = try {
            sessionStorage.clearCredentialsIfGeneration(expectedGeneration)
        } catch (_: Exception) {
            false
        }
        if (!cleared && sessionStorage.readSessionGeneration() == expectedGeneration) {
            try {
                sessionStorage.beginLogoutTransition()
            } catch (_: Exception) {
                Log.e(TAG, "Failed to mark recovery state after conditional login rollback failure")
            }
        }
    }

    private data class PendingAccountSwitch(
        val confirmationId: String,
        val startGeneration: Long,
        val previousOwnerUserId: String,
        val authResult: AuthResult,
    )

    private data class PendingWorkRegionChange(
        val confirmationId: String,
        val startGeneration: Long,
        val ownerUserId: String,
        val previousRegionCode: String,
        val authResult: AuthResult,
    )

    companion object {
        private const val ROLE_NAKES = "NAKES"
    }
}
