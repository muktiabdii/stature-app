package com.stature.app.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.sync.SyncStatusObserver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

private const val STATUS_PENDING = "PENDING"
private const val STATUS_SYNCING = "SYNCING"
private const val STATUS_FAILED = "FAILED"
private const val STATUS_CONFLICT = "CONFLICT"

/**
 * ViewModel untuk layar Akun (`ProfileScreen`).
 *
 * Mengobservasi identitas Nakes, hierarki wilayah kerja, waktu sinkronisasi terakhir,
 * jumlah antrean belum terkirim (`children` + `screenings`), dan mengelola aksi logout.
 */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val localUserRepository: LocalUserRepository,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val childRepository: ChildRepository,
    private val screeningRepository: ScreeningRepository,
    private val syncStatusObserver: SyncStatusObserver,
    private val authRepository: AuthRepository,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState(isLoading = true))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val pullSyncAtFlow = MutableStateFlow<String?>(null)
    private val dialogStateFlow = MutableStateFlow(LogoutDialogState())

    init {
        refreshLastPullSyncAt()
        observeProfileData()
    }

    fun onLogoutClicked() {
        dialogStateFlow.update { it.copy(isVisible = true, hasError = false) }
    }

    fun onDismissLogoutDialog() {
        if (dialogStateFlow.value.isLoggingOut) return
        dialogStateFlow.update { it.copy(isVisible = false) }
    }

    fun onConfirmLogout() {
        if (dialogStateFlow.value.isLoggingOut) return
        dialogStateFlow.update { it.copy(isLoggingOut = true, hasError = false) }

        viewModelScope.launch {
            val succeeded = try {
                withContext(dispatchers.io) {
                    authRepository.logout()
                }
                true
            } catch (ce: CancellationException) {
                dialogStateFlow.update { it.copy(isLoggingOut = false) }
                throw ce
            } catch (_: Exception) {
                false
            }

            if (succeeded) {
                dialogStateFlow.update {
                    LogoutDialogState(
                        isVisible = false,
                        isLoggingOut = false,
                        logoutSuccess = true,
                        hasError = false,
                    )
                }
            } else {
                dialogStateFlow.update {
                    it.copy(isVisible = false, isLoggingOut = false, hasError = true)
                }
            }
        }
    }

    fun onLogoutNavigated() {
        dialogStateFlow.update { it.copy(logoutSuccess = false) }
    }

    private fun refreshLastPullSyncAt() {
        viewModelScope.launch {
            val timestamp = withContext(dispatchers.io) {
                runCatching { syncStatusObserver.getLastChildrenPullSyncAt() }.getOrNull()
            }
            pullSyncAtFlow.value = timestamp
        }
    }

    private fun observeProfileData() {
        viewModelScope.launch {
            combine(
                localUserRepository.observeLocalUser(),
                childRepository.observeAllChildren(),
                screeningRepository.observeAllActiveScreenings(),
                pullSyncAtFlow,
                dialogStateFlow,
            ) { user, children, screenings, pullSyncAt, dialogState ->
                val regionHierarchy = user?.workRegionCode?.let { code ->
                    resolveRegionHierarchyOrNull(code)
                }
                val allStatuses = children.map { it.syncStatus.uppercase() } +
                    screenings.map { it.screening.syncStatus.uppercase() }

                val latestSyncAt = resolveLatestTimestamp(
                    childSyncedTimestamps = children.mapNotNull { it.syncedAt },
                    screeningSyncedTimestamps = screenings.mapNotNull { it.screening.syncedAt },
                    pullSyncAt = pullSyncAt,
                )

                ProfileUiState(
                    isLoading = false,
                    userName = user?.name,
                    userEmail = user?.email,
                    workRegionHierarchy = regionHierarchy,
                    lastSuccessfulSyncAt = latestSyncAt,
                    pendingCount = allStatuses.count { it == STATUS_PENDING },
                    syncingCount = allStatuses.count { it == STATUS_SYNCING },
                    failedCount = allStatuses.count { it == STATUS_FAILED },
                    conflictCount = allStatuses.count { it == STATUS_CONFLICT },
                    showLogoutDialog = dialogState.isVisible,
                    isLoggingOut = dialogState.isLoggingOut,
                    logoutSuccess = dialogState.logoutSuccess,
                    hasLogoutError = dialogState.hasError,
                    hasLoadError = false,
                )
            }
                .flowOn(dispatchers.io)
                .catch {
                    _uiState.update { state -> state.copy(isLoading = false, hasLoadError = true) }
                }
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    private suspend fun resolveRegionHierarchyOrNull(workRegionCode: String): String? =
        withContext(dispatchers.io) {
            val resolved = administrativeRegionRepository.resolveRegionHierarchy(workRegionCode)
            resolved.takeIf { it.isNotBlank() && it != workRegionCode }
        }

    private fun resolveLatestTimestamp(
        childSyncedTimestamps: List<String>,
        screeningSyncedTimestamps: List<String>,
        pullSyncAt: String?,
    ): String? {
        val candidates = buildList {
            addAll(childSyncedTimestamps)
            addAll(screeningSyncedTimestamps)
            if (!pullSyncAt.isNullOrBlank()) {
                add(pullSyncAt)
            }
        }
        return candidates
            .mapNotNull { raw ->
                runCatching { Instant.parse(raw.trim()) }.getOrNull()?.let { instant -> raw to instant }
            }
            .maxByOrNull { (_, instant) -> instant }
            ?.first
    }

    private data class LogoutDialogState(
        val isVisible: Boolean = false,
        val isLoggingOut: Boolean = false,
        val logoutSuccess: Boolean = false,
        val hasError: Boolean = false,
    )
}
