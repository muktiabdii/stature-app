package com.stature.app.sync

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stature.app.data.local.dao.DaoFixtures
import com.stature.app.data.local.database.ForeignKeyCallback
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.PendingServerChangeEntity
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.repository.ChildRepositoryImpl
import com.stature.app.data.repository.ScreeningRepositoryImpl
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.repository.ResolveConflictResult
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetScreeningDetailUseCase
import com.stature.app.domain.usecase.ResolveChildConflictUseCase
import com.stature.app.feature.screening.detail.ScreeningDetailViewModel
import com.stature.app.session.FakeAdministrativeRegionRepository
import com.stature.app.session.FakeClock
import com.stature.app.session.FakeLocalUserRepository
import com.stature.app.session.FakeSessionRepository
import com.stature.app.session.FakeSyncTrigger
import com.stature.app.session.MainDispatcherRule
import com.stature.app.session.TEST_BASE_TIME
import com.stature.app.session.TEST_EXPIRES_AT
import com.stature.app.session.testDispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.concurrent.Executor

/**
 * Integration test in-memory Room (Robolectric) untuk membuktikan integritas data SQLite aktual
 * pada resolusi konflik OCC (`ResolveChildConflictUseCase`) dan retry manual skrining
 * (`ScreeningDetailViewModel` + `ScreeningRepositoryImpl`).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SyncSessionRoomIntegrityTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: StatureDatabase

    @Before
    fun openSyncRoomDb() {
        val directExecutor = Executor { command -> command.run() }
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            StatureDatabase::class.java,
        )
            .addCallback(ForeignKeyCallback())
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeSyncRoomDb() {
        db.close()
    }

    private suspend fun seedRegionsAndUser() {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village),
        )
        db.localUserDao().upsert(DaoFixtures.localUser)
    }

    private fun testLocalUserForRoom() = LocalUser(
        userId = DaoFixtures.localUser.userId,
        workRegionCode = DaoFixtures.localUser.workRegionCode,
        lastLoginAt = DaoFixtures.localUser.lastLoginAt,
        name = "Nakes Room",
        email = "nakes@example.id",
    )

    private fun conflictSnapshotEntity(childId: String, serverVersion: Long = 3L) =
        PendingServerChangeEntity(
            childId = childId,
            name = "Nama Server",
            dateOfBirth = "2023-06-15",
            gender = com.stature.app.data.local.entity.GenderEntity.MALE,
            address = "Jl. Server No. 99",
            recordStatus = com.stature.app.data.local.entity.RecordStatus.ACTIVE,
            serverUpdatedAt = "2025-01-02T10:00:00Z",
            receivedAt = "2025-01-02T10:05:00Z",
            serverVersion = serverVersion,
        )

    @Test
    fun `room conflict resolution rejects Expired and Unauthenticated leaving DB rows unchanged`() = runTest {
        seedRegionsAndUser()
        val initialChild = DaoFixtures.childEntity(
            childId = "child-occ-1",
            name = "Nama Lokal",
            syncStatus = SyncStatus.CONFLICT,
            pendingChangeId = "pci-original",
        ).copy(serverVersion = 2L, lastSyncError = "VERSION_CONFLICT")
        db.childDao().insert(initialChild)
        val initialSnapshot = conflictSnapshotEntity("child-occ-1", serverVersion = 3L)
        db.pendingServerChangeDao().upsert(initialSnapshot)

        val clock = FakeClock(TEST_EXPIRES_AT.plus(Duration.ofDays(8)))
        val sessionRepo = FakeSessionRepository(userId = DaoFixtures.localUser.userId)
        val localUserRepo = FakeLocalUserRepository(testLocalUserForRoom())
        val childRepo = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db)
        val useCase = ResolveChildConflictUseCase(
            childRepo,
            CheckSessionUseCase(sessionRepo, localUserRepo, clock),
            sessionRepo,
            com.stature.app.domain.session.NoOpSessionCommitGate,
        )

        // Expired
        assertEquals(ResolveConflictResult.UserNotAuthenticated, useCase.resolveUseServerData("child-occ-1"))
        assertEquals(ResolveConflictResult.UserNotAuthenticated, useCase.resolveReapplyLocalData("child-occ-1"))

        // Unauthenticated
        sessionRepo.token = null
        assertEquals(ResolveConflictResult.UserNotAuthenticated, useCase.resolveUseServerData("child-occ-1"))
        assertEquals(ResolveConflictResult.UserNotAuthenticated, useCase.resolveReapplyLocalData("child-occ-1"))

        assertEquals(initialChild, db.childDao().getById("child-occ-1"))
        assertEquals(initialSnapshot, db.pendingServerChangeDao().getByChildId("child-occ-1"))
    }

    @Test
    fun `room conflict resolution applies Option A in GracePeriod and Option B in Active atomically`() = runTest {
        seedRegionsAndUser()
        val childA = DaoFixtures.childEntity(
            childId = "child-occ-a",
            name = "Lokal A",
            syncStatus = SyncStatus.CONFLICT,
            pendingChangeId = "pci-a",
        ).copy(serverVersion = 2L, lastSyncError = "VERSION_CONFLICT")
        val childB = DaoFixtures.childEntity(
            childId = "child-occ-b",
            name = "Lokal B",
            syncStatus = SyncStatus.CONFLICT,
            pendingChangeId = "pci-b",
        ).copy(serverVersion = 2L, lastSyncError = "VERSION_CONFLICT")
        db.childDao().insert(childA)
        db.childDao().insert(childB)
        db.pendingServerChangeDao().upsert(conflictSnapshotEntity("child-occ-a", serverVersion = 4L))
        db.pendingServerChangeDao().upsert(conflictSnapshotEntity("child-occ-b", serverVersion = 6L))

        val clock = FakeClock(TEST_EXPIRES_AT.plus(Duration.ofDays(3))) // OfflineGracePeriod
        val sessionRepo = FakeSessionRepository(userId = DaoFixtures.localUser.userId)
        val localUserRepo = FakeLocalUserRepository(testLocalUserForRoom())
        val childRepo = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db)
        val useCase = ResolveChildConflictUseCase(
            childRepo,
            CheckSessionUseCase(sessionRepo, localUserRepo, clock),
            sessionRepo,
            com.stature.app.domain.session.NoOpSessionCommitGate,
        )

        assertEquals(ResolveConflictResult.Success, useCase.resolveUseServerData("child-occ-a"))
        val savedA = db.childDao().getById("child-occ-a")!!
        assertEquals("Nama Server", savedA.name)
        assertEquals(SyncStatus.SYNCED, savedA.syncStatus)
        assertEquals(4L, savedA.serverVersion)
        assertNull(savedA.pendingChangeId)
        assertNull(savedA.lastSyncError)
        assertNull(db.pendingServerChangeDao().getByChildId("child-occ-a"))

        // Switch to Active for Option B
        clock.current = TEST_BASE_TIME
        assertEquals(ResolveConflictResult.Success, useCase.resolveReapplyLocalData("child-occ-b"))
        val savedB = db.childDao().getById("child-occ-b")!!
        assertEquals("Lokal B", savedB.name)
        assertEquals(SyncStatus.PENDING, savedB.syncStatus)
        assertEquals(6L, savedB.serverVersion)
        assertNotNull(savedB.pendingChangeId)
        assertNotEquals("pci-b", savedB.pendingChangeId)
        assertNull(savedB.lastSyncError)
        assertNull(db.pendingServerChangeDao().getByChildId("child-occ-b"))
    }

    @Test
    fun `room screening retry rejects non-Active sessions keeping FAILED metadata intact`() = runTest {
        seedRegionsAndUser()
        val child = DaoFixtures.childEntity(childId = "child-001", syncStatus = SyncStatus.SYNCED)
        val failedScreening = DaoFixtures.screeningEntity(
            screeningId = "screen-failed-1",
            childId = "child-001",
            syncStatus = SyncStatus.FAILED,
        ).copy(syncAttemptCount = 5, lastSyncError = "RETRY_EXHAUSTED")
        db.childDao().insert(child)
        db.screeningDao().insert(failedScreening)

        val clock = FakeClock(TEST_EXPIRES_AT.plus(Duration.ofDays(2))) // OfflineGracePeriod
        val sessionRepo = FakeSessionRepository(userId = DaoFixtures.localUser.userId)
        val localUserRepo = FakeLocalUserRepository(testLocalUserForRoom())
        val childRepo = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db)
        val screeningRepo = ScreeningRepositoryImpl(db.screeningDao())
        val syncTrigger = FakeSyncTrigger()

        val vm = ScreeningDetailViewModel(
            getScreeningDetailUseCase = GetScreeningDetailUseCase(screeningRepo),
            getChildDetailUseCase = GetChildDetailUseCase(childRepo),
            administrativeRegionRepository = FakeAdministrativeRegionRepository(),
            screeningRepository = screeningRepo,
            connectivityObserver = FakeConnectivityObserver(true),
            syncTrigger = syncTrigger,
            checkSessionUseCase = CheckSessionUseCase(sessionRepo, localUserRepo, clock),
            sessionRepository = sessionRepo,
            commitGate = com.stature.app.domain.session.NoOpSessionCommitGate,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
            savedStateHandle = SavedStateHandle(mapOf("screeningId" to "screen-failed-1")),
        )
        try {
            advanceUntilIdle()
            vm.onRetrySyncClick()
            advanceUntilIdle()
            assertEquals(failedScreening, db.screeningDao().getById("screen-failed-1"))
            assertEquals(0, syncTrigger.triggerCount)

            clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
            vm.refreshSessionStatus()
            advanceUntilIdle()
            vm.onRetrySyncClick()
            advanceUntilIdle()
            assertEquals(failedScreening, db.screeningDao().getById("screen-failed-1"))
            assertEquals(0, syncTrigger.triggerCount)

            // Recover to Active -> reset succeeds in real Room DB
            sessionRepo.token = null
            vm.refreshSessionStatus()
            advanceUntilIdle()
            vm.onRetrySyncClick()
            advanceUntilIdle()
            assertEquals(failedScreening, db.screeningDao().getById("screen-failed-1"))
            assertEquals(0, syncTrigger.triggerCount)

            sessionRepo.token = "valid-again"
            clock.current = TEST_BASE_TIME
            vm.refreshSessionStatus()
            advanceUntilIdle()
            assertEquals("FAILED", vm.uiState.value.syncStatusRaw)
            assertEquals("RETRY_EXHAUSTED", vm.uiState.value.lastSyncError)
            assertTrue(vm.uiState.value.canAccessSyncApi)
            vm.onRetrySyncClick()
            advanceUntilIdle()
            val afterRetry = db.screeningDao().getById("screen-failed-1")!!
            assertEquals(SyncStatus.PENDING, afterRetry.syncStatus)
            assertEquals(0, afterRetry.syncAttemptCount)
            assertNull(afterRetry.lastSyncError)
            assertEquals(1, syncTrigger.triggerCount)
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
