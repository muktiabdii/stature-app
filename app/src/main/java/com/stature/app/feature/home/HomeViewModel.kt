package com.stature.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.clock.SessionClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.sync.ConnectivityObserver
import com.stature.app.domain.sync.SyncStatusObserver
import com.stature.app.domain.sync.SyncTrigger
import com.stature.app.domain.sync.SyncWorkState
import com.stature.app.domain.usecase.CheckSessionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

private const val RECENT_SCREENINGS_LIMIT = 3
private const val STATUS_PENDING = "PENDING"
private const val STATUS_SYNCING = "SYNCING"
private const val STATUS_FAILED = "FAILED"
private const val STATUS_CONFLICT = "CONFLICT"
private const val MANUAL_SYNC_START_TIMEOUT_MS = 3_000L
private const val MILLIS_PER_DAY = 86_400_000L
private val GRACE_PERIOD: Duration = Duration.ofDays(7)
private val JAKARTA_ZONE: ZoneId = ZoneId.of("Asia/Jakarta")

/**
 * ViewModel untuk layar Beranda (`HomeScreen`).
 *
 * Menggabungkan informasi Nakes, wilayah kerja, status sesi offline/masa tenggang,
 * agregasi status antrean sinkronisasi (`children` + `screenings`), serta maksimal
 * 3 riwayat skrining terbaru secara reaktif.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val localUserRepository: LocalUserRepository,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val childRepository: ChildRepository,
    private val screeningRepository: ScreeningRepository,
    private val sessionRepository: SessionRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val connectivityObserver: ConnectivityObserver,
    private val syncStatusObserver: SyncStatusObserver,
    private val syncTrigger: SyncTrigger,
    private val clock: AppClock,
    @param:SessionClock private val sessionClock: AppClock,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(isLoading = true))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val sessionInfoFlow = MutableStateFlow(SessionBannerInfo())
    private val manualSyncStateFlow = MutableStateFlow(ManualSyncState())
    private val pullSyncAtFlow = MutableStateFlow<String?>(null)
    private var manualSyncResetJob: Job? = null
    private var lastObservedWorkRunning = false
    private var lastObservedOneTimeEnqueued = false

    init {
        refreshSessionStatus()
        refreshLastPullSyncAt()
        observeSyncWorkTransitions()
        observeHomeData()
    }

    /**
     * Memperbarui evaluasi status sesi (aktif, masa tenggang 7 hari, atau habis).
     */
    fun refreshSessionStatus() {
        viewModelScope.launch(dispatchers.io) {
            val status = checkSessionUseCase()
            val bannerInfo = when (status) {
                is SessionStatus.Active -> SessionBannerInfo(
                    mode = HomeSessionMode.ACTIVE,
                    graceDaysRemaining = null,
                )
                is SessionStatus.OfflineGracePeriod -> SessionBannerInfo(
                    mode = HomeSessionMode.OFFLINE_GRACE_PERIOD,
                    graceDaysRemaining = calculateGraceDaysRemaining(),
                )
                is SessionStatus.Expired -> SessionBannerInfo(
                    mode = HomeSessionMode.EXPIRED,
                    graceDaysRemaining = null,
                )
                is SessionStatus.Unauthenticated -> SessionBannerInfo(
                    mode = HomeSessionMode.UNAUTHENTICATED,
                    graceDaysRemaining = null,
                )
            }
            sessionInfoFlow.value = bannerInfo
        }
    }

    /**
     * Memicu sinkronisasi manual dari kartu status di Beranda melalui [SyncTrigger] existing.
     */
    fun onManualSyncClick() {
        if (!_uiState.value.canSendNow) return

        viewModelScope.launch {
            val status = withContext(dispatchers.io) {
                checkSessionUseCase()
            }
            if (status !is SessionStatus.Active) {
                refreshSessionStatus()
                return@launch
            }

            manualSyncStateFlow.value = ManualSyncState(isRequested = true, hasEnqueueError = false)
            scheduleManualSyncFallbackReset()
            try {
                syncTrigger.triggerOneTimeSync()
            } catch (_: RuntimeException) {
                manualSyncResetJob?.cancel()
                manualSyncStateFlow.value = ManualSyncState(isRequested = false, hasEnqueueError = true)
            }
        }
    }

    private fun refreshLastPullSyncAt() {
        viewModelScope.launch {
            val timestamp = withContext(dispatchers.io) {
                runCatching { syncStatusObserver.getLastChildrenPullSyncAt() }.getOrNull()
            }
            pullSyncAtFlow.value = timestamp
        }
    }

    private fun observeSyncWorkTransitions() {
        viewModelScope.launch {
            syncStatusObserver.syncWorkState
                .catch { /* Abaikan error sementara stream status worker */ }
                .collect { workState ->
                    val finished = lastObservedWorkRunning && !workState.isRunning
                    val leftEnqueuedWithoutRunning =
                        lastObservedOneTimeEnqueued && !workState.isOneTimeEnqueued && !workState.isRunning
                    lastObservedWorkRunning = workState.isRunning
                    lastObservedOneTimeEnqueued = workState.isOneTimeEnqueued

                    if ((workState.isRunning || leftEnqueuedWithoutRunning) && manualSyncStateFlow.value.isRequested) {
                        clearManualSyncRequest()
                    }
                    if (finished) {
                        refreshLastPullSyncAt()
                    }
                }
        }
    }

    private fun observeHomeData() {
        viewModelScope.launch {
            val dataFlow = combine(
                localUserRepository.observeLocalUser(),
                childRepository.observeAllChildren(),
                screeningRepository.observeAllActiveScreenings(),
            ) { user, children, screenings ->
                Triple(user, children, screenings)
            }

            val statusFlow = combine(
                connectivityObserver.isOnline,
                syncStatusObserver.syncWorkState,
                sessionInfoFlow,
                manualSyncStateFlow,
                pullSyncAtFlow,
            ) { isOnline, workState, sessionInfo, manualState, pullSyncAt ->
                HomeStatusSnapshot(isOnline, workState, sessionInfo, manualState, pullSyncAt)
            }

            combine(dataFlow, statusFlow) { (user, children, screenings), status ->
                val workRegionName = user?.workRegionCode?.let { resolveWorkRegionName(it) }

                val allSyncStatuses = children.map { it.syncStatus.uppercase() } +
                    screenings.map { it.screening.syncStatus.uppercase() }

                val pendingCount = allSyncStatuses.count { it == STATUS_PENDING }
                val syncingCount = allSyncStatuses.count { it == STATUS_SYNCING }
                val failedCount = allSyncStatuses.count { it == STATUS_FAILED }
                val conflictCount = allSyncStatuses.count { it == STATUS_CONFLICT }

                val isSyncing = status.isOnline && (
                    status.workState.isRunning ||
                        syncingCount > 0 ||
                        (status.manualState.isRequested && status.workState.isOneTimeEnqueued)
                    )

                val lastSuccessfulSyncAt = resolveLatestTimestamp(
                    childSyncedTimestamps = children.mapNotNull { it.syncedAt },
                    screeningSyncedTimestamps = screenings.mapNotNull { it.screening.syncedAt },
                    pullSyncAt = status.pullSyncAt,
                )

                HomeUiState(
                    isLoading = false,
                    userName = user?.name,
                    workRegionName = workRegionName,
                    isOnline = status.isOnline,
                    sessionMode = status.sessionInfo.mode,
                    graceDaysRemaining = status.sessionInfo.graceDaysRemaining,
                    pendingCount = pendingCount,
                    syncingCount = syncingCount,
                    failedCount = failedCount,
                    conflictCount = conflictCount,
                    isSyncing = isSyncing,
                    lastSuccessfulSyncAt = lastSuccessfulSyncAt,
                    recentScreenings = screenings.take(RECENT_SCREENINGS_LIMIT),
                    todayDate = clock.now().atZone(JAKARTA_ZONE).toLocalDate(),
                    hasEnqueueError = status.manualState.hasEnqueueError,
                    hasLoadError = false,
                )
            }
                .flowOn(dispatchers.io)
                .catch {
                    _uiState.update { state -> state.copy(isLoading = false, hasLoadError = true) }
                }
                .collect { state ->
                    if (manualSyncStateFlow.value.isRequested && (!state.isOnline || state.syncingCount > 0)) {
                        clearManualSyncRequest()
                    }
                    _uiState.value = state
                }
        }
    }

    private suspend fun resolveWorkRegionName(workRegionCode: String): String? =
        withContext(dispatchers.io) {
            val direct = administrativeRegionRepository.getRegionByCode(workRegionCode)
            if (direct != null && direct.regionName.isNotBlank() && direct.regionName != workRegionCode) {
                return@withContext direct.regionName
            }
            val cleanCode = workRegionCode.replace(".", "")
            administrativeRegionRepository.getAllRegions()
                .firstOrNull {
                    it.regionCode.replace(".", "") == cleanCode &&
                        it.regionName.isNotBlank() &&
                        it.regionName != workRegionCode
                }
                ?.regionName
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

    private fun calculateGraceDaysRemaining(): Int {
        val expiresAtRaw = sessionRepository.readExpiresAt() ?: return 1
        val expiresAt = runCatching { Instant.parse(expiresAtRaw) }.getOrNull() ?: return 1
        val deadline = expiresAt.plus(GRACE_PERIOD)
        val remainingMillis = Duration.between(sessionClock.now(), deadline).toMillis()
        if (remainingMillis <= 0L) return 1
        return ((remainingMillis + MILLIS_PER_DAY - 1L) / MILLIS_PER_DAY).toInt().coerceIn(1, 7)
    }

    private fun clearManualSyncRequest() {
        manualSyncResetJob?.cancel()
        manualSyncStateFlow.update { it.copy(isRequested = false) }
    }

    private fun scheduleManualSyncFallbackReset() {
        manualSyncResetJob?.cancel()
        manualSyncResetJob = viewModelScope.launch {
            delay(MANUAL_SYNC_START_TIMEOUT_MS)
            if (!lastObservedWorkRunning && !lastObservedOneTimeEnqueued) {
                manualSyncStateFlow.update { it.copy(isRequested = false) }
            }
        }
    }

    private data class SessionBannerInfo(
        val mode: HomeSessionMode = HomeSessionMode.ACTIVE,
        val graceDaysRemaining: Int? = null,
    )

    private data class ManualSyncState(
        val isRequested: Boolean = false,
        val hasEnqueueError: Boolean = false,
    )

    private data class HomeStatusSnapshot(
        val isOnline: Boolean,
        val workState: SyncWorkState,
        val sessionInfo: SessionBannerInfo,
        val manualState: ManualSyncState,
        val pullSyncAt: String?,
    )
}
