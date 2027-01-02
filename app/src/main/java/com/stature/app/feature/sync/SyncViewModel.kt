package com.stature.app.feature.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.session.SessionCommitGate
import com.stature.app.domain.sync.ConnectivityObserver
import com.stature.app.domain.sync.SyncStatusObserver
import com.stature.app.domain.sync.SyncTrigger
import com.stature.app.domain.sync.SyncWorkState
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.core.ui.components.sync.SYNC_ERROR_RETRY_EXHAUSTED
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
import java.time.Instant
import javax.inject.Inject

private const val STATUS_PENDING = "PENDING"
private const val STATUS_SYNCING = "SYNCING"
private const val STATUS_FAILED = "FAILED"
private const val STATUS_CONFLICT = "CONFLICT"
private const val MANUAL_SYNC_START_TIMEOUT_MS = 3_000L

/**
 * ViewModel untuk layar utama sinkronisasi data (Kirim Data).
 *
 * Mengagregasi status sinkronisasi dari `children` dan `screenings` secara reaktif
 * tanpa duplikasi hitungan, memisahkan `CONFLICT` dari `FAILED` sesuai aturan OCC,
 * serta memantau konektivitas dan status eksekusi sinkronisasi melalui mekanisme existing.
 */
@HiltViewModel
class SyncViewModel @Inject constructor(
    private val childRepository: ChildRepository,
    private val screeningRepository: ScreeningRepository,
    private val syncTrigger: SyncTrigger,
    private val connectivityObserver: ConnectivityObserver,
    private val syncStatusObserver: SyncStatusObserver,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val sessionRepository: SessionRepository,
    private val commitGate: SessionCommitGate,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SyncUiState(isLoading = true))
    val uiState: StateFlow<SyncUiState> = _uiState.asStateFlow()

    private val manualSyncState = MutableStateFlow(ManualSyncState())
    private val sheetInteractionState = MutableStateFlow(SheetInteractionState())
    private val pullSyncAtFlow = MutableStateFlow<String?>(null)
    private val sessionAccessFlow = MutableStateFlow(SyncSessionAccess.UNKNOWN)
    private var manualSyncResetJob: Job? = null
    private var observeSyncDataJob: Job? = null
    private var lastObservedWorkRunning: Boolean = false
    private var lastObservedOneTimeEnqueued: Boolean = false

    init {
        refreshSessionStatus()
        refreshLastPullSyncAt(clearEnqueueErrorIfAdvanced = false)
        observeSyncWorkTransitions()
        observeSyncData()
    }

    /**
     * Memperbarui evaluasi status sesi untuk mengontrol akses sinkronisasi API dan retry manual.
     */
    fun refreshSessionStatus() {
        viewModelScope.launch(dispatchers.io) {
            val snapshot = sessionRepository.readSessionSnapshot()
            sessionAccessFlow.value = if (snapshot.isTransitionInProgress ||
                snapshot.hasCorruptedCredentials ||
                snapshot.hasWorkRegionMismatch
            ) {
                SyncSessionAccess.UNAUTHENTICATED
            } else {
                checkSessionUseCase().toSyncSessionAccess()
            }
        }
    }

    /**
     * Memulai ulang observasi status sinkronisasi lokal setelah terjadi error pemuatan.
     *
     * Berbeda dari retry item `FAILED`, fungsi ini tidak mengubah status database dan
     * tidak memicu WorkManager / pengiriman data ke server.
     */
    fun onRetryLoadClick() {
        val current = _uiState.value
        if (current.isLoading || current.isRetryingLoad) return

        _uiState.update { state ->
            if (state.hasLoadedData) {
                state.copy(isRetryingLoad = true)
            } else {
                state.copy(isLoading = true, isRetryingLoad = false, errorMessage = null)
            }
        }
        refreshSessionStatus()
        refreshLastPullSyncAt(clearEnqueueErrorIfAdvanced = false)
        observeSyncData()
    }

    /**
     * Memicu sinkronisasi manual melalui [SyncTrigger] existing (WorkManager + SyncManager).
     *
     * Tidak dijalankan saat offline, sedang mengirim, data belum mutakhir, sesi bukan [SessionStatus.Active],
     * atau tidak ada item PENDING. Item `CONFLICT` dan `FAILED` tidak diubah atau di-retry dari sini.
     */
    fun onManualSyncClick() {
        val current = _uiState.value
        if (!current.canTriggerManualSync) return

        viewModelScope.launch {
            val access = withContext(dispatchers.io) {
                val snapshot = sessionRepository.readSessionSnapshot()
                if (snapshot.isTransitionInProgress ||
                    snapshot.hasCorruptedCredentials ||
                    snapshot.hasWorkRegionMismatch
                ) {
                    SyncSessionAccess.UNAUTHENTICATED
                } else {
                    checkSessionUseCase().toSyncSessionAccess()
                }
            }
            sessionAccessFlow.value = access
            if (access != SyncSessionAccess.ACTIVE) return@launch
            val latest = _uiState.value
            if (!latest.isOnline || latest.isSyncing || !latest.hasLoadedData || latest.errorMessage != null || latest.pendingCount <= 0) {
                return@launch
            }
            enqueueOneTimeSync()
        }
    }

    /**
     * Membuka bottom sheet detail kegagalan untuk item `FAILED` yang dipilih.
     */
    fun onFailedItemClick(item: SyncQueueItem) {
        if (item.status != SyncItemStatus.FAILED) return
        sheetInteractionState.update {
            it.copy(selectedKey = item.key, hasRetryError = false)
        }
    }

    /**
     * Menutup bottom sheet detail kegagalan tanpa mengubah status sinkronisasi item.
     */
    fun onDismissFailedItemSheet() {
        if (sheetInteractionState.value.retryingKey != null) return
        sheetInteractionState.update { it.copy(selectedKey = null) }
    }

    /**
     * Menjadwalkan ulang item `FAILED` khusus untuk kode error `RETRY_EXHAUSTED`
     * melalui mekanisme `resetFailedForRetry` dan [SyncTrigger] existing.
     */
    fun onRetryFailedItemClick() {
        val currentState = _uiState.value
        val item = currentState.selectedFailedItem ?: return
        if (!currentState.canRetryFailedItem) return
        if (item.status != SyncItemStatus.FAILED) return
        if (item.lastSyncError?.trim()?.uppercase() != SYNC_ERROR_RETRY_EXHAUSTED) return

        sheetInteractionState.update {
            it.copy(retryingKey = item.key, hasRetryError = false)
        }

        viewModelScope.launch {
            val initialSnapshot = withContext(dispatchers.io) { sessionRepository.readSessionSnapshot() }
            if (initialSnapshot.isTransitionInProgress ||
                initialSnapshot.hasCorruptedCredentials ||
                initialSnapshot.hasWorkRegionMismatch
            ) {
                sessionAccessFlow.value = SyncSessionAccess.UNAUTHENTICATED
                sheetInteractionState.update { it.copy(retryingKey = null) }
                return@launch
            }

            val gateResult = try {
                withContext(dispatchers.io) {
                    commitGate.withLock {
                        val currentSnapshot = sessionRepository.readSessionSnapshot()
                        if (currentSnapshot.isTransitionInProgress ||
                            currentSnapshot.hasCorruptedCredentials ||
                            currentSnapshot.hasWorkRegionMismatch ||
                            currentSnapshot.generation != initialSnapshot.generation
                        ) {
                            return@withLock RetryGateOutcome.SessionInvalid(SyncSessionAccess.UNAUTHENTICATED)
                        }
                        val sessionStatus = checkSessionUseCase()
                        val access = sessionStatus.toSyncSessionAccess()
                        if (sessionStatus !is SessionStatus.Active ||
                            currentSnapshot.userId != sessionStatus.user.userId
                        ) {
                            return@withLock RetryGateOutcome.SessionInvalid(access)
                        }
                        when (item.entityType) {
                            SyncEntityType.CHILD -> childRepository.resetFailedChildForRetry(item.entityId)
                            SyncEntityType.SCREENING -> screeningRepository.resetFailedScreeningForRetry(item.entityId)
                        }
                        RetryGateOutcome.ResetSucceeded
                    }
                }
            } catch (_: RuntimeException) {
                RetryGateOutcome.ResetFailed
            }

            when (gateResult) {
                is RetryGateOutcome.SessionInvalid -> {
                    sessionAccessFlow.value = gateResult.access
                    sheetInteractionState.update { it.copy(retryingKey = null) }
                }
                is RetryGateOutcome.ResetFailed -> {
                    sheetInteractionState.update { it.copy(retryingKey = null, hasRetryError = true) }
                }
                is RetryGateOutcome.ResetSucceeded -> {
                    sheetInteractionState.update {
                        it.copy(selectedKey = null, retryingKey = null, hasRetryError = false)
                    }
                    val postSnapshot = withContext(dispatchers.io) { sessionRepository.readSessionSnapshot() }
                    if (!postSnapshot.isTransitionInProgress &&
                        !postSnapshot.hasWorkRegionMismatch &&
                        postSnapshot.generation == initialSnapshot.generation
                    ) {
                        enqueueOneTimeSync()
                    }
                }
            }
        }
    }

    private fun enqueueOneTimeSync() {
        manualSyncState.value = ManualSyncState(isRequested = true, hasEnqueueError = false)
        scheduleManualSyncFallbackReset()
        try {
            syncTrigger.triggerOneTimeSync()
        } catch (_: RuntimeException) {
            manualSyncResetJob?.cancel()
            manualSyncState.value = ManualSyncState(isRequested = false, hasEnqueueError = true)
        }
    }

    private fun refreshLastPullSyncAt(clearEnqueueErrorIfAdvanced: Boolean) {
        viewModelScope.launch {
            val previousTimestamp = pullSyncAtFlow.value
            val timestamp = withContext(dispatchers.io) {
                runCatching { syncStatusObserver.getLastChildrenPullSyncAt() }.getOrNull()
            }
            pullSyncAtFlow.value = timestamp

            if (clearEnqueueErrorIfAdvanced &&
                manualSyncState.value.hasEnqueueError &&
                isStrictlyNewerTimestamp(candidate = timestamp, baseline = previousTimestamp)
            ) {
                manualSyncState.update { it.copy(hasEnqueueError = false) }
            }
        }
    }

    private fun isStrictlyNewerTimestamp(candidate: String?, baseline: String?): Boolean {
        val candidateInstant = parseInstantOrNull(candidate) ?: return false
        val baselineInstant = parseInstantOrNull(baseline) ?: return true
        return candidateInstant.isAfter(baselineInstant)
    }

    private fun observeSyncWorkTransitions() {
        viewModelScope.launch {
            syncStatusObserver.syncWorkState
                .catch { /* Abaikan kegagalan sementara stream status worker */ }
                .collect { workState ->
                    val finished = lastObservedWorkRunning && !workState.isRunning
                    val leftEnqueuedWithoutRunning =
                        lastObservedOneTimeEnqueued && !workState.isOneTimeEnqueued && !workState.isRunning
                    lastObservedWorkRunning = workState.isRunning
                    lastObservedOneTimeEnqueued = workState.isOneTimeEnqueued

                    if ((workState.isRunning || leftEnqueuedWithoutRunning) && manualSyncState.value.isRequested) {
                        clearManualSyncRequest()
                    }
                    if (finished) {
                        refreshLastPullSyncAt(clearEnqueueErrorIfAdvanced = true)
                    }
                }
        }
    }

    private fun observeSyncData() {
        observeSyncDataJob?.cancel()
        observeSyncDataJob = viewModelScope.launch {
            val queueAndSheetFlow = combine(
                childRepository.observeAllChildren(),
                screeningRepository.observeAllActiveScreenings(),
                sheetInteractionState,
            ) { children, screenings, sheetState ->
                Triple(children, screenings, sheetState)
            }

            val metaFlow = combine(
                pullSyncAtFlow,
                sessionAccessFlow,
            ) { pullSyncAt, sessionAccess ->
                pullSyncAt to sessionAccess
            }

            combine(
                queueAndSheetFlow,
                connectivityObserver.isOnline,
                syncStatusObserver.syncWorkState,
                manualSyncState,
                metaFlow,
            ) { (children, screenings, sheetState), isOnline, workState, manualState, (pullSyncAt, sessionAccess) ->
                buildUiState(
                    children = children,
                    screenings = screenings,
                    sheetState = sheetState,
                    isOnline = isOnline,
                    workState = workState,
                    manualState = manualState,
                    pullSyncAt = pullSyncAt,
                    sessionAccess = sessionAccess,
                )
            }
                .flowOn(dispatchers.io)
                .catch {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRetryingLoad = false,
                            errorMessage = "",
                        )
                    }
                }
                .collect { state ->
                    if (manualSyncState.value.isRequested && (!state.isOnline || state.syncingCount > 0)) {
                        clearManualSyncRequest()
                    }
                    // Bersihkan key terpilih jika item sudah tidak berada di daftar FAILED
                    val selectedKey = sheetInteractionState.value.selectedKey
                    if (selectedKey != null && state.selectedFailedItem == null) {
                        sheetInteractionState.update { it.copy(selectedKey = null) }
                    }
                    _uiState.value = state
                }
        }
    }

    private fun clearManualSyncRequest() {
        manualSyncResetJob?.cancel()
        manualSyncState.update { it.copy(isRequested = false) }
    }

    /**
     * Fallback hanya membersihkan status permintaan manual jika WorkManager tidak
     * pernah memasuki status ENQUEUED maupun RUNNING setelah batas waktu singkat.
     */
    private fun scheduleManualSyncFallbackReset() {
        manualSyncResetJob?.cancel()
        manualSyncResetJob = viewModelScope.launch {
            delay(MANUAL_SYNC_START_TIMEOUT_MS)
            if (!lastObservedWorkRunning && !lastObservedOneTimeEnqueued) {
                manualSyncState.update { it.copy(isRequested = false) }
            }
        }
    }

    private fun buildUiState(
        children: List<Child>,
        screenings: List<ActiveScreeningItem>,
        sheetState: SheetInteractionState,
        isOnline: Boolean,
        workState: SyncWorkState,
        manualState: ManualSyncState,
        pullSyncAt: String?,
        sessionAccess: SyncSessionAccess,
    ): SyncUiState {
        // Setiap baris profil anak dan skrining dihitung terpisah satu kali berdasarkan
        // status sinkronisasinya sendiri di tabel masing-masing (tidak ada duplikasi).
        val childQueueItems = children.mapNotNull { it.toQueueItemOrNull() }
        val screeningQueueItems = screenings.mapNotNull { it.toQueueItemOrNull() }
        val allQueueItems = childQueueItems + screeningQueueItems

        val conflictItems = allQueueItems
            .filter { it.status == SyncItemStatus.CONFLICT }
            .sortedByNewest()
        val failedItems = allQueueItems
            .filter { it.status == SyncItemStatus.FAILED }
            .sortedByNewest()
        val syncingItems = allQueueItems
            .filter { it.status == SyncItemStatus.SYNCING }
            .sortedByNewest()
        val pendingItems = allQueueItems
            .filter { it.status == SyncItemStatus.PENDING }
            .sortedByNewest()

        val isSyncing = isOnline && (
            workState.isRunning ||
                syncingItems.isNotEmpty() ||
                (manualState.isRequested && workState.isOneTimeEnqueued)
            )

        val lastSuccessfulSyncAt = resolveLatestTimestamp(
            childSyncedTimestamps = children.mapNotNull { it.syncedAt },
            screeningSyncedTimestamps = screenings.mapNotNull { it.screening.syncedAt },
            pullSyncAt = pullSyncAt,
        )

        val selectedFailedItem = sheetState.selectedKey?.let { key ->
            failedItems.firstOrNull { it.key == key }
        }

        return SyncUiState(
            isLoading = false,
            isRetryingLoad = false,
            hasLoadedData = true,
            isOnline = isOnline,
            isSyncing = isSyncing,
            sessionAccess = sessionAccess,
            pendingCount = pendingItems.size,
            syncingCount = syncingItems.size,
            failedCount = failedItems.size,
            conflictCount = conflictItems.size,
            conflictItems = conflictItems,
            failedItems = failedItems,
            syncingItems = syncingItems,
            pendingItems = pendingItems,
            lastSuccessfulSyncAt = lastSuccessfulSyncAt,
            errorMessage = null,
            hasEnqueueError = manualState.hasEnqueueError,
            hasRetryError = sheetState.hasRetryError,
            selectedFailedItem = selectedFailedItem,
            isRetryingFailedItem = sheetState.retryingKey != null,
        )
    }

    private fun Child.toQueueItemOrNull(): SyncQueueItem? {
        val status = syncStatus.toSyncItemStatusOrNull() ?: return null
        return SyncQueueItem(
            key = "CHILD_$childId",
            entityType = SyncEntityType.CHILD,
            entityId = childId,
            childName = name,
            timestampIso = updatedAt.ifBlank { createdAt.ifBlank { null } },
            status = status,
            lastSyncError = lastSyncError,
        )
    }

    private fun ActiveScreeningItem.toQueueItemOrNull(): SyncQueueItem? {
        val status = screening.syncStatus.toSyncItemStatusOrNull() ?: return null
        return SyncQueueItem(
            key = "SCREENING_${screening.screeningId}",
            entityType = SyncEntityType.SCREENING,
            entityId = screening.screeningId,
            childName = childName,
            timestampIso = screening.screenedAt.ifBlank { null },
            status = status,
            lastSyncError = screening.lastSyncError,
        )
    }

    private fun String.toSyncItemStatusOrNull(): SyncItemStatus? = when (uppercase()) {
        STATUS_PENDING -> SyncItemStatus.PENDING
        STATUS_SYNCING -> SyncItemStatus.SYNCING
        STATUS_FAILED -> SyncItemStatus.FAILED
        STATUS_CONFLICT -> SyncItemStatus.CONFLICT
        else -> null
    }

    private fun List<SyncQueueItem>.sortedByNewest(): List<SyncQueueItem> =
        sortedWith(
            compareByDescending<SyncQueueItem> { item ->
                parseInstantOrNull(item.timestampIso)
            }.thenByDescending { item ->
                item.timestampIso.orEmpty()
            },
        )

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
                parseInstantOrNull(raw)?.let { instant -> raw to instant }
            }
            .maxByOrNull { (_, instant) -> instant }
            ?.first
    }

    private fun parseInstantOrNull(isoUtc: String?): Instant? {
        if (isoUtc.isNullOrBlank()) return null
        return runCatching { Instant.parse(isoUtc.trim()) }.getOrNull()
    }

    private fun SessionStatus.toSyncSessionAccess(): SyncSessionAccess = when (this) {
        is SessionStatus.Active -> SyncSessionAccess.ACTIVE
        is SessionStatus.OfflineGracePeriod -> SyncSessionAccess.OFFLINE_GRACE_PERIOD
        SessionStatus.Expired -> SyncSessionAccess.EXPIRED
        SessionStatus.Unauthenticated -> SyncSessionAccess.UNAUTHENTICATED
    }

    private sealed class RetryGateOutcome {
        data class SessionInvalid(val access: SyncSessionAccess) : RetryGateOutcome()
        data object ResetFailed : RetryGateOutcome()
        data object ResetSucceeded : RetryGateOutcome()
    }

    private data class ManualSyncState(
        val isRequested: Boolean = false,
        val hasEnqueueError: Boolean = false,
    )

    private data class SheetInteractionState(
        val selectedKey: String? = null,
        val retryingKey: String? = null,
        val hasRetryError: Boolean = false,
    )
}
