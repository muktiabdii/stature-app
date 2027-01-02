package com.stature.app.session

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.DaoFixtures
import com.stature.app.data.local.database.ForeignKeyCallback
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.LocalUserEntity
import com.stature.app.data.local.entity.RegionLevel
import com.stature.app.data.local.entity.SyncStateEntity
import com.stature.app.data.remote.api.AuthApiService
import com.stature.app.data.remote.api.RegionApiService
import com.stature.app.data.remote.dto.LoginRequestDto
import com.stature.app.data.remote.dto.RegionDataDto
import com.stature.app.data.remote.dto.RegionDto
import com.stature.app.data.remote.dto.RegionResponseDto
import com.stature.app.data.remote.interceptor.SessionRequestTag
import com.stature.app.data.repository.AdministrativeRegionRepositoryImpl
import com.stature.app.data.repository.LocalUserRepositoryImpl
import com.stature.app.data.repository.SessionRepositoryImpl
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.repository.UserPreferencesRepository
import com.stature.app.domain.usecase.CheckOperationalSyncPrerequisiteUseCase
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetPrivacyConsentUseCase
import com.stature.app.domain.usecase.OperationalSyncPrerequisiteResult
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import com.stature.app.feature.auth.region.RegionSetupErrorKind
import com.stature.app.feature.auth.region.RegionSetupStatus
import com.stature.app.feature.auth.region.RegionSetupViewModel
import com.stature.app.navigation.AppEntryViewModel
import com.stature.app.navigation.AppStartupState
import com.stature.app.data.local.dao.SyncStateDao
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.domain.session.SessionCommitGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.util.concurrent.Executor

/**
 * Deterministic automated regression tests untuk OF22:
 * - Cursor scoping `ADMINISTRATIVE_REGIONS` berdasarkan validitas wilayah kerja akun aktif
 * - Pencegahan false `RegionSetupStatus.Success` & penghapusan fallback `"Kel. [code]"`
 * - Keselarasan validitas antara `RegionSetupViewModel` dan `CheckOperationalSyncPrerequisiteUseCase`
 * - Operational sync gating dan session transition safety selama master region sync
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class RegionReadinessAndCursorScopingTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: StatureDatabase
    private lateinit var regionRepo: AdministrativeRegionRepositoryImpl
    private lateinit var localUserRepo: LocalUserRepositoryImpl
    private lateinit var syncScheduler: SyncScheduler

    private class InMemoryPrefs(initial: Map<String, Boolean> = emptyMap()) : UserPreferencesRepository {
        private val state = MutableStateFlow(initial)
        override fun isPrivacyConsentAccepted(userId: String): Flow<Boolean> =
            state.map { map -> map[userId] ?: false }

        override suspend fun getPrivacyConsentAccepted(userId: String): Boolean =
            state.value[userId] ?: false

        override suspend fun setPrivacyConsentAccepted(userId: String, accepted: Boolean) {
            state.value = state.value + (userId to accepted)
        }
    }

    private val accountAProvince = AdministrativeRegionEntity("35", "Jawa Timur", RegionLevel.PROVINCE, null)
    private val accountARegency = AdministrativeRegionEntity("35.73", "Kota Malang", RegionLevel.REGENCY, "35")
    private val accountADistrict = AdministrativeRegionEntity("35.73.01", "Blimbing", RegionLevel.DISTRICT, "35.73")
    private val accountAVillage = AdministrativeRegionEntity("35.73.01.1002", "Arjosari", RegionLevel.VILLAGE, "35.73.01")

    private val accountBCode = "35.07.13.2003"
    private val accountBPlaceholder = AdministrativeRegionEntity(accountBCode, accountBCode, RegionLevel.VILLAGE, null)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val directExecutor = Executor { command -> command.run() }
        db = Room.inMemoryDatabaseBuilder(context, StatureDatabase::class.java)
            .addCallback(ForeignKeyCallback())
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .allowMainThreadQueries()
            .build()
        runCatching { WorkManager.initialize(context, Configuration.Builder().build()) }
        regionRepo = AdministrativeRegionRepositoryImpl(db.administrativeRegionDao())
        syncScheduler = SyncScheduler(WorkManager.getInstance(context))
        localUserRepo = LocalUserRepositoryImpl(
            localUserDao = db.localUserDao(),
            regionDao = db.administrativeRegionDao(),
            database = db,
            syncScheduler = syncScheduler,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedAccountARegionsWithCursor() {
        db.administrativeRegionDao().upsertAll(
            listOf(accountAProvince, accountARegency, accountADistrict, accountAVillage),
        )
        db.syncStateDao().upsert(
            SyncStateEntity(
                syncKey = "ADMINISTRATIVE_REGIONS",
                pullCursor = "v-account-a",
                lastSuccessfulSyncAt = "2027-01-02T00:00:00Z",
            ),
        )
    }

    private fun accountBFullRegionResponse(): Response<RegionResponseDto> = Response.success(
        RegionResponseDto(
            data = RegionDataDto(
                upToDate = false,
                version = "v-account-b",
                regions = listOf(
                    RegionDto(id = "p-35", _regionCode = "35", _regionName = "Jawa Timur", _regionLevel = "PROVINCE"),
                    RegionDto(id = "r-3507", _regionCode = "35.07", _regionName = "Kabupaten Malang", _regionLevel = "REGENCY", _parentId = "p-35"),
                    RegionDto(id = "d-350713", _regionCode = "35.07.13", _regionName = "Pakis", _regionLevel = "DISTRICT", _parentId = "r-3507"),
                    RegionDto(id = "v-3507132003", _regionCode = accountBCode, _regionName = "Sumberpasir", _regionLevel = "VILLAGE", _parentId = "d-350713"),
                ),
            ),
            message = "ok",
            statusCode = 200,
        ),
    )

    private fun upToDateEmptyResponse(version: String = "v-account-a"): Response<RegionResponseDto> = Response.success(
        RegionResponseDto(
            data = RegionDataDto(upToDate = true, version = version, regions = null),
            message = "ok",
            statusCode = 200,
        ),
    )

    @Test
    fun `OF22 exact repro placeholder active region with retained cursor sends version null and updates display name`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.administrativeRegionDao().upsert(accountBPlaceholder)
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))

        val requestedVersions = mutableListOf<String?>()
        val api = object : RegionApiService {
            override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?): Response<RegionResponseDto> {
                requestedVersions.add(version)
                return accountBFullRegionResponse()
            }
        }
        val storage = FakeSessionStorage(
            initialToken = "tok-b",
            initialUserId = TEST_OTHER_USER_ID,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID),
        )
        val sessionRepo = SessionRepositoryImpl(storage)
        val useCase = SyncAdministrativeRegionsUseCase(
            regionApiService = api,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val localUserRepoFake = FakeLocalUserRepository(LocalUser(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))
        val vm = RegionSetupViewModel(useCase, regionRepo, localUserRepoFake, sessionRepo).apply {
            elapsedMillisProvider = { testScheduler.currentTime }
        }
        try {
            runCurrent()
            advanceTimeBy(5_000L)
            runCurrent()

            // Must send version = null despite 5 rows & retained cursor
            assertEquals(listOf<String?>(null), requestedVersions)
            // Placeholder replaced & previous Account A master rows preserved
            assertEquals("Sumberpasir", db.administrativeRegionDao().getByCode(accountBCode)?.regionName)
            assertEquals("35.07.13", db.administrativeRegionDao().getByCode(accountBCode)?.parentCode)
            assertEquals("Arjosari", db.administrativeRegionDao().getByCode(accountAVillage.regionCode)?.regionName)
            // Success displays real village name, never "Kel. 35.07.13.2003"
            val status = vm.uiState.value.status
            assertTrue(status is RegionSetupStatus.Success)
            assertEquals("Sumberpasir", (status as RegionSetupStatus.Success).activeRegionName)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `OF22 missing active region and valid active region cursor selection`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        val requestedVersions = mutableListOf<String?>()
        val api = object : RegionApiService {
            override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?): Response<RegionResponseDto> {
                requestedVersions.add(version)
                return upToDateEmptyResponse()
            }
        }
        val storage = FakeSessionStorage(initialToken = "tok-a", initialUserId = TEST_USER_ID)
        val useCase = SyncAdministrativeRegionsUseCase(
            regionApiService = api,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = SessionRepositoryImpl(storage),
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        // Case 1: Active user region is MISSING from master (even though 4 other rows + cursor exist) -> version=null
        db.localUserDao().upsert(LocalUserEntity(TEST_USER_ID, accountAVillage.regionCode, TEST_BASE_TIME.toString()))
        // Valid active region -> retains cursor
        assertTrue(useCase() is AppResult.Success)
        assertEquals("v-account-a", requestedVersions.last())

        // Temporarily switch to blank/missing check via direct DAO row absent (using DaoFixtures village2 not seeded)
        db.localUserDao().deleteAll()
        db.administrativeRegionDao().upsert(accountBPlaceholder.copy(regionName = ""))
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))
        storage.userId = TEST_OTHER_USER_ID
        assertTrue(useCase() is AppResult.Success)
        assertNull(requestedVersions.last())
        // Cursor must NOT be overwritten when active region remained invalid after upToDate=true
        assertEquals("v-account-a", db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS")?.pullCursor)
    }

    @Test
    fun `OF22 false success prevented for placeholder and blank region names even when API returns upToDate`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.administrativeRegionDao().upsert(accountBPlaceholder)
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))

        val api = object : RegionApiService {
            override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?): Response<RegionResponseDto> =
                upToDateEmptyResponse()
        }
        val storage = FakeSessionStorage(initialToken = "tok-b", initialUserId = TEST_OTHER_USER_ID)
        val sessionRepo = SessionRepositoryImpl(storage)
        val useCase = SyncAdministrativeRegionsUseCase(
            regionApiService = api,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val vm = RegionSetupViewModel(
            useCase,
            regionRepo,
            FakeLocalUserRepository(LocalUser(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString())),
            sessionRepo,
        ).apply { elapsedMillisProvider = { testScheduler.currentTime } }
        try {
            runCurrent()
            advanceTimeBy(5_000L)
            runCurrent()

            val status = vm.uiState.value.status
            assertTrue(status is RegionSetupStatus.Error)
            assertEquals(RegionSetupErrorKind.REGION_MISSING, (status as RegionSetupStatus.Error).kind)
            assertEquals(0.0f, vm.uiState.value.progress, 0.0f)

            // Same when region_name is blank
            db.administrativeRegionDao().upsert(accountBPlaceholder.copy(regionName = "   "))
            vm.startRegionDownload()
            runCurrent()
            val blankStatus = vm.uiState.value.status
            assertTrue(blankStatus is RegionSetupStatus.Error)
            assertEquals(RegionSetupErrorKind.REGION_MISSING, (blankStatus as RegionSetupStatus.Error).kind)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `OF22 operational sync gating requires valid active region even with consent TRUE`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.administrativeRegionDao().upsert(accountBPlaceholder)
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))

        val prefs = InMemoryPrefs(mapOf(TEST_OTHER_USER_ID to true))
        val storage = FakeSessionStorage(
            initialToken = "tok-b",
            initialUserId = TEST_OTHER_USER_ID,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID),
            initialLastWorkRegionCode = accountBCode,
        )
        val sessionRepo = SessionRepositoryImpl(storage)
        val checkSession = CheckSessionUseCase(sessionRepo, localUserRepo, FakeClock(TEST_BASE_TIME))
        val checkPrereq = CheckOperationalSyncPrerequisiteUseCase(checkSession, GetPrivacyConsentUseCase(prefs), regionRepo, sessionRepo)
        val api = object : RegionApiService {
            override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) = accountBFullRegionResponse()
        }
        val authRepo = object : AuthRepository {
            override suspend fun login(email: String, password: String) = error("unused")
            override suspend fun confirmAccountSwitch(confirmationId: String) = error("unused")
            override fun cancelAccountSwitch(confirmationId: String) = Unit
            override suspend fun confirmWorkRegionChange(confirmationId: String) = error("unused")
            override fun cancelWorkRegionChange(confirmationId: String) = Unit
            override suspend fun logout() = Unit
            override suspend fun recoverPendingLogoutIfNeeded(): Boolean = false
        }

        // Before download: placeholder blocks operational sync & routes to RequiresRegionSetup
        assertEquals(OperationalSyncPrerequisiteResult.RegionSetupRequired, checkPrereq())
        val syncUseCase = SyncAdministrativeRegionsUseCase(
            regionApiService = api,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val vm = AppEntryViewModel(
            checkSessionUseCase = checkSession,
            checkOperationalSyncPrerequisiteUseCase = checkPrereq,
            authRepository = authRepo,
            getPrivacyConsentUseCase = GetPrivacyConsentUseCase(prefs),
            syncAdministrativeRegionsUseCase = syncUseCase,
            syncScheduler = syncScheduler,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        advanceUntilIdle()
        assertEquals(AppStartupState.RequiresRegionSetup, vm.startupState.value)

        // After download updates placeholder -> prerequisite Ready & startup moves to Ready
        assertTrue(syncUseCase() is AppResult.Success)
        assertTrue(checkPrereq() is OperationalSyncPrerequisiteResult.Ready)
        vm.checkStartupState()
        advanceUntilIdle()
        assertEquals(AppStartupState.Ready, vm.startupState.value)
    }

    @Test
    fun `OF22 session change during region sync drops stale response without mutating placeholder`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.administrativeRegionDao().upsert(accountBPlaceholder)
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))

        val gate = CompletableDeferred<Response<RegionResponseDto>>()
        val api = object : RegionApiService {
            override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) = gate.await()
        }
        val storage = FakeSessionStorage(
            initialToken = "tok-b",
            initialUserId = TEST_OTHER_USER_ID,
            initialGeneration = 14L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID),
        )
        val useCase = SyncAdministrativeRegionsUseCase(
            regionApiService = api,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = SessionRepositoryImpl(storage),
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        val deferred = CompletableDeferred<AppResult<Unit, *>>()
        launch { deferred.complete(useCase()) }
        runCurrent()

        storage.beginLogoutTransition()
        gate.complete(accountBFullRegionResponse())
        runCurrent()

        assertTrue(deferred.await() is AppResult.Failure)
        assertEquals(accountBCode, db.administrativeRegionDao().getByCode(accountBCode)?.regionName)
        assertEquals("v-account-a", db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS")?.pullCursor)
    }

    // ── OF23: Shared Commit Barrier, Atomic Rollback, Cancellation, & Stale UI Guard ──

    @Test
    fun `OF23 transition acquiring barrier before region commit blocks stale write without mutating DB or cursor`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.administrativeRegionDao().upsert(accountBPlaceholder)
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))

        val barrier = SessionCommitBarrier()
        val waitingForGate = CompletableDeferred<Unit>()
        val releaseGate = CompletableDeferred<Unit>()
        val storage = FakeSessionStorage(
            initialToken = "tok-b",
            initialUserId = TEST_OTHER_USER_ID,
            initialGeneration = 14L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID),
        )
        val instrumentedGate = object : SessionCommitGate {
            override suspend fun <T> withLock(block: suspend () -> T): T {
                // HTTP response has already arrived here; now wait while session transition holds barrier first
                waitingForGate.complete(Unit)
                releaseGate.await()
                return barrier.withLock(block)
            }
        }
        val api = object : RegionApiService {
            override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) = accountBFullRegionResponse()
        }
        val useCase = SyncAdministrativeRegionsUseCase(
            regionApiService = api,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = SessionRepositoryImpl(storage),
            commitGate = instrumentedGate,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        val syncDeferred = async { useCase() }
        waitingForGate.await()
        // Ordering A: session transition runs under barrier first
        barrier.withLock {
            storage.beginLogoutTransition()
        }
        releaseGate.complete(Unit)

        val result = syncDeferred.await()
        assertTrue(result is AppResult.Failure)
        assertEquals(accountBCode, db.administrativeRegionDao().getByCode(accountBCode)?.regionName)
        assertEquals("v-account-a", db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS")?.pullCursor)
    }

    @Test
    fun `OF23 region commit acquiring barrier first completes atomically before session transition proceeds`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.administrativeRegionDao().upsert(accountBPlaceholder)
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))

        val barrier = SessionCommitBarrier()
        val commitEntered = CompletableDeferred<Unit>()
        val allowCommitFinish = CompletableDeferred<Unit>()
        val transitionAcquired = CompletableDeferred<Unit>()
        val storage = FakeSessionStorage(
            initialToken = "tok-b",
            initialUserId = TEST_OTHER_USER_ID,
            initialGeneration = 14L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID),
        )
        val instrumentedGate = object : SessionCommitGate {
            override suspend fun <T> withLock(block: suspend () -> T): T = barrier.withLock {
                commitEntered.complete(Unit)
                allowCommitFinish.await()
                block()
            }
        }
        val api = object : RegionApiService {
            override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) = accountBFullRegionResponse()
        }
        val useCase = SyncAdministrativeRegionsUseCase(
            regionApiService = api,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = SessionRepositoryImpl(storage),
            commitGate = instrumentedGate,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        val syncDeferred = async { useCase() }
        commitEntered.await()
        val transitionJob = launch {
            barrier.withLock {
                transitionAcquired.complete(Unit)
                storage.beginLogoutTransition()
            }
        }
        runCurrent()
        // Ordering B: transition MUST still be blocked while region commit holds barrier
        assertFalse(transitionAcquired.isCompleted)

        allowCommitFinish.complete(Unit)
        assertTrue(syncDeferred.await() is AppResult.Success)
        transitionJob.join()
        assertTrue(transitionAcquired.isCompleted)
        assertEquals("Sumberpasir", db.administrativeRegionDao().getByCode(accountBCode)?.regionName)
        assertEquals("v-account-b", db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS")?.pullCursor)
    }

    @Test
    fun `OF23 sync_state upsert failure rolls back regionDao upsertAll atomically in Room transaction`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.administrativeRegionDao().upsert(accountBPlaceholder)
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))

        val delegateSyncState = db.syncStateDao()
        val failingSyncStateDao = object : SyncStateDao {
            override suspend fun upsert(syncState: SyncStateEntity) {
                throw IllegalStateException("Simulated sync_state upsert failure")
            }

            override suspend fun getByKey(syncKey: String): SyncStateEntity? = delegateSyncState.getByKey(syncKey)
            override suspend fun deleteByKey(syncKey: String): Int = delegateSyncState.deleteByKey(syncKey)
            override suspend fun updateCursor(syncKey: String, cursor: String?, lastSuccessfulSyncAt: String) =
                delegateSyncState.updateCursor(syncKey, cursor, lastSuccessfulSyncAt)
        }
        val storage = FakeSessionStorage(
            initialToken = "tok-b",
            initialUserId = TEST_OTHER_USER_ID,
            initialGeneration = 14L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID),
        )
        val useCase = SyncAdministrativeRegionsUseCase(
            regionApiService = object : RegionApiService {
                override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) = accountBFullRegionResponse()
            },
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = failingSyncStateDao,
            sessionRepository = SessionRepositoryImpl(storage),
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        assertTrue(useCase() is AppResult.Failure)
        // Atomic rollback: placeholder MUST remain untouched and new districts MUST NOT be committed
        assertEquals(accountBCode, db.administrativeRegionDao().getByCode(accountBCode)?.regionName)
        assertNull(db.administrativeRegionDao().getByCode("35.07.13"))
        assertEquals("v-account-a", delegateSyncState.getByKey("ADMINISTRATIVE_REGIONS")?.pullCursor)
    }

    @Test
    fun `OF23 CancellationException propagates and stale Unauthorized does not publish Success`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.administrativeRegionDao().upsert(accountBPlaceholder)
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))

        val storage = FakeSessionStorage(
            initialToken = "tok-b",
            initialUserId = TEST_OTHER_USER_ID,
            initialGeneration = 14L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID),
        )
        val cancellingUseCase = SyncAdministrativeRegionsUseCase(
            regionApiService = object : RegionApiService {
                override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) = accountBFullRegionResponse()
            },
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = SessionRepositoryImpl(storage),
            commitGate = object : SessionCommitGate {
                override suspend fun <T> withLock(block: suspend () -> T): T {
                    throw CancellationException("Cancelled before commit")
                }
            },
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        var caughtCancel = false
        try {
            cancellingUseCase()
        } catch (_: CancellationException) {
            caughtCancel = true
        }
        assertTrue(caughtCancel)
        assertEquals(accountBCode, db.administrativeRegionDao().getByCode(accountBCode)?.regionName)

        // Even when valid region already exists locally, stale Unauthorized MUST emit AUTH_ERROR (not Success)
        db.localUserDao().deleteAll()
        db.localUserDao().upsert(LocalUserEntity(TEST_USER_ID, accountAVillage.regionCode, TEST_BASE_TIME.toString()))
        storage.userId = TEST_USER_ID
        val staleGate = CompletableDeferred<Response<RegionResponseDto>>()
        val staleUseCase = SyncAdministrativeRegionsUseCase(
            regionApiService = object : RegionApiService {
                override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) = staleGate.await()
            },
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = SessionRepositoryImpl(storage),
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val vm = RegionSetupViewModel(
            staleUseCase,
            regionRepo,
            FakeLocalUserRepository(LocalUser(TEST_USER_ID, accountAVillage.regionCode, TEST_BASE_TIME.toString())),
            SessionRepositoryImpl(storage),
        ).apply { elapsedMillisProvider = { testScheduler.currentTime } }
        try {
            runCurrent()
            storage.beginLogoutTransition()
            staleGate.complete(accountBFullRegionResponse())
            runCurrent()
            val status = vm.uiState.value.status
            assertTrue(status is RegionSetupStatus.Error)
            assertEquals(RegionSetupErrorKind.AUTH_ERROR, (status as RegionSetupStatus.Error).kind)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    // ── OF23.1: Session-Bound Success Publication & Navigation Guard ──────────

    @Test
    fun `OF23_1 AppResult Success followed by session transition during 5s delay blocks Success publication`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.administrativeRegionDao().upsert(accountBPlaceholder)
        db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString()))

        val storage = FakeSessionStorage(
            initialToken = "tok-b",
            initialUserId = TEST_OTHER_USER_ID,
            initialGeneration = 14L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID),
        )
        val sessionRepo = SessionRepositoryImpl(storage)
        val useCase = SyncAdministrativeRegionsUseCase(
            regionApiService = object : RegionApiService {
                override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) = accountBFullRegionResponse()
            },
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val vm = RegionSetupViewModel(
            useCase,
            regionRepo,
            FakeLocalUserRepository(LocalUser(TEST_OTHER_USER_ID, accountBCode, TEST_BASE_TIME.toString())),
            sessionRepo,
        ).apply { elapsedMillisProvider = { testScheduler.currentTime } }
        try {
            runCurrent()
            // DB commit succeeded immediately (placeholder replaced), while ViewModel still waits 5s min duration
            assertEquals("Sumberpasir", db.administrativeRegionDao().getByCode(accountBCode)?.regionName)
            assertTrue(vm.uiState.value.status is RegionSetupStatus.Loading)

            // Session transitions during the 5s wait
            storage.generation = 15L
            advanceTimeBy(5_000L)
            runCurrent()

            val status = vm.uiState.value.status
            assertTrue(status is RegionSetupStatus.Error)
            assertEquals(RegionSetupErrorKind.AUTH_ERROR, (status as RegionSetupStatus.Error).kind)
            assertNull(vm.consumeAuthorizedCompletion())
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `OF23_1 cached region fallback followed by session transition during 5s delay blocks Success publication`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.localUserDao().upsert(LocalUserEntity(TEST_USER_ID, accountAVillage.regionCode, TEST_BASE_TIME.toString()))

        val storage = FakeSessionStorage(
            initialToken = "tok-a",
            initialUserId = TEST_USER_ID,
            initialGeneration = 10L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
        )
        val sessionRepo = SessionRepositoryImpl(storage)
        val useCase = SyncAdministrativeRegionsUseCase(
            regionApiService = object : RegionApiService {
                override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?): Response<RegionResponseDto> {
                    throw java.io.IOException("Simulated offline")
                }
            },
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val vm = RegionSetupViewModel(
            useCase,
            regionRepo,
            FakeLocalUserRepository(LocalUser(TEST_USER_ID, accountAVillage.regionCode, TEST_BASE_TIME.toString())),
            sessionRepo,
        ).apply { elapsedMillisProvider = { testScheduler.currentTime } }
        try {
            runCurrent()
            assertTrue(vm.uiState.value.status is RegionSetupStatus.Loading)

            storage.userId = TEST_OTHER_USER_ID
            storage.generation = 11L
            advanceTimeBy(5_000L)
            runCurrent()

            val status = vm.uiState.value.status
            assertTrue(status is RegionSetupStatus.Error)
            assertEquals(RegionSetupErrorKind.AUTH_ERROR, (status as RegionSetupStatus.Error).kind)
            assertNull(vm.consumeAuthorizedCompletion())
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `OF23_1 completion guards block duplicate click stale session and preserve OfflineGracePeriod local navigation`() = runTest(mainDispatcherRule.testDispatcher) {
        seedAccountARegionsWithCursor()
        db.localUserDao().upsert(LocalUserEntity(TEST_USER_ID, accountAVillage.regionCode, TEST_BASE_TIME.toString()))

        val prefs = InMemoryPrefs(mapOf(TEST_USER_ID to true, TEST_OTHER_USER_ID to true))
        val storage = FakeSessionStorage(
            initialToken = "tok-a",
            initialUserId = TEST_USER_ID,
            initialGeneration = 10L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = accountAVillage.regionCode,
        )
        val clock = FakeClock(TEST_BASE_TIME)
        val sessionRepo = SessionRepositoryImpl(storage)
        val checkSession = CheckSessionUseCase(sessionRepo, localUserRepo, clock)
        val checkPrereq = CheckOperationalSyncPrerequisiteUseCase(checkSession, GetPrivacyConsentUseCase(prefs), regionRepo, sessionRepo)
        val syncUseCase = SyncAdministrativeRegionsUseCase(
            regionApiService = object : RegionApiService {
                override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) = upToDateEmptyResponse()
            },
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = SessionCommitBarrier(),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val entryVm = AppEntryViewModel(
            checkSessionUseCase = checkSession,
            checkOperationalSyncPrerequisiteUseCase = checkPrereq,
            authRepository = object : AuthRepository {
                override suspend fun login(email: String, password: String) = error("unused")
                override suspend fun confirmAccountSwitch(confirmationId: String) = error("unused")
                override fun cancelAccountSwitch(confirmationId: String) = Unit
                override suspend fun confirmWorkRegionChange(confirmationId: String) = error("unused")
                override fun cancelWorkRegionChange(confirmationId: String) = Unit
                override suspend fun logout() = Unit
                override suspend fun recoverPendingLogoutIfNeeded(): Boolean = false
            },
            getPrivacyConsentUseCase = GetPrivacyConsentUseCase(prefs),
            syncAdministrativeRegionsUseCase = syncUseCase,
            syncScheduler = syncScheduler,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val vm = RegionSetupViewModel(
            syncUseCase,
            regionRepo,
            FakeLocalUserRepository(LocalUser(TEST_USER_ID, accountAVillage.regionCode, TEST_BASE_TIME.toString())),
            sessionRepo,
        ).apply { elapsedMillisProvider = { testScheduler.currentTime } }
        try {
            runCurrent()
            advanceTimeBy(5_000L)
            runCurrent()
            assertTrue(vm.uiState.value.status is RegionSetupStatus.Success)

            // 1. Valid first click returns context; duplicate second click returns null
            val captured = vm.consumeAuthorizedCompletion()
            assertNotNull(captured)
            assertNull(vm.consumeAuthorizedCompletion())

            // 2. Valid Active completion -> NavigateHome & schedules periodic sync
            val activeDecision = entryVm.evaluateRegionSetupCompletion(captured!!)
            assertEquals(com.stature.app.navigation.RegionSetupCompletionResult.NavigateHome, activeDecision)

            // 3. OfflineGracePeriod valid completion -> NavigateHome (local access preserved!)
            clock.current = TEST_EXPIRES_AT.plus(java.time.Duration.ofDays(2))
            val graceDecision = entryVm.evaluateRegionSetupCompletion(captured)
            assertEquals(com.stature.app.navigation.RegionSetupCompletionResult.NavigateHome, graceDecision)
            clock.current = TEST_BASE_TIME

            // 4. Stale completion when session switched to DIFFERENT valid Active account -> RedirectAuth
            storage.token = "tok-b"
            storage.userId = TEST_OTHER_USER_ID
            storage.generation = 14L
            storage.dataOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID)
            db.localUserDao().deleteAll()
            db.localUserDao().upsert(LocalUserEntity(TEST_OTHER_USER_ID, accountAVillage.regionCode, TEST_BASE_TIME.toString()))
            val staleDecision = entryVm.evaluateRegionSetupCompletion(captured)
            assertEquals(com.stature.app.navigation.RegionSetupCompletionResult.RedirectAuth, staleDecision)

            // 5. After Success was published, session changes before pressing Mulai -> rejected cleanly
            val vmStaleClick = RegionSetupViewModel(
                syncUseCase,
                regionRepo,
                FakeLocalUserRepository(LocalUser(TEST_OTHER_USER_ID, accountAVillage.regionCode, TEST_BASE_TIME.toString())),
                sessionRepo,
            ).apply { elapsedMillisProvider = { testScheduler.currentTime } }
            try {
                runCurrent()
                advanceTimeBy(5_000L)
                runCurrent()
                assertTrue(vmStaleClick.uiState.value.status is RegionSetupStatus.Success)
                storage.generation = 15L
                assertNull(vmStaleClick.consumeAuthorizedCompletion())
                val statusAfterClick = vmStaleClick.uiState.value.status
                assertTrue(statusAfterClick is RegionSetupStatus.Error)
                assertEquals(RegionSetupErrorKind.AUTH_ERROR, (statusAfterClick as RegionSetupStatus.Error).kind)
            } finally {
                vmStaleClick.viewModelScope.cancel()
            }
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
