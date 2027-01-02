package com.stature.app.sync

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.stature.app.domain.repository.ResolveConflictResult
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetScreeningDetailUseCase
import com.stature.app.domain.usecase.ResolveChildConflictUseCase
import com.stature.app.feature.home.HomeSessionMode
import com.stature.app.feature.home.HomeViewModel
import com.stature.app.feature.screening.detail.ScreeningDetailViewModel
import com.stature.app.feature.sync.SyncItemStatus
import com.stature.app.feature.sync.SyncSessionAccess
import com.stature.app.feature.sync.SyncViewModel
import com.stature.app.feature.sync.conflict.ConflictContentState
import com.stature.app.feature.sync.conflict.ConflictResolutionError
import com.stature.app.feature.sync.conflict.ConflictResolutionOption
import com.stature.app.feature.sync.conflict.ConflictResolutionViewModel
import com.stature.app.session.FakeAdministrativeRegionRepository
import com.stature.app.session.FakeClock
import com.stature.app.session.FakeLocalUserRepository
import com.stature.app.session.FakeSessionRepository
import com.stature.app.session.FakeSyncTrigger
import com.stature.app.session.MainDispatcherRule
import com.stature.app.session.TEST_BASE_TIME
import com.stature.app.session.TEST_EXPIRES_AT
import com.stature.app.session.testChild
import com.stature.app.session.testDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Duration

/**
 * Automated regression test untuk TC-7.1B-11 serta open findings validasi sesi:
 * - OF-01: HomeViewModel Unauthenticated
 * - OF-02: Resolusi konflik OCC (ResolveChildConflictUseCase & ConflictResolutionViewModel)
 * - OF-03: Retry manual & manual sync (SyncViewModel, ScreeningDetailViewModel, HomeViewModel)
 *
 * Menggunakan fake repository yang dapat dikontrol (BUKAN database Room aktual).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SyncErrorAndSessionRegressionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createSyncViewModel(
        childRepo: ControllableChildRepository,
        screeningRepo: ControllableScreeningRepository,
        sessionRepo: FakeSessionRepository = FakeSessionRepository(),
        localUserRepo: FakeLocalUserRepository = FakeLocalUserRepository(),
        sessionClock: FakeClock = FakeClock(TEST_BASE_TIME),
        connectivity: FakeConnectivityObserver = FakeConnectivityObserver(true),
        syncStatus: FakeSyncStatusObserver = FakeSyncStatusObserver(),
        syncTrigger: FakeSyncTrigger = FakeSyncTrigger(),
    ): SyncViewModel = SyncViewModel(
        childRepository = childRepo,
        screeningRepository = screeningRepo,
        syncTrigger = syncTrigger,
        connectivityObserver = connectivity,
        syncStatusObserver = syncStatus,
        checkSessionUseCase = CheckSessionUseCase(sessionRepo, localUserRepo, sessionClock),
        sessionRepository = sessionRepo,
        commitGate = com.stature.app.domain.session.NoOpSessionCommitGate,
        dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
    )

    private fun createHomeViewModel(
        childRepo: ControllableChildRepository,
        screeningRepo: ControllableScreeningRepository,
        sessionRepo: FakeSessionRepository = FakeSessionRepository(),
        localUserRepo: FakeLocalUserRepository = FakeLocalUserRepository(),
        sessionClock: FakeClock = FakeClock(TEST_BASE_TIME),
        connectivity: FakeConnectivityObserver = FakeConnectivityObserver(true),
        syncStatus: FakeSyncStatusObserver = FakeSyncStatusObserver(),
        syncTrigger: FakeSyncTrigger = FakeSyncTrigger(),
    ): HomeViewModel = HomeViewModel(
        localUserRepository = localUserRepo,
        administrativeRegionRepository = FakeAdministrativeRegionRepository(),
        childRepository = childRepo,
        screeningRepository = screeningRepo,
        sessionRepository = sessionRepo,
        checkSessionUseCase = CheckSessionUseCase(sessionRepo, localUserRepo, sessionClock),
        connectivityObserver = connectivity,
        syncStatusObserver = syncStatus,
        syncTrigger = syncTrigger,
        clock = FakeClock(TEST_BASE_TIME),
        sessionClock = sessionClock,
        dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
    )

    private fun createScreeningDetailViewModel(
        screeningId: String,
        childRepo: ControllableChildRepository,
        screeningRepo: ControllableScreeningRepository,
        sessionRepo: FakeSessionRepository = FakeSessionRepository(),
        localUserRepo: FakeLocalUserRepository = FakeLocalUserRepository(),
        sessionClock: FakeClock = FakeClock(TEST_BASE_TIME),
        connectivity: FakeConnectivityObserver = FakeConnectivityObserver(true),
        syncTrigger: FakeSyncTrigger = FakeSyncTrigger(),
    ): ScreeningDetailViewModel = ScreeningDetailViewModel(
        getScreeningDetailUseCase = GetScreeningDetailUseCase(screeningRepo),
        getChildDetailUseCase = GetChildDetailUseCase(childRepo),
        administrativeRegionRepository = FakeAdministrativeRegionRepository(),
        screeningRepository = screeningRepo,
        connectivityObserver = connectivity,
        syncTrigger = syncTrigger,
        checkSessionUseCase = CheckSessionUseCase(sessionRepo, localUserRepo, sessionClock),
        sessionRepository = sessionRepo,
        commitGate = com.stature.app.domain.session.NoOpSessionCommitGate,
        dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        savedStateHandle = SavedStateHandle(mapOf("screeningId" to screeningId)),
    )

    // =========================================================================
    // Tugas A — TC-7.1B-11: SyncViewModel & SyncUiState
    // =========================================================================

    @Test
    fun `TC11 normal load with empty queue sets hasLoadedData and isAllSynced true`() = runTest {
        val childRepo = ControllableChildRepository()
        val screeningRepo = ControllableScreeningRepository()
        val vm = createSyncViewModel(childRepo, screeningRepo)
        try {
            advanceUntilIdle()
            val state = vm.uiState.value
            assertFalse(state.isLoading)
            assertTrue(state.hasLoadedData)
            assertNull(state.errorMessage)
            assertTrue(state.isAllSynced)
            assertFalse(state.hasInitialLoadError)
            assertFalse(state.hasStaleDataError)
            assertEquals(0, state.pendingCount)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `TC11 normal load with populated queue aggregates statuses correctly`() = runTest {
        val childRepo = ControllableChildRepository(
            listOf(
                conflictChild(),
                failedChild(),
                testChild(childId = "child-synced-1"),
            ),
        )
        val screeningRepo = ControllableScreeningRepository(
            listOf(
                screeningWithStatus(screeningId = "scr-pending", syncStatus = "PENDING"),
                screeningWithStatus(screeningId = "scr-syncing", syncStatus = "SYNCING"),
            ),
        )
        val vm = createSyncViewModel(childRepo, screeningRepo)
        try {
            advanceUntilIdle()
            val state = vm.uiState.value
            assertTrue(state.hasLoadedData)
            assertFalse(state.isAllSynced)
            assertEquals(1, state.conflictCount)
            assertEquals(1, state.failedCount)
            assertEquals(1, state.syncingCount)
            assertEquals(1, state.pendingCount)
            assertTrue(state.isSyncing)
            assertFalse(state.canTriggerManualSync)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `TC11 initial load error sets hasInitialLoadError and never reports isAllSynced`() = runTest {
        val childRepo = ControllableChildRepository().apply { throwOnObserve = true }
        val screeningRepo = ControllableScreeningRepository()
        val syncTrigger = FakeSyncTrigger()
        val vm = createSyncViewModel(childRepo, screeningRepo, syncTrigger = syncTrigger)
        try {
            advanceUntilIdle()
            val state = vm.uiState.value
            assertFalse(state.isLoading)
            assertFalse(state.hasLoadedData)
            assertNotNull(state.errorMessage)
            assertTrue(state.hasInitialLoadError)
            assertFalse(state.hasStaleDataError)
            assertFalse(state.isAllSynced)
            assertFalse(state.canTriggerManualSync)
            assertFalse(state.canRetryFailedItem)
            assertEquals(0, syncTrigger.triggerCount)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `TC11 error after data loaded preserves stale data and disables sync and retry actions`() = runTest {
        val pendingScreening = screeningWithStatus(screeningId = "scr-p", syncStatus = "PENDING")
        val retryableChild = failedChild(childId = "child-f", lastSyncError = "RETRY_EXHAUSTED")
        val childRepo = ControllableChildRepository(listOf(retryableChild))
        val screeningRepo = ControllableScreeningRepository(listOf(pendingScreening))
        val syncTrigger = FakeSyncTrigger()
        val vm = createSyncViewModel(childRepo, screeningRepo, syncTrigger = syncTrigger)
        try {
            advanceUntilIdle()
            assertTrue(vm.uiState.value.hasLoadedData)
            assertTrue(vm.uiState.value.canTriggerManualSync)

            // Trigger exception after prior data is already available
            childRepo.throwOnNextEmission = true
            childRepo.emitChildren(listOf(retryableChild, testChild(childId = "child-new")))
            advanceUntilIdle()

            val staleState = vm.uiState.value
            assertTrue(staleState.hasLoadedData)
            assertTrue(staleState.hasStaleDataError)
            assertFalse(staleState.hasInitialLoadError)
            assertFalse(staleState.isAllSynced)
            assertEquals(1, staleState.failedCount)
            assertEquals(1, staleState.pendingCount)
            assertFalse(staleState.canTriggerManualSync)
            assertFalse(staleState.canRetryFailedItem)

            // Attempt actions while stale — must be blocked with zero side effects
            val failedItem = staleState.failedItems.first()
            vm.onManualSyncClick()
            vm.onFailedItemClick(failedItem)
            vm.onRetryFailedItemClick()
            advanceUntilIdle()

            assertEquals(0, childRepo.resetFailedCallCount)
            assertEquals(0, syncTrigger.triggerCount)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `TC11 retry load fails again then recovers on same ViewModel without SyncTrigger or mutations`() = runTest {
        val pendingChild = failedChild(childId = "child-r", lastSyncError = "RETRY_EXHAUSTED")
        val childRepo = ControllableChildRepository(listOf(pendingChild)).apply {
            throwOnObserve = true
        }
        val screeningRepo = ControllableScreeningRepository(
            listOf(screeningWithStatus(screeningId = "scr-p", syncStatus = "PENDING")),
        )
        val syncTrigger = FakeSyncTrigger()
        val vm = createSyncViewModel(childRepo, screeningRepo, syncTrigger = syncTrigger)
        try {
            advanceUntilIdle()
            assertTrue(vm.uiState.value.hasInitialLoadError)

            // Retry #1 still fails
            vm.onRetryLoadClick()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.hasInitialLoadError)
            assertFalse(vm.uiState.value.isLoading)
            assertFalse(vm.uiState.value.isRetryingLoad)
            assertFalse(vm.uiState.value.isAllSynced)

            // Retry #2 succeeds on same ViewModel instance
            childRepo.throwOnObserve = false
            vm.onRetryLoadClick()
            advanceUntilIdle()

            val recovered = vm.uiState.value
            assertTrue(recovered.hasLoadedData)
            assertNull(recovered.errorMessage)
            assertFalse(recovered.hasInitialLoadError)
            assertFalse(recovered.hasStaleDataError)
            assertEquals(1, recovered.failedCount)
            assertEquals(1, recovered.pendingCount)
            assertTrue(recovered.canTriggerManualSync)

            // Reload must never call SyncTrigger or mutate repositories
            assertEquals(0, syncTrigger.triggerCount)
            assertEquals(0, childRepo.resetFailedCallCount)
            assertEquals(0, childRepo.createCallCount)
            assertEquals(0, childRepo.editCallCount)
            assertEquals(0, screeningRepo.resetFailedCallCount)
            assertEquals(0, screeningRepo.createCallCount)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `TC11 repeated retries keep exactly one active collector without leak`() = runTest {
        val childRepo = ControllableChildRepository()
        val screeningRepo = ControllableScreeningRepository()
        val vm = createSyncViewModel(childRepo, screeningRepo)
        try {
            advanceUntilIdle()
            assertEquals(1, childRepo.activeCollectors)
            assertEquals(1, screeningRepo.activeCollectors)

            repeat(5) {
                vm.onRetryLoadClick()
                advanceUntilIdle()
                assertEquals(1, childRepo.activeCollectors)
                assertEquals(1, screeningRepo.activeCollectors)
            }
            assertEquals(6, childRepo.totalSubscriptions)
            assertEquals(6, screeningRepo.totalSubscriptions)
        } finally {
            vm.viewModelScope.cancel()
        }
        assertEquals(0, childRepo.activeCollectors)
        assertEquals(0, screeningRepo.activeCollectors)
    }

    // =========================================================================
    // Tugas B — OF-01: HomeViewModel Unauthenticated & Session Matrix
    // =========================================================================

    @Test
    fun `OF01 HomeViewModel enforces session matrix for screening and manual sync`() = runTest {
        val clock = FakeClock(TEST_BASE_TIME)
        val sessionRepo = FakeSessionRepository()
        val localUserRepo = FakeLocalUserRepository()
        val childRepo = ControllableChildRepository()
        val screeningRepo = ControllableScreeningRepository(
            listOf(screeningWithStatus(screeningId = "scr-p", syncStatus = "PENDING")),
        )
        val syncTrigger = FakeSyncTrigger()
        val vm = createHomeViewModel(childRepo, screeningRepo, sessionRepo, localUserRepo, clock, syncTrigger = syncTrigger)
        try {
            // Active: screening & manual sync allowed
            advanceUntilIdle()
            assertEquals(HomeSessionMode.ACTIVE, vm.uiState.value.sessionMode)
            assertTrue(vm.uiState.value.canStartScreening)
            assertTrue(vm.uiState.value.canSendNow)

            // OfflineGracePeriod: screening allowed, manual sync blocked
            clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(2))
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertEquals(HomeSessionMode.OFFLINE_GRACE_PERIOD, vm.uiState.value.sessionMode)
            assertTrue(vm.uiState.value.canStartScreening)
            assertFalse(vm.uiState.value.canSendNow)
            vm.onManualSyncClick()
            advanceUntilIdle()
            assertEquals(0, syncTrigger.triggerCount)

            // Expired: screening & manual sync blocked
            clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertEquals(HomeSessionMode.EXPIRED, vm.uiState.value.sessionMode)
            assertFalse(vm.uiState.value.canStartScreening)
            assertFalse(vm.uiState.value.canSendNow)
            vm.onManualSyncClick()
            advanceUntilIdle()
            assertEquals(0, syncTrigger.triggerCount)

            // Unauthenticated: mapped to UNAUTHENTICATED (NOT ACTIVE) and blocks both
            sessionRepo.token = null
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertEquals(HomeSessionMode.UNAUTHENTICATED, vm.uiState.value.sessionMode)
            assertNotEquals(HomeSessionMode.ACTIVE, vm.uiState.value.sessionMode)
            assertFalse(vm.uiState.value.canStartScreening)
            assertFalse(vm.uiState.value.canSendNow)
            vm.onManualSyncClick()
            advanceUntilIdle()
            assertEquals(0, syncTrigger.triggerCount)

            // Recovery to Active restores both
            sessionRepo.token = "valid-token-again"
            sessionRepo.expiresAt = clock.current.plusSeconds(3600).toString()
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertEquals(HomeSessionMode.ACTIVE, vm.uiState.value.sessionMode)
            assertTrue(vm.uiState.value.canStartScreening)
            assertTrue(vm.uiState.value.canSendNow)
            vm.onManualSyncClick()
            advanceUntilIdle()
            assertEquals(1, syncTrigger.triggerCount)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `OF01 HomeViewModel revalidates session before manual sync on cross-expiry`() = runTest {
        val clock = FakeClock(TEST_BASE_TIME)
        val sessionRepo = FakeSessionRepository()
        val childRepo = ControllableChildRepository()
        val screeningRepo = ControllableScreeningRepository(
            listOf(screeningWithStatus(screeningId = "scr-p", syncStatus = "PENDING")),
        )
        val syncTrigger = FakeSyncTrigger()
        val vm = createHomeViewModel(childRepo, screeningRepo, sessionRepo, sessionClock = clock, syncTrigger = syncTrigger)
        try {
            advanceUntilIdle()
            assertTrue(vm.uiState.value.canSendNow)

            // Expire session without refreshing UI state first
            clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
            vm.onManualSyncClick()
            advanceUntilIdle()
            assertEquals(0, syncTrigger.triggerCount)
            assertEquals(HomeSessionMode.EXPIRED, vm.uiState.value.sessionMode)

            // Recover, then drop token without refreshing UI state first
            sessionRepo.expiresAt = clock.current.plusSeconds(3600).toString()
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.canSendNow)

            sessionRepo.token = null
            vm.onManualSyncClick()
            advanceUntilIdle()
            assertEquals(0, syncTrigger.triggerCount)
            assertEquals(HomeSessionMode.UNAUTHENTICATED, vm.uiState.value.sessionMode)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    // =========================================================================
    // Tugas C — OF-02: OCC Conflict Resolution
    // =========================================================================

    @Test
    fun `OF02 ResolveChildConflictUseCase enforces session policy across all statuses`() = runTest {
        val clock = FakeClock(TEST_BASE_TIME)
        val sessionRepo = FakeSessionRepository()
        val localUserRepo = FakeLocalUserRepository()
        val checkSession = CheckSessionUseCase(sessionRepo, localUserRepo, clock)

        // 1. Expired & Unauthenticated must reject BOTH options without repository mutation
        val child = conflictChild()
        val snap = conflictSnapshot()
        val pendingRepo = ControllablePendingServerChangeRepository(listOf(snap))
        val childRepo = ControllableChildRepository(listOf(child), pendingRepo)
        val useCase = ResolveChildConflictUseCase(
            childRepo,
            checkSession,
            sessionRepo,
            com.stature.app.domain.session.NoOpSessionCommitGate,
        )

        val beforeChild = childRepo.snapshot
        val beforeSnapshot = pendingRepo.snapshot

        clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
        assertEquals(ResolveConflictResult.UserNotAuthenticated, useCase.resolveUseServerData(child.childId))
        assertEquals(ResolveConflictResult.UserNotAuthenticated, useCase.resolveReapplyLocalData(child.childId))

        sessionRepo.token = null
        assertEquals(ResolveConflictResult.UserNotAuthenticated, useCase.resolveUseServerData(child.childId))
        assertEquals(ResolveConflictResult.UserNotAuthenticated, useCase.resolveReapplyLocalData(child.childId))

        assertEquals(0, childRepo.resolveUseServerCallCount)
        assertEquals(0, childRepo.resolveReapplyLocalCallCount)
        assertEquals(beforeChild, childRepo.snapshot)
        assertEquals(beforeSnapshot, pendingRepo.snapshot)

        // 2. OfflineGracePeriod allows Option A (local-only transaction)
        sessionRepo.token = "grace-token"
        clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(2))
        assertEquals(ResolveConflictResult.Success, useCase.resolveUseServerData(child.childId))
        assertEquals(1, childRepo.resolveUseServerCallCount)
        val afterOptionA = childRepo.getChildById(child.childId)!!
        assertEquals("SYNCED", afterOptionA.syncStatus)
        assertEquals(snap.name, afterOptionA.name)
        assertEquals(snap.serverVersion, afterOptionA.serverVersion)
        assertNull(afterOptionA.pendingChangeId)
        assertNull(pendingRepo.getPendingChangeByChildId(child.childId))

        // 3. Active allows Option B (local-only transaction preserving local edits & bumping base_version)
        val childB = conflictChild(childId = "child-conflict-2", name = "Lokal Tetap")
        val snapB = conflictSnapshot(childId = "child-conflict-2", serverVersion = 5L)
        val pendingRepoB = ControllablePendingServerChangeRepository(listOf(snapB))
        val childRepoB = ControllableChildRepository(listOf(childB), pendingRepoB)
        val useCaseB = ResolveChildConflictUseCase(
            childRepoB,
            checkSession,
            sessionRepo,
            com.stature.app.domain.session.NoOpSessionCommitGate,
        )

        clock.current = TEST_BASE_TIME
        assertEquals(ResolveConflictResult.Success, useCaseB.resolveReapplyLocalData(childB.childId))
        assertEquals(1, childRepoB.resolveReapplyLocalCallCount)
        val afterOptionB = childRepoB.getChildById(childB.childId)!!
        assertEquals("PENDING", afterOptionB.syncStatus)
        assertEquals("Lokal Tetap", afterOptionB.name)
        assertEquals(5L, afterOptionB.serverVersion)
        assertNotNull(afterOptionB.pendingChangeId)
        assertNotEquals(childB.pendingChangeId, afterOptionB.pendingChangeId)
        assertNull(pendingRepoB.getPendingChangeByChildId(childB.childId))
    }

    @Test
    fun `OF02 ConflictResolutionViewModel revalidates on confirm and keeps detail readable`() = runTest {
        val clock = FakeClock(TEST_BASE_TIME)
        val sessionRepo = FakeSessionRepository()
        val localUserRepo = FakeLocalUserRepository()
        val child = conflictChild()
        val snap = conflictSnapshot()
        val pendingRepo = ControllablePendingServerChangeRepository(listOf(snap))
        val childRepo = ControllableChildRepository(listOf(child), pendingRepo)
        val checkSession = CheckSessionUseCase(sessionRepo, localUserRepo, clock)
        val useCase = ResolveChildConflictUseCase(
            childRepo,
            checkSession,
            sessionRepo,
            com.stature.app.domain.session.NoOpSessionCommitGate,
        )

        val vm = ConflictResolutionViewModel(
            childRepository = childRepo,
            pendingServerChangeRepository = pendingRepo,
            resolveChildConflictUseCase = useCase,
            checkSessionUseCase = checkSession,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
            savedStateHandle = SavedStateHandle(mapOf("childId" to child.childId)),
        )
        try {
            advanceUntilIdle()
            assertTrue(vm.uiState.value.contentState is ConflictContentState.Ready)
            assertFalse(vm.uiState.value.isSessionBlocked)

            // Open confirmation dialog while Active
            vm.onOptionSelected(ConflictResolutionOption.KEEP_LOCAL)
            assertEquals(ConflictResolutionOption.KEEP_LOCAL, vm.uiState.value.pendingConfirmation)

            // Cross-expiry happens before Confirm is pressed
            clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
            vm.onConfirmResolution()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertTrue(state.isSessionBlocked)
            assertNull(state.pendingConfirmation)
            assertEquals(ConflictResolutionError.SessionInvalid, state.resolutionError)
            assertTrue(state.contentState is ConflictContentState.Ready) // Detail stays readable
            assertEquals(0, childRepo.resolveReapplyLocalCallCount)
            assertEquals(listOf(child), childRepo.snapshot)
            assertEquals(mapOf(child.childId to snap), pendingRepo.snapshot)

            // Unauthenticated state flagged explicitly
            sessionRepo.token = null
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.isSessionBlocked)
            assertTrue(vm.uiState.value.isSessionUnauthenticated)
            assertTrue(vm.uiState.value.contentState is ConflictContentState.Ready)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    // =========================================================================
    // Tugas D — OF-03: Manual Retry & Manual Sync
    // =========================================================================

    @Test
    fun `OF03 SyncViewModel enforces RETRY_EXHAUSTED rule and Active-only session policy`() = runTest {
        val clock = FakeClock(TEST_BASE_TIME)
        val sessionRepo = FakeSessionRepository()
        val retryableChild = failedChild(childId = "c-retry", lastSyncError = "RETRY_EXHAUSTED", attemptCount = 5)
        val permanentChild = failedChild(childId = "c-perm", lastSyncError = "FORBIDDEN_REGION", attemptCount = 1)
        val childRepo = ControllableChildRepository(listOf(retryableChild, permanentChild))
        val screeningRepo = ControllableScreeningRepository(
            listOf(screeningWithStatus(screeningId = "scr-p", syncStatus = "PENDING")),
        )
        val syncTrigger = FakeSyncTrigger()
        val vm = createSyncViewModel(childRepo, screeningRepo, sessionRepo, sessionClock = clock, syncTrigger = syncTrigger)
        try {
            advanceUntilIdle()

            // Permanent FAILED cannot be retried even when Active
            val permItem = vm.uiState.value.failedItems.first { it.entityId == "c-perm" }
            vm.onFailedItemClick(permItem)
            vm.onRetryFailedItemClick()
            advanceUntilIdle()
            assertEquals(0, childRepo.resetFailedCallCount)
            assertEquals(0, syncTrigger.triggerCount)

            // Cross-expiry to OfflineGracePeriod blocks retry & manual sync without mutation
            val retryItem = vm.uiState.value.failedItems.first { it.entityId == "c-retry" }
            vm.onFailedItemClick(retryItem)
            clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(2))
            vm.onRetryFailedItemClick()
            advanceUntilIdle()
            assertEquals(SyncSessionAccess.OFFLINE_GRACE_PERIOD, vm.uiState.value.sessionAccess)
            assertFalse(vm.uiState.value.canTriggerManualSync)
            assertFalse(vm.uiState.value.canRetryFailedItem)
            assertEquals(0, childRepo.resetFailedCallCount)
            assertEquals(0, syncTrigger.triggerCount)
            assertEquals("FAILED", childRepo.getChildById("c-retry")?.syncStatus)
            assertEquals(5, childRepo.getChildById("c-retry")?.syncAttemptCount)
            assertEquals("RETRY_EXHAUSTED", childRepo.getChildById("c-retry")?.lastSyncError)

            // Expired & Unauthenticated also block retry and manual sync
            clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertEquals(SyncSessionAccess.EXPIRED, vm.uiState.value.sessionAccess)
            vm.onRetryFailedItemClick()
            vm.onManualSyncClick()
            advanceUntilIdle()
            assertEquals(0, childRepo.resetFailedCallCount)
            assertEquals(0, syncTrigger.triggerCount)

            sessionRepo.token = null
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertEquals(SyncSessionAccess.UNAUTHENTICATED, vm.uiState.value.sessionAccess)
            vm.onRetryFailedItemClick()
            vm.onManualSyncClick()
            advanceUntilIdle()
            assertEquals(0, childRepo.resetFailedCallCount)
            assertEquals(0, syncTrigger.triggerCount)

            // Recovery to Active restores retry for RETRY_EXHAUSTED
            sessionRepo.token = "valid-again"
            sessionRepo.expiresAt = clock.current.plusSeconds(3600).toString()
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.canRetryFailedItem)
            assertEquals(SyncItemStatus.FAILED, vm.uiState.value.selectedFailedItem?.status)

            vm.onRetryFailedItemClick()
            advanceUntilIdle()
            assertEquals(1, childRepo.resetFailedCallCount)
            assertEquals(1, syncTrigger.triggerCount)
            assertEquals("PENDING", childRepo.getChildById("c-retry")?.syncStatus)
            assertEquals(0, childRepo.getChildById("c-retry")?.syncAttemptCount)
            assertNull(childRepo.getChildById("c-retry")?.lastSyncError)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `OF03 ScreeningDetailViewModel enforces Active-only retry with cross-expiry and recovery`() = runTest {
        val clock = FakeClock(TEST_BASE_TIME)
        val sessionRepo = FakeSessionRepository()
        val failedScreening = screeningWithStatus(
            screeningId = "scr-retry",
            childId = "child-1",
            syncStatus = "FAILED",
            lastSyncError = "RETRY_EXHAUSTED",
            attemptCount = 5,
        )
        val childRepo = ControllableChildRepository(listOf(testChild(childId = "child-1")))
        val screeningRepo = ControllableScreeningRepository(listOf(failedScreening))
        val syncTrigger = FakeSyncTrigger()
        val vm = createScreeningDetailViewModel(
            screeningId = "scr-retry",
            childRepo = childRepo,
            screeningRepo = screeningRepo,
            sessionRepo = sessionRepo,
            sessionClock = clock,
            syncTrigger = syncTrigger,
        )
        try {
            advanceUntilIdle()
            assertTrue(vm.uiState.value.canAccessSyncApi)

            // Cross-expiry to OfflineGracePeriod right before click
            clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(1))
            vm.onRetrySyncClick()
            advanceUntilIdle()
            assertFalse(vm.uiState.value.canAccessSyncApi)
            assertEquals(0, screeningRepo.resetFailedCallCount)
            assertEquals(0, syncTrigger.triggerCount)
            val afterGrace = screeningRepo.getScreeningById("scr-retry")!!
            assertEquals("FAILED", afterGrace.syncStatus)
            assertEquals(5, afterGrace.syncAttemptCount)
            assertEquals("RETRY_EXHAUSTED", afterGrace.lastSyncError)

            // Expired & Unauthenticated stay blocked
            clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.isSessionBlocked)
            vm.onRetrySyncClick()
            advanceUntilIdle()
            assertEquals(0, screeningRepo.resetFailedCallCount)
            assertEquals(0, syncTrigger.triggerCount)

            sessionRepo.token = null
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.isSessionUnauthenticated)
            vm.onRetrySyncClick()
            advanceUntilIdle()
            assertEquals(0, screeningRepo.resetFailedCallCount)
            assertEquals(0, syncTrigger.triggerCount)

            // Recovery to Active allows retry and transitions FAILED -> PENDING
            sessionRepo.token = "restored-token"
            sessionRepo.expiresAt = clock.current.plusSeconds(3600).toString()
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.canAccessSyncApi)
            vm.onRetrySyncClick()
            advanceUntilIdle()
            assertEquals(1, screeningRepo.resetFailedCallCount)
            assertEquals(1, syncTrigger.triggerCount)
            val afterRetry = screeningRepo.getScreeningById("scr-retry")!!
            assertEquals("PENDING", afterRetry.syncStatus)
            assertEquals(0, afterRetry.syncAttemptCount)
            assertNull(afterRetry.lastSyncError)
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
