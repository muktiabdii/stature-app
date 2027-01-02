package com.stature.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.usecase.CheckOperationalSyncPrerequisiteUseCase
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetPrivacyConsentUseCase
import com.stature.app.domain.usecase.OperationalSyncPrerequisiteResult
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel terpusat untuk mengelola startup flow dan navigation lifecycle awal.
 *
 * Mengoordinasikan pemulihan transisi sesi tertunda, [CheckSessionUseCase],
 * privacy consent per akun (OF-12), readiness wilayah spesifik pengguna (OF-08 & OF-10),
 * fail-closed read guard saat `work_region_mismatch` (OF-19 / Checkpoint 7.2C.1),
 * serta penjadwalan background sync operasional hanya ketika seluruh prasyarat terpenuhi.
 */
@HiltViewModel
class AppEntryViewModel @Inject constructor(
    private val checkSessionUseCase: CheckSessionUseCase,
    private val checkOperationalSyncPrerequisiteUseCase: CheckOperationalSyncPrerequisiteUseCase,
    private val authRepository: AuthRepository,
    private val getPrivacyConsentUseCase: GetPrivacyConsentUseCase,
    private val syncAdministrativeRegionsUseCase: SyncAdministrativeRegionsUseCase,
    private val syncScheduler: com.stature.app.data.sync.SyncScheduler,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _startupState = MutableStateFlow<AppStartupState>(AppStartupState.Loading)
    val startupState: StateFlow<AppStartupState> = _startupState.asStateFlow()

    private var lastForegroundTriggerTimeMs = 0L

    init {
        checkStartupState()
    }

    fun checkStartupState() {
        viewModelScope.launch(dispatchers.io) {
            val recoveryFailed = try {
                authRepository.recoverPendingLogoutIfNeeded()
                false
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                true
            }

            if (recoveryFailed) {
                syncScheduler.cancelAllSyncWork()
                _startupState.value = AppStartupState.Unauthenticated
                return@launch
            }

            val sessionStatus = checkSessionUseCase()

            val newState = when (sessionStatus) {
                is SessionStatus.Active -> {
                    val user = sessionStatus.user
                    if (checkOperationalSyncPrerequisiteUseCase.hasWorkRegionMismatch()) {
                        syncScheduler.cancelAllSyncWork()
                        AppStartupState.WorkRegionMismatch
                    } else if (!getPrivacyConsentUseCase(user.userId)) {
                        syncScheduler.cancelAllSyncWork()
                        AppStartupState.RequiresPrivacyConsent
                    } else {
                        val isRegionReady = checkOperationalSyncPrerequisiteUseCase.isRegionReadyForUser(user.workRegionCode)
                        if (isRegionReady) {
                            syncAdministrativeRegionsUseCase()
                            val postRegionPrereq = checkOperationalSyncPrerequisiteUseCase()
                            when (postRegionPrereq) {
                                is OperationalSyncPrerequisiteResult.Ready -> {
                                    syncScheduler.schedulePeriodicSync()
                                    AppStartupState.Ready
                                }
                                is OperationalSyncPrerequisiteResult.WorkRegionMismatch -> {
                                    // Fail-closed: blokir akses baca & mutasi wilayah lama hingga mismatch selesai.
                                    syncScheduler.cancelAllSyncWork()
                                    AppStartupState.WorkRegionMismatch
                                }
                                is OperationalSyncPrerequisiteResult.PrivacyConsentRequired -> {
                                    syncScheduler.cancelAllSyncWork()
                                    AppStartupState.RequiresPrivacyConsent
                                }
                                is OperationalSyncPrerequisiteResult.RegionSetupRequired -> {
                                    syncScheduler.cancelAllSyncWork()
                                    AppStartupState.RequiresRegionSetup
                                }
                                is OperationalSyncPrerequisiteResult.SessionNotActive -> {
                                    syncScheduler.cancelAllSyncWork()
                                    AppStartupState.Unauthenticated
                                }
                            }
                        } else {
                            syncScheduler.cancelAllSyncWork()
                            AppStartupState.RequiresRegionSetup
                        }
                    }
                }
                is SessionStatus.OfflineGracePeriod -> {
                    syncScheduler.cancelAllSyncWork()
                    val user = sessionStatus.user
                    if (checkOperationalSyncPrerequisiteUseCase.hasWorkRegionMismatch()) {
                        AppStartupState.WorkRegionMismatch
                    } else if (!getPrivacyConsentUseCase(user.userId)) {
                        AppStartupState.RequiresPrivacyConsent
                    } else if (checkOperationalSyncPrerequisiteUseCase.isRegionReadyForUser(user.workRegionCode)) {
                        AppStartupState.Ready
                    } else {
                        AppStartupState.RequiresRegionSetup
                    }
                }
                is SessionStatus.Unauthenticated,
                is SessionStatus.Expired,
                -> {
                    syncScheduler.cancelAllSyncWork()
                    AppStartupState.Unauthenticated
                }
            }

            _startupState.value = newState
        }
    }

    /**
     * Memicu one-time sync dengan throttling 30 detik HANYA ketika sesi Active dan
     * seluruh prasyarat sinkronisasi operasional (consent per akun, region readiness,
     * dan tidak ada region mismatch) terpenuhi.
     */
    fun onAppForeground() {
        val now = System.currentTimeMillis()
        if (now - lastForegroundTriggerTimeMs < FOREGROUND_THROTTLE_MS) return
        lastForegroundTriggerTimeMs = now

        viewModelScope.launch(dispatchers.io) {
            if (checkOperationalSyncPrerequisiteUseCase() is OperationalSyncPrerequisiteResult.Ready) {
                syncScheduler.triggerOneTimeSync()
            }
        }
    }

    /**
     * Melakukan logout aman dari layar blocker `WorkRegionMismatch` tanpa menghapus data lokal.
     */
    fun logoutFromBlockedState(onCompleted: () -> Unit) {
        viewModelScope.launch(dispatchers.main) {
            try {
                kotlinx.coroutines.withContext(dispatchers.io) {
                    authRepository.logout()
                }
            } finally {
                syncScheduler.cancelAllSyncWork()
                _startupState.value = AppStartupState.Unauthenticated
            }
            onCompleted()
        }
    }

    suspend fun resolvePostLoginDestination(): PostAuthDestination {
        val user = when (val status = checkSessionUseCase()) {
            is SessionStatus.Active -> status.user
            is SessionStatus.OfflineGracePeriod -> status.user
            is SessionStatus.Expired,
            is SessionStatus.Unauthenticated,
            -> return PostAuthDestination.Auth
        }

        if (checkOperationalSyncPrerequisiteUseCase.hasWorkRegionMismatch()) {
            syncScheduler.cancelAllSyncWork()
            return PostAuthDestination.WorkRegionMismatch
        }

        if (!getPrivacyConsentUseCase(user.userId)) {
            syncScheduler.cancelAllSyncWork()
            return PostAuthDestination.PrivacyConsent
        }

        return if (checkOperationalSyncPrerequisiteUseCase.isRegionReadyForUser(user.workRegionCode)) {
            if (checkOperationalSyncPrerequisiteUseCase() is OperationalSyncPrerequisiteResult.Ready) {
                syncScheduler.schedulePeriodicSync()
            } else {
                syncScheduler.cancelAllSyncWork()
            }
            PostAuthDestination.Home
        } else {
            syncScheduler.cancelAllSyncWork()
            PostAuthDestination.RegionSetup
        }
    }

    suspend fun evaluateRegionSetupCompletion(
        expectedContext: com.stature.app.domain.model.SessionAuthContext,
    ): RegionSetupCompletionResult = kotlinx.coroutines.withContext(dispatchers.io) {
        val snapshot = checkOperationalSyncPrerequisiteUseCase.readSessionSnapshot()
        if (snapshot.isTransitionInProgress ||
            snapshot.hasCorruptedCredentials ||
            snapshot.generation != expectedContext.generation ||
            snapshot.userId != expectedContext.userId
        ) {
            syncScheduler.cancelAllSyncWork()
            return@withContext RegionSetupCompletionResult.RedirectAuth
        }
        if (snapshot.hasWorkRegionMismatch) {
            syncScheduler.cancelAllSyncWork()
            return@withContext RegionSetupCompletionResult.Blocked
        }

        when (val status = checkSessionUseCase()) {
            is SessionStatus.Active -> {
                if (status.user.userId != expectedContext.userId) {
                    syncScheduler.cancelAllSyncWork()
                    return@withContext RegionSetupCompletionResult.RedirectAuth
                }
                when (checkOperationalSyncPrerequisiteUseCase()) {
                    is OperationalSyncPrerequisiteResult.Ready -> {
                        syncScheduler.schedulePeriodicSync()
                        RegionSetupCompletionResult.NavigateHome
                    }
                    is OperationalSyncPrerequisiteResult.SessionNotActive -> {
                        syncScheduler.cancelAllSyncWork()
                        RegionSetupCompletionResult.RedirectAuth
                    }
                    is OperationalSyncPrerequisiteResult.PrivacyConsentRequired,
                    is OperationalSyncPrerequisiteResult.RegionSetupRequired,
                    is OperationalSyncPrerequisiteResult.WorkRegionMismatch,
                    -> {
                        syncScheduler.cancelAllSyncWork()
                        RegionSetupCompletionResult.Blocked
                    }
                }
            }
            is SessionStatus.OfflineGracePeriod -> {
                // Pertahankan kebijakan akses lokal pada masa tenggang 7 hari tanpa jadwal API sync.
                syncScheduler.cancelAllSyncWork()
                val user = status.user
                if (user.userId != expectedContext.userId) {
                    RegionSetupCompletionResult.RedirectAuth
                } else if (getPrivacyConsentUseCase(user.userId) &&
                    checkOperationalSyncPrerequisiteUseCase.isRegionReadyForUser(user.workRegionCode)
                ) {
                    RegionSetupCompletionResult.NavigateHome
                } else {
                    RegionSetupCompletionResult.Blocked
                }
            }
            is SessionStatus.Expired,
            is SessionStatus.Unauthenticated,
            -> {
                syncScheduler.cancelAllSyncWork()
                RegionSetupCompletionResult.RedirectAuth
            }
        }
    }

    fun onRegionSetupCompleted(
        expectedContext: com.stature.app.domain.model.SessionAuthContext,
        onResult: (RegionSetupCompletionResult) -> Unit,
    ) {
        viewModelScope.launch(dispatchers.main) {
            val decision = evaluateRegionSetupCompletion(expectedContext)
            onResult(decision)
        }
    }
}

private const val FOREGROUND_THROTTLE_MS = 30_000L

/**
 * Hasil validasi penyelesaian onboarding Region Setup (OF23.1).
 */
enum class RegionSetupCompletionResult {
    NavigateHome,
    RedirectAuth,
    Blocked,
}

/**
 * Tujuan navigasi setelah login berhasil.
 */
enum class PostAuthDestination {
    Auth,
    PrivacyConsent,
    RegionSetup,
    WorkRegionMismatch,
    Home,
}
