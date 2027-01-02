package com.stature.app.session

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.DaoFixtures
import com.stature.app.data.local.database.ForeignKeyCallback
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.PendingServerChangeEntity
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.local.entity.SyncStateEntity
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.remote.api.AuthApiService
import com.stature.app.data.remote.api.RegionApiService
import com.stature.app.data.remote.api.SyncApiService
import com.stature.app.data.remote.dto.AuthUserDto
import com.stature.app.data.remote.dto.LoginDataDto
import com.stature.app.data.remote.dto.LoginRequestDto
import com.stature.app.data.remote.dto.LoginResponseDto
import com.stature.app.data.remote.dto.PullChildDto
import com.stature.app.data.remote.dto.PullChildrenResponseDto
import com.stature.app.data.remote.dto.PushSyncRequestDto
import com.stature.app.data.remote.dto.PushSyncResponseDto
import com.stature.app.data.remote.dto.RegionDataDto
import com.stature.app.data.remote.dto.RegionResponseDto
import com.stature.app.data.remote.interceptor.SessionRequestTag
import com.stature.app.data.repository.AdministrativeRegionRepositoryImpl
import com.stature.app.data.repository.AuthRepositoryImpl
import com.stature.app.data.repository.ChildRepositoryImpl
import com.stature.app.data.repository.LocalUserRepositoryImpl
import com.stature.app.data.repository.PendingServerChangeRepositoryImpl
import com.stature.app.data.repository.ScreeningRepositoryImpl
import com.stature.app.data.repository.SessionRepositoryImpl
import com.stature.app.data.repository.UnsyncedAccountDataSummary
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.data.session.SessionTransitionState
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.domain.inference.InferenceError
import com.stature.app.domain.inference.InferenceInput
import com.stature.app.domain.inference.InferenceResult
import com.stature.app.domain.inference.StuntingClassifier
import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.model.NutritionalStatus
import com.stature.app.domain.model.SessionAuthContext
import com.stature.app.domain.model.TransitionPhase
import com.stature.app.domain.repository.ResolveConflictResult
import com.stature.app.domain.repository.UserPreferencesRepository
import com.stature.app.domain.session.SessionCommitGate
import com.stature.app.domain.usecase.CheckOperationalSyncPrerequisiteUseCase
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.CreateChildUseCase
import com.stature.app.domain.usecase.EditChildUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetPrivacyConsentUseCase
import com.stature.app.domain.usecase.GetScreeningDetailUseCase
import com.stature.app.domain.usecase.PerformScreeningUseCase
import com.stature.app.domain.usecase.PullSyncUseCase
import com.stature.app.domain.usecase.ResolveChildConflictUseCase
import com.stature.app.domain.usecase.SaveChildError
import com.stature.app.domain.usecase.ScreeningLocationInput
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import com.stature.app.feature.screening.detail.ScreeningDetailViewModel
import com.stature.app.navigation.AppEntryViewModel
import com.stature.app.navigation.AppStartupState
import com.stature.app.sync.FakeConnectivityObserver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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
import java.time.Duration
import java.util.concurrent.Executor

/**
 * Automated deterministic regression tests for Checkpoint 7.2C.1:
 * - OF-19: Same-account controlled work region transition & fail-closed read-access guard
 * - OF-20: Legacy UNVERIFIED ownership remains strictly fail-closed
 * - OF-21: Session-bound concurrent local mutations & manual retry inside SessionCommitGate
 * - Section E: Durable TransitionPhase-based recovery (no guessing from DB row count)
 * - Remaining 7.2B.1 concurrency coverage: pull commit vs logout, logout vs recovery
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class WorkRegionAndLocalMutationSafetyTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: StatureDatabase
    private lateinit var localUserRepo: LocalUserRepositoryImpl
    private lateinit var childRepo: ChildRepositoryImpl
    private lateinit var screeningRepo: ScreeningRepositoryImpl
    private lateinit var regionRepo: AdministrativeRegionRepositoryImpl
    private lateinit var syncScheduler: SyncScheduler

    private class InMemoryPrefs : UserPreferencesRepository {
        private val consents = MutableStateFlow<Map<String, Boolean>>(emptyMap())
        override fun isPrivacyConsentAccepted(userId: String): Flow<Boolean> =
            consents.map { map -> map[userId] ?: false }

        override suspend fun getPrivacyConsentAccepted(userId: String): Boolean =
            consents.value[userId] ?: false

        override suspend fun setPrivacyConsentAccepted(userId: String, accepted: Boolean) {
            consents.value = consents.value + (userId to accepted)
        }
    }

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directExecutor = Executor { command -> command.run() }
        db = Room.inMemoryDatabaseBuilder(context, StatureDatabase::class.java)
            .addCallback(ForeignKeyCallback())
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .allowMainThreadQueries()
            .build()
        runCatching { WorkManager.initialize(context, Configuration.Builder().build()) }
        syncScheduler = SyncScheduler(WorkManager.getInstance(context))
        localUserRepo = LocalUserRepositoryImpl(
            localUserDao = db.localUserDao(),
            regionDao = db.administrativeRegionDao(),
            database = db,
            syncScheduler = syncScheduler,
        )
        childRepo = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db)
        screeningRepo = ScreeningRepositoryImpl(db.screeningDao())
        regionRepo = AdministrativeRegionRepositoryImpl(db.administrativeRegionDao())
    }

    @After
    fun teardown() {
        db.close()
    }

    private suspend fun seedRegions() {
        db.administrativeRegionDao().upsertAll(
            listOf(
                DaoFixtures.province,
                DaoFixtures.regency,
                DaoFixtures.district,
                DaoFixtures.village,
                DaoFixtures.village2,
            ),
        )
    }

    private fun loginResponse(
        userId: String,
        regionCode: String,
    ): Response<LoginResponseDto> = Response.success(
        LoginResponseDto(
            data = LoginDataDto(
                accessToken = "tok-$userId-$regionCode",
                expiresAt = TEST_EXPIRES_AT.toString(),
                user = AuthUserDto(
                    userId = userId,
                    name = "Nakes $userId",
                    email = "$userId@example.id",
                    role = "NAKES",
                    workRegionCode = regionCode,
                ),
            ),
            message = "ok",
            statusCode = 200,
        ),
    )

    private fun createAuthRepo(
        api: AuthApiService,
        storage: FakeSessionStorage,
        barrier: SessionCommitBarrier = SessionCommitBarrier(),
        cancelAllSyncWork: () -> Unit = {},
    ) = AuthRepositoryImpl(
        authApiService = api,
        sessionStorage = storage,
        localUserRepository = localUserRepo,
        commitBarrier = barrier,
        dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        hasOperationalData = {
            db.childDao().count() > 0 ||
                db.screeningDao().count() > 0 ||
                db.pendingServerChangeDao().count() > 0 ||
                db.syncStateDao().getByKey("CHILDREN") != null
        },
        hasOperationalRows = {
            db.childDao().count() > 0 ||
                db.screeningDao().count() > 0 ||
                db.pendingServerChangeDao().count() > 0
        },
        readUnsyncedSummary = {
            UnsyncedAccountDataSummary(
                unsyncedChildrenCount = db.childDao().countUnsynced(),
                unsyncedScreeningsCount = db.screeningDao().countUnsynced(),
                pendingServerChangesCount = db.pendingServerChangeDao().count(),
            )
        },
        resetChildrenSyncState = {
            db.syncStateDao().deleteByKey("CHILDREN")
        },
        cleanupAccountScopedCache = {
            db.withTransaction {
                if (db.childDao().countUnsynced() > 0 ||
                    db.screeningDao().countUnsynced() > 0 ||
                    db.pendingServerChangeDao().count() > 0
                ) {
                    throw IllegalStateException("Cannot cleanup account cache while unsynced or conflict data exists")
                }
                db.pendingServerChangeDao().deleteAll()
                db.screeningDao().deleteAll()
                db.childDao().deleteAll()
                db.syncStateDao().deleteByKey("CHILDREN")
                db.localUserDao().deleteAll()
            }
        },
        cleanupRegionScopedCache = {
            db.withTransaction {
                if (db.childDao().countUnsynced() > 0 ||
                    db.screeningDao().countUnsynced() > 0 ||
                    db.pendingServerChangeDao().count() > 0
                ) {
                    throw IllegalStateException("Cannot cleanup region cache while unsynced or conflict data exists")
                }
                db.pendingServerChangeDao().deleteAll()
                db.screeningDao().deleteAll()
                db.childDao().deleteAll()
                db.syncStateDao().deleteByKey("CHILDREN")
            }
        },
        cancelAllSyncWork = cancelAllSyncWork,
    )

    // ── OF-19: Controlled Work Region Transition ─────────────────────────────

    @Test
    fun `OF19 same region keeps data cursor consent and clears mismatch when backend returns original region`() = runTest {
        seedRegions()
        val prefs = InMemoryPrefs()
        val storage = FakeSessionStorage(
            initialToken = null,
            initialExpiresAt = null,
            initialUserId = null,
            initialGeneration = 1L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = DaoFixtures.village.regionCode,
            initialWorkRegionMismatch = true,
        )
        prefs.setPrivacyConsentAccepted(TEST_USER_ID, true)
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-orig", syncStatus = SyncStatus.PENDING))
        db.syncStateDao().upsert(SyncStateEntity("CHILDREN", "cursor-orig", "2026-01-01T00:00:00Z"))

        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) =
                    loginResponse(TEST_USER_ID, DaoFixtures.village.regionCode)
            },
            storage = storage,
        )

        assertTrue(authRepo.login("a@example.id", "pw") is AppResult.Success)
        assertFalse(storage.hasWorkRegionMismatch)
        assertEquals(DaoFixtures.village.regionCode, storage.lastWorkRegionCode)
        assertEquals(1, db.childDao().count())
        assertEquals("cursor-orig", db.syncStateDao().getByKey("CHILDREN")?.pullCursor)
        assertTrue(prefs.getPrivacyConsentAccepted(TEST_USER_ID))
    }

    @Test
    fun `OF19 changed region on cursor-only DB resets cursor and keeps global regions and consent`() = runTest {
        seedRegions()
        val prefs = InMemoryPrefs()
        prefs.setPrivacyConsentAccepted(TEST_USER_ID, true)
        db.syncStateDao().upsert(SyncStateEntity("ADMINISTRATIVE_REGIONS", "v-reg", "2026-01-01T00:00:00Z"))
        db.syncStateDao().upsert(SyncStateEntity("CHILDREN", "cursor-old-region", "2026-01-01T00:00:00Z"))

        val storage = FakeSessionStorage(
            initialToken = null,
            initialExpiresAt = null,
            initialUserId = null,
            initialGeneration = 1L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = DaoFixtures.village.regionCode,
        )
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) =
                    loginResponse(TEST_USER_ID, DaoFixtures.village2.regionCode)
            },
            storage = storage,
        )

        assertTrue(authRepo.login("a@example.id", "pw") is AppResult.Success)
        assertNull(db.syncStateDao().getByKey("CHILDREN"))
        assertNotNull(db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS"))
        assertEquals(DaoFixtures.village2.regionCode, storage.lastWorkRegionCode)
        assertFalse(storage.hasWorkRegionMismatch)
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
        assertTrue(prefs.getPrivacyConsentAccepted(TEST_USER_ID))
    }

    @Test
    fun `OF19 all SYNCED region change supports cancel confirm cleanup and revalidates new unsynced before confirm`() = runTest {
        seedRegions()
        val prefs = InMemoryPrefs()
        prefs.setPrivacyConsentAccepted(TEST_USER_ID, true)
        db.syncStateDao().upsert(SyncStateEntity("ADMINISTRATIVE_REGIONS", "v-reg", "2026-01-01T00:00:00Z"))
        db.syncStateDao().upsert(SyncStateEntity("CHILDREN", "cursor-v1", "2026-01-01T00:00:00Z"))
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-synced", syncStatus = SyncStatus.SYNCED))
        db.screeningDao().insert(DaoFixtures.screeningEntity(screeningId = "s-synced", childId = "c-synced", syncStatus = SyncStatus.SYNCED))

        val storage = FakeSessionStorage(
            initialToken = null,
            initialExpiresAt = null,
            initialUserId = null,
            initialGeneration = 1L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = DaoFixtures.village.regionCode,
        )
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) =
                    loginResponse(TEST_USER_ID, DaoFixtures.village2.regionCode)
            },
            storage = storage,
        )

        // 1. Prompts confirmation and does not persist credentials or delete data
        val firstAttempt = authRepo.login("a@example.id", "pw")
        val cancelId = ((firstAttempt as AppResult.Failure).error as LoginError.WorkRegionChangeConfirmationRequired).confirmationId
        assertNull(storage.token)
        assertEquals(1, db.childDao().count())

        // 2. Cancel preserves everything and blocks access under new region
        authRepo.cancelWorkRegionChange(cancelId)
        assertEquals(1, db.childDao().count())
        assertEquals(DaoFixtures.village.regionCode, storage.lastWorkRegionCode)
        assertNull(storage.token)

        // 3. New unsynced row inserted before confirm -> revalidation blocks and sets work_region_mismatch
        val reconfirmId = ((authRepo.login("a@example.id", "pw") as AppResult.Failure).error as LoginError.WorkRegionChangeConfirmationRequired).confirmationId
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-race-pending", syncStatus = SyncStatus.PENDING))
        val blockedResult = authRepo.confirmWorkRegionChange(reconfirmId)
        assertTrue(blockedResult is AppResult.Failure && blockedResult.error is LoginError.WorkRegionChangeBlocked)
        assertTrue(storage.hasWorkRegionMismatch)
        assertEquals(2, db.childDao().count())

        // 4. After data is all SYNCED again, confirm cleans old region cache while keeping ownership, consent & global regions
        db.childDao().markSynced("c-race-pending", SyncStatus.SYNCED, "2026-01-02T00:00:00Z", 1L)
        val finalConfirmId = ((authRepo.login("a@example.id", "pw") as AppResult.Failure).error as LoginError.WorkRegionChangeConfirmationRequired).confirmationId
        assertTrue(authRepo.confirmWorkRegionChange(finalConfirmId) is AppResult.Success)
        assertEquals(0, db.childDao().count())
        assertEquals(0, db.screeningDao().count())
        assertNull(db.syncStateDao().getByKey("CHILDREN"))
        assertNotNull(db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS"))
        assertEquals(DaoFixtures.village2.regionCode, storage.lastWorkRegionCode)
        assertEquals(DaoFixtures.village2.regionCode, db.localUserDao().getAll().single().workRegionCode)
        assertFalse(storage.hasWorkRegionMismatch)
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
        assertTrue(prefs.getPrivacyConsentAccepted(TEST_USER_ID))
    }

    @Test
    fun `OF19 unsynced blockers block work region change and AppEntryViewModel routes to WorkRegionMismatch`() = runTest {
        seedRegions()
        val prefs = InMemoryPrefs()
        prefs.setPrivacyConsentAccepted(TEST_USER_ID, true)
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID, workRegionCode = DaoFixtures.village.regionCode))

        val storage = FakeSessionStorage(
            initialToken = "tok-a",
            initialUserId = TEST_USER_ID,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = DaoFixtures.village.regionCode,
            initialWorkRegionMismatch = true,
        )
        val sessionRepo = SessionRepositoryImpl(storage)
        val clock = FakeClock(TEST_BASE_TIME)
        val checkSession = CheckSessionUseCase(sessionRepo, localUserRepo, clock)
        val checkPrereq = CheckOperationalSyncPrerequisiteUseCase(checkSession, GetPrivacyConsentUseCase(prefs), regionRepo, sessionRepo)
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) =
                    loginResponse(TEST_USER_ID, DaoFixtures.village2.regionCode)
            },
            storage = storage,
        )

        val vm = AppEntryViewModel(
            checkSessionUseCase = checkSession,
            checkOperationalSyncPrerequisiteUseCase = checkPrereq,
            authRepository = authRepo,
            getPrivacyConsentUseCase = GetPrivacyConsentUseCase(prefs),
            syncAdministrativeRegionsUseCase = SyncAdministrativeRegionsUseCase(
                object : RegionApiService {
                    override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) =
                        Response.success(RegionResponseDto(RegionDataDto(upToDate = true, version = "v1", regions = null), "ok", 200))
                },
                db,
                db.administrativeRegionDao(),
                db.localUserDao(),
                db.syncStateDao(),
                sessionRepo,
                SessionCommitBarrier(),
                testDispatchers(mainDispatcherRule.testDispatcher),
            ),
            syncScheduler = syncScheduler,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        advanceUntilIdle()
        assertEquals(AppStartupState.WorkRegionMismatch, vm.startupState.value)

        // Safe logout clears session without deleting data
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-kept", syncStatus = SyncStatus.CONFLICT))
        db.pendingServerChangeDao().upsert(
            PendingServerChangeEntity(
                childId = "c-kept",
                name = "Server",
                dateOfBirth = "2024-01-01",
                gender = GenderEntity.MALE,
                address = "Jl. Server",
                recordStatus = RecordStatus.ACTIVE,
                serverUpdatedAt = "2026-01-01T00:00:00Z",
                receivedAt = "2026-01-01T00:00:00Z",
                serverVersion = 3L,
            ),
        )
        var loggedOut = false
        vm.logoutFromBlockedState { loggedOut = true }
        advanceUntilIdle()
        assertTrue(loggedOut)
        assertEquals(AppStartupState.Unauthenticated, vm.startupState.value)
        assertEquals(1, db.childDao().count())
        assertEquals(1, db.pendingServerChangeDao().count())

        // OfflineGracePeriod with mismatch also routes to WorkRegionMismatch
        storage.token = "tok-grace"
        storage.userId = TEST_USER_ID
        storage.expiresAt = TEST_EXPIRES_AT.toString()
        storage.hasWorkRegionMismatch = true
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID, workRegionCode = DaoFixtures.village.regionCode))
        clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(2))
        vm.checkStartupState()
        advanceUntilIdle()
        assertEquals(AppStartupState.WorkRegionMismatch, vm.startupState.value)
    }

    // ── OF-21: Session-Bound Concurrent Local Mutations ───────────────────────

    @Test
    fun `OF21 delayed create edit screening conflict resolve and retry abort when session generation changes before gate`() = runTest {
        seedRegions()
        val storage = FakeSessionStorage(
            initialToken = "tok-a",
            initialUserId = TEST_USER_ID,
            initialGeneration = 1L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = DaoFixtures.village.regionCode,
        )
        val sessionRepo = SessionRepositoryImpl(storage)
        val clock = FakeClock(TEST_BASE_TIME)
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID, workRegionCode = DaoFixtures.village.regionCode))
        val checkSession = CheckSessionUseCase(sessionRepo, localUserRepo, clock)
        val syncTrigger = FakeSyncTrigger()
        val barrier = SessionCommitBarrier()

        val gateEntered = CompletableDeferred<Unit>()
        val gateRelease = CompletableDeferred<Unit>()
        val pausingGate = object : SessionCommitGate {
            override suspend fun <T> withLock(block: suspend () -> T): T {
                gateEntered.complete(Unit)
                gateRelease.await()
                return barrier.withLock(block)
            }
        }

        // 1. CreateChild blocked when generation bumped by same-account relogin while waiting for gate
        val createChild = CreateChildUseCase(childRepo, checkSession, sessionRepo, syncTrigger, pausingGate)
        val createDeferred = async {
            createChild("Anak Race", "2025-01-01", "MALE", "Jl. A", TEST_USER_ID, DaoFixtures.village.regionCode)
        }
        gateEntered.await()
        storage.generation = 2L
        gateRelease.complete(Unit)
        assertEquals(AppResult.Failure(SaveChildError.UserNotAuthenticated), createDeferred.await())
        assertEquals(0, db.childDao().count())
        assertEquals(0, syncTrigger.triggerCount)

        // 2. PerformScreening: inference finishes after work_region_mismatch appears -> rejected, no write, no sync
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-scr", syncStatus = SyncStatus.SYNCED))
        val inferGate = CompletableDeferred<Unit>()
        val classifier = object : StuntingClassifier {
            override suspend fun classify(input: InferenceInput): AppResult<InferenceResult, InferenceError> {
                inferGate.await()
                return AppResult.Success(InferenceResult(NutritionalStatus.NORMAL))
            }
        }
        val performScreening = PerformScreeningUseCase(
            childRepository = childRepo,
            checkSessionUseCase = checkSession,
            sessionRepository = sessionRepo,
            administrativeRegionRepository = regionRepo,
            screeningRepository = screeningRepo,
            stuntingClassifier = classifier,
            syncTrigger = syncTrigger,
            clock = clock,
            commitGate = barrier,
        )
        val screeningDeferred = async {
            performScreening("c-scr", 82.0f, ScreeningLocationInput.Gps(-7.9, 112.6), customAgeMonths = 18)
        }
        runCurrent()
        storage.hasWorkRegionMismatch = true
        inferGate.complete(Unit)
        assertTrue(screeningDeferred.await() is AppResult.Failure)
        assertEquals(0, db.screeningDao().count())
        assertEquals(0, syncTrigger.triggerCount)

        // 3. ResolveChildConflict blocked during work_region_mismatch
        storage.hasWorkRegionMismatch = true
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-conf", syncStatus = SyncStatus.CONFLICT, pendingChangeId = "pci-1"))
        val resolveConflict = ResolveChildConflictUseCase(childRepo, checkSession, sessionRepo, barrier)
        assertEquals(ResolveConflictResult.UserNotAuthenticated, resolveConflict.resolveUseServerData("c-conf"))
        assertEquals(ResolveConflictResult.UserNotAuthenticated, resolveConflict.resolveReapplyLocalData("c-conf"))
        assertEquals(SyncStatus.CONFLICT, db.childDao().getById("c-conf")?.syncStatus)

        // 4. EditChild & ScreeningDetail retry blocked during work_region_mismatch
        val editChild = EditChildUseCase(childRepo, checkSession, sessionRepo, syncTrigger, barrier)
        assertEquals(
            AppResult.Failure(SaveChildError.UserNotAuthenticated),
            editChild("c-scr", "Edited", "2025-01-01", "MALE", "Jl. B", TEST_USER_ID),
        )
        db.screeningDao().insert(
            DaoFixtures.screeningEntity(screeningId = "s-retry", childId = "c-scr", syncStatus = SyncStatus.FAILED)
                .copy(syncAttemptCount = 5, lastSyncError = "RETRY_EXHAUSTED"),
        )
        val detailVm = ScreeningDetailViewModel(
            getScreeningDetailUseCase = GetScreeningDetailUseCase(screeningRepo),
            getChildDetailUseCase = GetChildDetailUseCase(childRepo),
            administrativeRegionRepository = regionRepo,
            screeningRepository = screeningRepo,
            connectivityObserver = FakeConnectivityObserver(true),
            syncTrigger = syncTrigger,
            checkSessionUseCase = checkSession,
            sessionRepository = sessionRepo,
            commitGate = barrier,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
            savedStateHandle = SavedStateHandle(mapOf("screeningId" to "s-retry")),
        )
        advanceUntilIdle()
        detailVm.onRetrySyncClick()
        advanceUntilIdle()
        assertEquals(SyncStatus.FAILED, db.screeningDao().getById("s-retry")?.syncStatus)
        assertEquals(0, syncTrigger.triggerCount)
    }

    // ── Section E: TransitionPhase-based recovery (no row-count guessing) ─────

    @Test
    fun `Section E recovery uses durable TransitionPhase instead of operational row count`() = runTest {
        seedRegions()
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto) =
                loginResponse(TEST_USER_ID, DaoFixtures.village.regionCode)
        }

        // Case 1: ACCOUNT_SWITCH_IN_PROGRESS + CLEANUP_PENDING on EMPTY DB must PRESERVE OWNED(A)!
        val storagePending = FakeSessionStorage(
            initialToken = "tok-a",
            initialUserId = TEST_USER_ID,
            initialTransitionState = SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS,
            initialTransitionPhase = TransitionPhase.CLEANUP_PENDING,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
        )
        val repoPending = createAuthRepo(api, storagePending)
        assertTrue(repoPending.recoverPendingLogoutIfNeeded())
        assertEquals(SessionTransitionState.IDLE, storagePending.transitionState)
        assertEquals(TransitionPhase.NONE, storagePending.transitionPhase)
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storagePending.dataOwnership)
        assertNull(storagePending.token)
        assertFalse(repoPending.recoverPendingLogoutIfNeeded())

        // Case 2: REGION_CHANGE_IN_PROGRESS + CLEANUP_COMMITTED preserves owner & resets stale region metadata
        val storageRegionCommitted = FakeSessionStorage(
            initialToken = "tok-a",
            initialUserId = TEST_USER_ID,
            initialTransitionState = SessionTransitionState.REGION_CHANGE_IN_PROGRESS,
            initialTransitionPhase = TransitionPhase.CLEANUP_COMMITTED,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = DaoFixtures.village.regionCode,
            initialWorkRegionMismatch = true,
        )
        val repoRegion = createAuthRepo(api, storageRegionCommitted)
        assertTrue(repoRegion.recoverPendingLogoutIfNeeded())
        assertEquals(SessionTransitionState.IDLE, storageRegionCommitted.transitionState)
        assertEquals(TransitionPhase.NONE, storageRegionCommitted.transitionPhase)
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storageRegionCommitted.dataOwnership)
        assertNull(storageRegionCommitted.lastWorkRegionCode)
        assertFalse(storageRegionCommitted.hasWorkRegionMismatch)
        assertNull(storageRegionCommitted.token)
    }

    @Test
    fun `TC14 recovery from CREDENTIALS_STAGED during ACCOUNT_SWITCH_IN_PROGRESS clears staged session safely`() = runTest {
        seedRegions()
        val regionsBefore = db.administrativeRegionDao().getAll().size
        db.syncStateDao().upsert(SyncStateEntity("ADMINISTRATIVE_REGIONS", "v1", TEST_BASE_TIME.toString()))
        db.localUserDao().upsert(
            DaoFixtures.localUser.copy(
                userId = TEST_OTHER_USER_ID,
                workRegionCode = DaoFixtures.village2.regionCode,
            ),
        )

        var cancelCalls = 0
        val storage = FakeSessionStorage(
            initialToken = "tok-b-staged",
            initialExpiresAt = TEST_EXPIRES_AT.toString(),
            initialUserId = TEST_OTHER_USER_ID,
            initialGeneration = 10L,
            initialTransitionState = SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS,
            initialTransitionPhase = TransitionPhase.CREDENTIALS_STAGED,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = DaoFixtures.village.regionCode,
            initialWorkRegionMismatch = false,
        )
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) =
                    loginResponse(TEST_OTHER_USER_ID, DaoFixtures.village2.regionCode)
            },
            storage = storage,
            cancelAllSyncWork = { cancelCalls += 1 },
        )

        assertTrue(authRepo.recoverPendingLogoutIfNeeded())
        assertEquals(1, cancelCalls)
        assertTrue(db.localUserDao().getAll().isEmpty())
        assertNull(storage.token)
        assertNull(storage.expiresAt)
        assertNull(storage.userId)
        assertEquals(DataOwnership(DataOwnershipState.NONE, null), storage.dataOwnership)
        assertNull(storage.lastWorkRegionCode)
        assertFalse(storage.hasWorkRegionMismatch)
        assertEquals(11L, storage.generation)
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertEquals(TransitionPhase.NONE, storage.transitionPhase)
        assertEquals(regionsBefore, db.administrativeRegionDao().getAll().size)
        assertNotNull(db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS"))

        val checkSession = CheckSessionUseCase(
            sessionRepository = SessionRepositoryImpl(storage),
            localUserRepository = localUserRepo,
            clock = FakeClock(TEST_BASE_TIME),
        )
        assertEquals(com.stature.app.domain.model.SessionStatus.Unauthenticated, checkSession())
        assertFalse(authRepo.recoverPendingLogoutIfNeeded())
    }

    @Test
    fun `TC14 recovery from CREDENTIALS_STAGED during REGION_CHANGE_IN_PROGRESS preserves owner and clears staged session`() = runTest {
        seedRegions()
        val regionsBefore = db.administrativeRegionDao().getAll().size
        db.syncStateDao().upsert(SyncStateEntity("ADMINISTRATIVE_REGIONS", "v1", TEST_BASE_TIME.toString()))
        db.localUserDao().upsert(
            DaoFixtures.localUser.copy(
                userId = TEST_USER_ID,
                workRegionCode = DaoFixtures.village2.regionCode,
            ),
        )

        var cancelCalls = 0
        val storage = FakeSessionStorage(
            initialToken = "tok-a-staged",
            initialExpiresAt = TEST_EXPIRES_AT.toString(),
            initialUserId = TEST_USER_ID,
            initialGeneration = 15L,
            initialTransitionState = SessionTransitionState.REGION_CHANGE_IN_PROGRESS,
            initialTransitionPhase = TransitionPhase.CREDENTIALS_STAGED,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = DaoFixtures.village.regionCode,
            initialWorkRegionMismatch = true,
        )
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) =
                    loginResponse(TEST_USER_ID, DaoFixtures.village2.regionCode)
            },
            storage = storage,
            cancelAllSyncWork = { cancelCalls += 1 },
        )

        assertTrue(authRepo.recoverPendingLogoutIfNeeded())
        assertEquals(1, cancelCalls)
        assertTrue(db.localUserDao().getAll().isEmpty())
        assertNull(storage.token)
        assertNull(storage.expiresAt)
        assertNull(storage.userId)
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
        assertNull(storage.lastWorkRegionCode)
        assertFalse(storage.hasWorkRegionMismatch)
        assertEquals(16L, storage.generation)
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertEquals(TransitionPhase.NONE, storage.transitionPhase)
        assertEquals(regionsBefore, db.administrativeRegionDao().getAll().size)
        assertNotNull(db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS"))

        val checkSession = CheckSessionUseCase(
            sessionRepository = SessionRepositoryImpl(storage),
            localUserRepository = localUserRepo,
            clock = FakeClock(TEST_BASE_TIME),
        )
        assertEquals(com.stature.app.domain.model.SessionStatus.Unauthenticated, checkSession())
        assertFalse(authRepo.recoverPendingLogoutIfNeeded())
    }

    // ── Remaining 7.2B.1 concurrency + OF-20 verification ────────────────────

    @Test
    fun `OF20 UNVERIFIED ownership remains fail-closed without takeover or deletion`() = runTest {
        seedRegions()
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-legacy", syncStatus = SyncStatus.SYNCED))
        val storage = FakeSessionStorage(
            initialToken = null,
            initialExpiresAt = null,
            initialUserId = null,
            initialOwnership = DataOwnership(DataOwnershipState.UNVERIFIED, null),
        )
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) =
                    loginResponse(TEST_USER_ID, DaoFixtures.village.regionCode)
            },
            storage = storage,
        )
        val result = authRepo.login("a@example.id", "pw")
        assertTrue(result is AppResult.Failure && result.error is LoginError.UnverifiedLegacyData)
        assertEquals(1, db.childDao().count())
        assertEquals(DataOwnership(DataOwnershipState.UNVERIFIED, null), storage.dataOwnership)
        assertNull(storage.token)
    }

    @Test
    fun `pull transaction commit concurrent with logout does not mutate DB or cursor after logout invalidation`() = runTest {
        seedRegions()
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID, workRegionCode = DaoFixtures.village.regionCode))
        val storage = FakeSessionStorage(
            initialToken = "tok-a",
            initialUserId = TEST_USER_ID,
            initialGeneration = 1L,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
        )
        val barrier = SessionCommitBarrier()
        val pullResponseGate = CompletableDeferred<Response<PullChildrenResponseDto>>()
        val syncApi = object : SyncApiService {
            override suspend fun pushSync(request: PushSyncRequestDto, expectedSession: SessionRequestTag): Response<PushSyncResponseDto> =
                error("unused")

            override suspend fun pullChildren(cursor: String?, expectedSession: SessionRequestTag): Response<PullChildrenResponseDto> =
                pullResponseGate.await()
        }
        val pullUseCase = PullSyncUseCase(
            syncApiService = syncApi,
            database = db,
            childDao = db.childDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            childRepository = childRepo,
            sessionRepository = SessionRepositoryImpl(storage),
            commitBarrier = barrier,
            clock = FakeClock(TEST_BASE_TIME),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) =
                    loginResponse(TEST_USER_ID, DaoFixtures.village.regionCode)
            },
            storage = storage,
            barrier = barrier,
        )

        val pullJob = async { pullUseCase(SessionAuthContext(generation = 1L, userId = TEST_USER_ID)) }
        runCurrent()
        authRepo.logout()
        pullResponseGate.complete(
            Response.success(
                PullChildrenResponseDto(
                    data = listOf(
                        PullChildDto(
                            childId = "c-pull-stale",
                            name = "Stale Pull",
                            dateOfBirth = "2024-01-01",
                            gender = "MALE",
                            address = "Jl. Stale",
                            recordStatus = "ACTIVE",
                            updatedAt = "2026-01-01T00:00:00Z",
                            serverVersion = 1L,
                        ),
                    ),
                    nextCursor = "cursor-stale",
                    hasMore = false,
                ),
            ),
        )
        pullJob.await()

        assertNull(db.childDao().getById("c-pull-stale"))
        assertNull(db.syncStateDao().getByKey("CHILDREN"))
        assertNull(storage.token)
    }

    @Test
    fun `concurrent logout and recovery serialize cleanly via transitionMutex and barrier`() = runTest {
        seedRegions()
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID, workRegionCode = DaoFixtures.village.regionCode))
        val storage = FakeSessionStorage(
            initialToken = "tok-a",
            initialUserId = TEST_USER_ID,
            initialTransitionState = SessionTransitionState.IDLE,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
        )
        val barrier = SessionCommitBarrier()
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) =
                    loginResponse(TEST_USER_ID, DaoFixtures.village.regionCode)
            },
            storage = storage,
            barrier = barrier,
        )

        val logoutJob = launch { authRepo.logout() }
        val recoveryJob = launch { authRepo.recoverPendingLogoutIfNeeded() }
        logoutJob.join()
        recoveryJob.join()

        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertNull(storage.token)
        assertTrue(db.localUserDao().getAll().isEmpty())
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
    }
}
