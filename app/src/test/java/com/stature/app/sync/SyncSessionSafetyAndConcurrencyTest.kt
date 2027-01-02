package com.stature.app.sync

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.DaoFixtures
import com.stature.app.data.local.database.ForeignKeyCallback
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.SyncStateEntity
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.data.remote.api.NetworkErrorMapper
import com.stature.app.data.remote.api.RegionApiService
import com.stature.app.data.remote.api.SyncApiService
import com.stature.app.data.remote.dto.PullChildDto
import com.stature.app.data.remote.dto.PullChildrenResponseDto
import com.stature.app.data.remote.dto.PushChildResultDto
import com.stature.app.data.remote.dto.PushResultsDto
import com.stature.app.data.remote.dto.PushSyncRequestDto
import com.stature.app.data.remote.dto.PushSyncResponseDto
import com.stature.app.data.remote.dto.RegionDataDto
import com.stature.app.data.remote.dto.RegionResponseDto
import com.stature.app.data.remote.interceptor.SecureTokenProvider
import com.stature.app.data.remote.interceptor.SessionInvalidatedException
import com.stature.app.data.remote.interceptor.SessionRequestTag
import com.stature.app.data.remote.interceptor.TokenInterceptor
import com.stature.app.data.repository.AdministrativeRegionRepositoryImpl
import com.stature.app.data.repository.ChildRepositoryImpl
import com.stature.app.data.repository.LocalUserRepositoryImpl
import com.stature.app.data.repository.ScreeningRepositoryImpl
import com.stature.app.data.repository.SessionRepositoryImpl
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.data.session.SessionTransitionState
import com.stature.app.data.sync.SyncManager
import com.stature.app.data.sync.SyncResult
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.data.sync.UNIQUE_ONE_TIME_SYNC_WORK_NAME
import com.stature.app.data.sync.UNIQUE_PERIODIC_SYNC_WORK_NAME
import com.stature.app.domain.model.SessionAuthContext
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.repository.UserPreferencesRepository
import com.stature.app.domain.usecase.CheckOperationalSyncPrerequisiteUseCase
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetPrivacyConsentUseCase
import com.stature.app.domain.usecase.PullSyncUseCase
import com.stature.app.domain.usecase.PushSyncUseCase
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import com.stature.app.navigation.AppEntryViewModel
import com.stature.app.navigation.AppStartupState
import com.stature.app.session.FakeClock
import com.stature.app.session.FakeSessionStorage
import com.stature.app.session.MainDispatcherRule
import com.stature.app.session.TEST_BASE_TIME
import com.stature.app.session.TEST_EXPIRES_AT
import com.stature.app.session.TEST_OTHER_USER_ID
import com.stature.app.session.TEST_USER_ID
import com.stature.app.session.testDispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SyncSessionSafetyAndConcurrencyTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: StatureDatabase
    private lateinit var workManager: WorkManager
    private lateinit var syncScheduler: SyncScheduler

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
        runCatching {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
        workManager = WorkManager.getInstance(context)
        workManager.cancelAllWork()
        syncScheduler = SyncScheduler(workManager)
    }

    @After
    fun tearDown() {
        workManager.cancelAllWork()
        db.close()
    }

    private suspend fun seedUserAndPendingChild() {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village),
        )
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
        db.childDao().insert(
            DaoFixtures.childEntity(
                childId = "child-sync-1",
                name = "Anak Sync",
                syncStatus = SyncStatus.PENDING,
                pendingChangeId = "pci-sync-1",
            ),
        )
    }

    private fun fakeChain(request: Request, onProceed: (Request) -> Unit = {}): Interceptor.Chain =
        object : Interceptor.Chain {
            override fun request(): Request = request
            override fun proceed(request: Request): Response {
                onProceed(request)
                return Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }

            override fun connection(): Connection? = null
            override fun call(): Call = error("unused")
            override fun connectTimeoutMillis(): Int = 1000
            override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
            override fun readTimeoutMillis(): Int = 1000
            override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
            override fun writeTimeoutMillis(): Int = 1000
            override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        }

    @Test
    fun `TokenInterceptor blocks stale worker from using new account token and maps to Unauthorized`() = runTest {
        val storage = FakeSessionStorage(
            initialToken = "token-user-a",
            initialUserId = TEST_USER_ID,
            initialGeneration = 1L,
        )
        val clock = FakeClock(TEST_BASE_TIME)
        val interceptor = TokenInterceptor(SecureTokenProvider(storage, clock))

        var sentAuth: String? = null
        val reqA = Request.Builder()
            .url("https://example.test/api/v1/sync/push")
            .tag(SessionRequestTag::class.java, SessionRequestTag(generation = 1L, userId = TEST_USER_ID))
            .build()
        interceptor.intercept(fakeChain(reqA) { sentAuth = it.header("Authorization") })
        assertEquals("Bearer token-user-a", sentAuth)

        storage.beginLogoutTransition()
        storage.clearCredentials()
        storage.completeLogoutTransition()
        val genB = storage.beginLoginTransition(storage.generation, "token-user-b", TEST_EXPIRES_AT.toString(), TEST_OTHER_USER_ID)!!
        storage.completeLoginTransition(genB, TEST_OTHER_USER_ID)

        var proceeded = false
        val thrown = runCatching {
            interceptor.intercept(fakeChain(reqA) { proceeded = true })
        }.exceptionOrNull()
        assertTrue(thrown is SessionInvalidatedException)
        assertTrue(!proceeded)

        val mapped = NetworkErrorMapper.safeCall<Unit> { throw thrown!! }
        assertTrue(mapped is AppResult.Failure && mapped.error is NetworkError.Unauthorized)
    }

    @Test
    fun `TokenInterceptor never attaches stale bearer token to auth login`() {
        val storage = FakeSessionStorage(initialToken = "old-token", initialUserId = TEST_USER_ID)
        val interceptor = TokenInterceptor(SecureTokenProvider(storage, FakeClock(TEST_BASE_TIME)))
        val loginReq = Request.Builder().url("https://example.test/api/v1/auth/login").build()
        var sentAuth: String? = "initial"
        interceptor.intercept(fakeChain(loginReq) { sentAuth = it.header("Authorization") })
        assertNull(sentAuth)
    }

    @Test
    fun `PushSyncUseCase ignores stale response after session transition and reverts SYNCING to PENDING`() = runTest {
        seedUserAndPendingChild()
        val storage = FakeSessionStorage(initialToken = "tok-a", initialUserId = TEST_USER_ID, initialGeneration = 5L)
        val clock = FakeClock(TEST_BASE_TIME)
        val responseGate = CompletableDeferred<retrofit2.Response<PushSyncResponseDto>>()
        val capturedTags = mutableListOf<SessionRequestTag>()

        val api = object : SyncApiService {
            override suspend fun pushSync(
                request: PushSyncRequestDto,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PushSyncResponseDto> {
                capturedTags.add(expectedSession)
                return responseGate.await()
            }

            override suspend fun pullChildren(
                cursor: String?,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PullChildrenResponseDto> = error("unused")
        }

        val childRepo = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db)
        val screeningRepo = ScreeningRepositoryImpl(db.screeningDao())
        val pushUseCase = PushSyncUseCase(
            syncApiService = api,
            childDao = db.childDao(),
            screeningDao = db.screeningDao(),
            localUserDao = db.localUserDao(),
            childRepository = childRepo,
            screeningRepository = screeningRepo,
            sessionRepository = SessionRepositoryImpl(storage),
            commitBarrier = SessionCommitBarrier(),
            clock = clock,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        val resultDeferred = CompletableDeferred<AppResult<*, NetworkError>>()
        launch {
            resultDeferred.complete(pushUseCase(SessionAuthContext(generation = 5L, userId = TEST_USER_ID)))
        }
        runCurrent()

        assertEquals(SyncStatus.SYNCING, db.childDao().getById("child-sync-1")?.syncStatus)
        assertEquals(SessionRequestTag(5L, TEST_USER_ID), capturedTags.single())

        storage.beginLogoutTransition()
        responseGate.complete(
            retrofit2.Response.success(
                PushSyncResponseDto(
                    results = PushResultsDto(
                        children = listOf(
                            PushChildResultDto(
                                entityId = "child-sync-1",
                                changeId = "pci-sync-1",
                                receiptStatus = "ACCEPTED",
                                serverVersion = 9L,
                            ),
                        ),
                    ),
                ),
            ),
        )
        runCurrent()

        val result = resultDeferred.await()
        assertTrue(result is AppResult.Failure && result.error is NetworkError.Unauthorized)
        val childAfter = db.childDao().getById("child-sync-1")!!
        assertEquals(SyncStatus.PENDING, childAfter.syncStatus)
        assertEquals(0, childAfter.syncAttemptCount)
        assertEquals(0L, childAfter.serverVersion ?: 0L)
    }

    @Test
    fun `PullSyncUseCase ignores stale response after session change without mutating DB or cursor`() = runTest {
        seedUserAndPendingChild()
        db.syncStateDao().upsert(SyncStateEntity("CHILDREN", "cursor-old", TEST_BASE_TIME.toString()))
        val storage = FakeSessionStorage(initialToken = "tok-a", initialUserId = TEST_USER_ID, initialGeneration = 2L)
        val clock = FakeClock(TEST_BASE_TIME)
        val pullGate = CompletableDeferred<retrofit2.Response<PullChildrenResponseDto>>()

        val api = object : SyncApiService {
            override suspend fun pushSync(
                request: PushSyncRequestDto,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PushSyncResponseDto> = error("unused")

            override suspend fun pullChildren(
                cursor: String?,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PullChildrenResponseDto> = pullGate.await()
        }

        val childRepo = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db)
        val pullUseCase = PullSyncUseCase(
            syncApiService = api,
            database = db,
            childDao = db.childDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            childRepository = childRepo,
            sessionRepository = SessionRepositoryImpl(storage),
            commitBarrier = SessionCommitBarrier(),
            clock = clock,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        val resultDeferred = CompletableDeferred<AppResult<*, NetworkError>>()
        launch {
            resultDeferred.complete(pullUseCase(SessionAuthContext(generation = 2L, userId = TEST_USER_ID)))
        }
        runCurrent()

        val genB = storage.beginLoginTransition(storage.generation, "tok-b", TEST_EXPIRES_AT.toString(), TEST_OTHER_USER_ID)!!
        storage.completeLoginTransition(genB, TEST_OTHER_USER_ID)
        pullGate.complete(
            retrofit2.Response.success(
                PullChildrenResponseDto(
                    data = listOf(
                        PullChildDto(
                            childId = "child-new-from-stale-pull",
                            name = "Stale Child",
                            dateOfBirth = "2024-01-01",
                            gender = "MALE",
                            address = "Jl. Stale",
                            recordStatus = "ACTIVE",
                            updatedAt = TEST_BASE_TIME.toString(),
                            serverVersion = 3L,
                        ),
                    ),
                    nextCursor = "cursor-new",
                    hasMore = false,
                ),
            ),
        )
        runCurrent()

        val result = resultDeferred.await()
        assertTrue(result is AppResult.Failure && result.error is NetworkError.Unauthorized)
        assertNull(db.childDao().getById("child-new-from-stale-pull"))
        assertEquals("cursor-old", db.syncStateDao().getByKey("CHILDREN")?.pullCursor)
    }

    @Test
    fun `SyncManager refuses API calls in OfflineGracePeriod Expired Unauthenticated and prevents duplicates`() = runTest {
        seedUserAndPendingChild()
        val storage = FakeSessionStorage(initialToken = "tok", initialUserId = TEST_USER_ID, initialGeneration = 1L)
        val clock = FakeClock(TEST_EXPIRES_AT.plus(Duration.ofDays(2)))
        val pushGate = CompletableDeferred<retrofit2.Response<PushSyncResponseDto>>()
        var pushCalls = 0
        var pullCalls = 0

        val api = object : SyncApiService {
            override suspend fun pushSync(
                request: PushSyncRequestDto,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PushSyncResponseDto> {
                pushCalls++
                return pushGate.await()
            }

            override suspend fun pullChildren(
                cursor: String?,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PullChildrenResponseDto> {
                pullCalls++
                return retrofit2.Response.success(PullChildrenResponseDto(emptyList(), null, false))
            }
        }

        val sessionRepo = SessionRepositoryImpl(storage)
        val localUserRepo = LocalUserRepositoryImpl(db.localUserDao(), db.administrativeRegionDao(), db, syncScheduler)
        val regionRepo = AdministrativeRegionRepositoryImpl(db.administrativeRegionDao())
        val prefsRepo = object : UserPreferencesRepository {
            override fun isPrivacyConsentAccepted(userId: String): Flow<Boolean> = MutableStateFlow(true)
            override suspend fun getPrivacyConsentAccepted(userId: String): Boolean = true
            override suspend fun setPrivacyConsentAccepted(userId: String, accepted: Boolean) {}
        }
        val checkPrereq = CheckOperationalSyncPrerequisiteUseCase(
            checkSessionUseCase = CheckSessionUseCase(sessionRepo, localUserRepo, clock),
            getPrivacyConsentUseCase = GetPrivacyConsentUseCase(prefsRepo),
            administrativeRegionRepository = regionRepo,
            sessionRepository = sessionRepo,
        )
        val barrier = SessionCommitBarrier()
        val childRepo = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db)
        val screeningRepo = ScreeningRepositoryImpl(db.screeningDao())
        val dispatchers = testDispatchers(mainDispatcherRule.testDispatcher)
        val manager = SyncManager(
            pushSyncUseCase = PushSyncUseCase(api, db.childDao(), db.screeningDao(), db.localUserDao(), childRepo, screeningRepo, sessionRepo, barrier, clock, dispatchers),
            pullSyncUseCase = PullSyncUseCase(api, db, db.childDao(), db.localUserDao(), db.syncStateDao(), childRepo, sessionRepo, barrier, clock, dispatchers),
            localUserDao = db.localUserDao(),
            sessionRepository = sessionRepo,
            checkOperationalSyncPrerequisiteUseCase = checkPrereq,
            commitBarrier = barrier,
            childDao = db.childDao(),
            screeningDao = db.screeningDao(),
            pendingServerChangeDao = db.pendingServerChangeDao(),
            database = db,
            clock = clock,
            dispatchers = dispatchers,
        )

        assertTrue(manager.sync() is SyncResult.Failure)
        clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
        assertTrue(manager.sync() is SyncResult.Failure)
        clock.current = TEST_BASE_TIME
        storage.beginLogoutTransition()
        assertTrue(manager.sync() is SyncResult.Failure)
        assertEquals(0, pushCalls)
        assertEquals(0, pullCalls)

        storage.completeLogoutTransition()
        val firstResult = CompletableDeferred<SyncResult>()
        launch { firstResult.complete(manager.sync()) }
        runCurrent()
        assertEquals(1, pushCalls)
        assertTrue(manager.sync() is SyncResult.AlreadyRunning)

        storage.beginLogoutTransition()
        pushGate.complete(retrofit2.Response.success(PushSyncResponseDto(PushResultsDto())))
        runCurrent()
        assertTrue(firstResult.await() is SyncResult.Failure)
        assertEquals(0, pullCalls)
    }

    @Test
    fun `OF-09 AppEntryViewModel schedules sync only on Active and recovers pending logout on startup`() = runTest {
        seedUserAndPendingChild()
        val storage = FakeSessionStorage(initialToken = "tok", initialUserId = TEST_USER_ID, initialGeneration = 1L)
        val clock = FakeClock(TEST_EXPIRES_AT.plus(Duration.ofDays(2)))
        val sessionRepo = SessionRepositoryImpl(storage)
        val localUserRepo = LocalUserRepositoryImpl(db.localUserDao(), db.administrativeRegionDao(), db, syncScheduler)
        val regionRepo = AdministrativeRegionRepositoryImpl(db.administrativeRegionDao())
        val checkSession = CheckSessionUseCase(sessionRepo, localUserRepo, clock)
        val dispatchers = testDispatchers(mainDispatcherRule.testDispatcher)

        val prefsRepo = object : UserPreferencesRepository {
            override fun isPrivacyConsentAccepted(userId: String): Flow<Boolean> = MutableStateFlow(true)
            override suspend fun getPrivacyConsentAccepted(userId: String): Boolean = true
            override suspend fun setPrivacyConsentAccepted(userId: String, accepted: Boolean) {}
        }
        val checkPrereq = CheckOperationalSyncPrerequisiteUseCase(
            checkSessionUseCase = checkSession,
            getPrivacyConsentUseCase = GetPrivacyConsentUseCase(prefsRepo),
            administrativeRegionRepository = regionRepo,
            sessionRepository = sessionRepo,
        )
        val regionApi = object : RegionApiService {
            override suspend fun getRegions(
                version: String?,
                expectedSession: SessionRequestTag?,
            ): retrofit2.Response<RegionResponseDto> =
                retrofit2.Response.success(RegionResponseDto(RegionDataDto(version = "v1", upToDate = true, regions = null), "ok", 200))
        }
        var recoveryCalls = 0
        val authRepo = object : AuthRepository {
            override suspend fun login(email: String, password: String) = error("unused")
            override suspend fun confirmAccountSwitch(confirmationId: String) = error("unused")
            override fun cancelAccountSwitch(confirmationId: String) = Unit
            override suspend fun confirmWorkRegionChange(confirmationId: String) = error("unused")
            override fun cancelWorkRegionChange(confirmationId: String) = Unit
            override suspend fun logout() {}
            override suspend fun recoverPendingLogoutIfNeeded(): Boolean {
                if (storage.transitionState == SessionTransitionState.LOGOUT_IN_PROGRESS) {
                    recoveryCalls++
                    storage.clearCredentials()
                    storage.completeLogoutTransition()
                    db.localUserDao().deleteAll()
                    return true
                }
                return false
            }
        }

        val vm = AppEntryViewModel(
            checkSessionUseCase = checkSession,
            checkOperationalSyncPrerequisiteUseCase = checkPrereq,
            authRepository = authRepo,
            getPrivacyConsentUseCase = GetPrivacyConsentUseCase(prefsRepo),
            syncAdministrativeRegionsUseCase = SyncAdministrativeRegionsUseCase(regionApi, db, db.administrativeRegionDao(), db.localUserDao(), db.syncStateDao(), sessionRepo, SessionCommitBarrier(), dispatchers),
            syncScheduler = syncScheduler,
            dispatchers = dispatchers,
        )
        advanceUntilIdle()

        assertEquals(AppStartupState.Ready, vm.startupState.value)
        assertTrue(activePeriodicWorkCount() == 0)

        vm.onAppForeground()
        advanceUntilIdle()
        assertTrue(activeOneTimeWorkCount() == 0)

        clock.current = TEST_BASE_TIME
        vm.checkStartupState()
        advanceUntilIdle()
        assertEquals(AppStartupState.Ready, vm.startupState.value)
        assertTrue(activePeriodicWorkCount() >= 1)

        storage.beginLogoutTransition()
        val restartedVm = AppEntryViewModel(
            checkSessionUseCase = checkSession,
            checkOperationalSyncPrerequisiteUseCase = checkPrereq,
            authRepository = authRepo,
            getPrivacyConsentUseCase = GetPrivacyConsentUseCase(prefsRepo),
            syncAdministrativeRegionsUseCase = SyncAdministrativeRegionsUseCase(regionApi, db, db.administrativeRegionDao(), db.localUserDao(), db.syncStateDao(), sessionRepo, SessionCommitBarrier(), dispatchers),
            syncScheduler = syncScheduler,
            dispatchers = dispatchers,
        )
        advanceUntilIdle()
        assertEquals(1, recoveryCalls)
        assertEquals(AppStartupState.Unauthenticated, restartedVm.startupState.value)
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertEquals(0, activePeriodicWorkCount())
    }

    @Test
    fun `AC13 pull does not overwrite PENDING SYNCING and FAILED local profiles and saves conflict snapshots`() = runTest {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village),
        )
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))

        val pendingLocal = DaoFixtures.childEntity(
            childId = "c-pending",
            name = "Lokal Pending",
            address = "Jl. Lokal 1",
            syncStatus = SyncStatus.PENDING,
            pendingChangeId = "pci-pending",
        ).copy(serverVersion = 1L, lastSyncError = null, syncAttemptCount = 0)
        val syncingLocal = DaoFixtures.childEntity(
            childId = "c-syncing",
            name = "Lokal Syncing",
            address = "Jl. Lokal 2",
            syncStatus = SyncStatus.SYNCING,
            pendingChangeId = "pci-syncing",
        ).copy(serverVersion = 1L, lastSyncError = null, syncAttemptCount = 1)
        val failedLocal = DaoFixtures.childEntity(
            childId = "c-failed",
            name = "Lokal Failed",
            address = "Jl. Lokal 3",
            syncStatus = SyncStatus.FAILED,
            pendingChangeId = "pci-failed",
        ).copy(serverVersion = 1L, lastSyncError = "RETRY_EXHAUSTED", syncAttemptCount = 5)

        db.childDao().insert(pendingLocal)
        db.childDao().insert(syncingLocal)
        db.childDao().insert(failedLocal)

        val storage = FakeSessionStorage(initialToken = "tok-a", initialUserId = TEST_USER_ID)
        val sessionRepo = SessionRepositoryImpl(storage)
        val serverUpdatedAt = "2026-11-11T10:00:00Z"
        val api = object : SyncApiService {
            override suspend fun pushSync(request: PushSyncRequestDto, expectedSession: SessionRequestTag): retrofit2.Response<PushSyncResponseDto> =
                error("unused")

            override suspend fun pullChildren(cursor: String?, limit: Int, expectedSession: SessionRequestTag): retrofit2.Response<PullChildrenResponseDto> =
                retrofit2.Response.success(
                    PullChildrenResponseDto(
                        data = listOf(
                            PullChildDto("c-pending", "Server Pending", "2024-02-02", "FEMALE", "Jl. Server 1", "INACTIVE", serverUpdatedAt, 2L),
                            PullChildDto("c-syncing", "Server Syncing", "2024-03-03", "FEMALE", "Jl. Server 2", "INACTIVE", serverUpdatedAt, 2L),
                            PullChildDto("c-failed", "Server Failed", "2024-04-04", "FEMALE", "Jl. Server 3", "INACTIVE", serverUpdatedAt, 2L),
                        ),
                        nextCursor = "cur-after-conflict",
                        hasMore = false,
                    ),
                )
        }

        val pullUseCase = PullSyncUseCase(
            syncApiService = api,
            database = db,
            childDao = db.childDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            childRepository = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db),
            sessionRepository = sessionRepo,
            commitBarrier = SessionCommitBarrier(),
            clock = FakeClock(TEST_BASE_TIME),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        val result = pullUseCase()
        assertTrue(result is AppResult.Success)
        val summary = (result as AppResult.Success).value
        assertEquals(3, summary.totalPulledProfilesCount)
        assertEquals(0, summary.appliedSyncedProfilesCount)
        assertEquals(3, summary.pendingServerChangesCount)

        listOf(
            pendingLocal to ("Server Pending" to "Jl. Server 1"),
            syncingLocal to ("Server Syncing" to "Jl. Server 2"),
            failedLocal to ("Server Failed" to "Jl. Server 3"),
        ).forEach { (original, expectedServer) ->
            val actual = db.childDao().getById(original.childId)
            assertEquals(original.name, actual?.name)
            assertEquals(original.dateOfBirth, actual?.dateOfBirth)
            assertEquals(original.gender, actual?.gender)
            assertEquals(original.address, actual?.address)
            assertEquals(original.recordStatus, actual?.recordStatus)
            assertEquals(original.serverVersion, actual?.serverVersion)
            assertEquals(original.pendingChangeId, actual?.pendingChangeId)
            assertEquals(SyncStatus.CONFLICT, actual?.syncStatus)
            assertEquals("PULL_CONFLICT", actual?.lastSyncError)

            val snapshot = db.pendingServerChangeDao().getByChildId(original.childId)
            assertEquals(expectedServer.first, snapshot?.name)
            assertEquals(expectedServer.second, snapshot?.address)
            assertEquals(com.stature.app.data.local.entity.RecordStatus.INACTIVE, snapshot?.recordStatus)
            assertEquals(2L, snapshot?.serverVersion)
            assertEquals(serverUpdatedAt, snapshot?.serverUpdatedAt)
        }
        assertEquals("cur-after-conflict", db.syncStateDao().getByKey("CHILDREN")?.pullCursor)
    }

    @Test
    fun `AC12 pull updates SYNCED profile including INACTIVE status while preserving screening history`() = runTest {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village),
        )
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))

        val syncedChild = DaoFixtures.childEntity(
            childId = "c-synced-1",
            name = "Nama Lama",
            address = "Jl. Lama",
            recordStatus = com.stature.app.data.local.entity.RecordStatus.ACTIVE,
            syncStatus = SyncStatus.SYNCED,
            pendingChangeId = null,
        ).copy(serverVersion = 1L)
        db.childDao().insert(syncedChild)
        val existingScreening = DaoFixtures.screeningEntity(
            screeningId = "s-hist-1",
            childId = "c-synced-1",
            syncStatus = SyncStatus.SYNCED,
        )
        db.screeningDao().insert(existingScreening)

        val storage = FakeSessionStorage(initialToken = "tok-a", initialUserId = TEST_USER_ID)
        val sessionRepo = SessionRepositoryImpl(storage)
        val serverUpdatedAt = "2026-11-11T11:00:00Z"
        val api = object : SyncApiService {
            override suspend fun pushSync(request: PushSyncRequestDto, expectedSession: SessionRequestTag): retrofit2.Response<PushSyncResponseDto> =
                error("unused")

            override suspend fun pullChildren(cursor: String?, limit: Int, expectedSession: SessionRequestTag): retrofit2.Response<PullChildrenResponseDto> =
                retrofit2.Response.success(
                    PullChildrenResponseDto(
                        data = listOf(
                            PullChildDto("c-synced-1", "Nama Baru Admin", "2023-05-10", "MALE", "Jl. Baru Admin", "INACTIVE", serverUpdatedAt, 2L),
                        ),
                        nextCursor = "cur-inact",
                        hasMore = false,
                    ),
                )
        }

        val pullUseCase = PullSyncUseCase(
            syncApiService = api,
            database = db,
            childDao = db.childDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            childRepository = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db),
            sessionRepository = sessionRepo,
            commitBarrier = SessionCommitBarrier(),
            clock = FakeClock(TEST_BASE_TIME),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        val result = pullUseCase()
        assertTrue(result is AppResult.Success)
        val summary = (result as AppResult.Success).value
        assertEquals(1, summary.appliedSyncedProfilesCount)
        assertEquals(0, summary.pendingServerChangesCount)

        val updatedChild = db.childDao().getById("c-synced-1")
        assertEquals("Nama Baru Admin", updatedChild?.name)
        assertEquals("Jl. Baru Admin", updatedChild?.address)
        assertEquals(com.stature.app.data.local.entity.RecordStatus.INACTIVE, updatedChild?.recordStatus)
        assertEquals(SyncStatus.SYNCED, updatedChild?.syncStatus)
        assertEquals(2L, updatedChild?.serverVersion)
        assertNull(updatedChild?.pendingChangeId)
        assertEquals(0, db.pendingServerChangeDao().count())

        val retainedScreening = db.screeningDao().getById("s-hist-1")
        assertEquals(existingScreening, retainedScreening)
        assertEquals("cur-inact", db.syncStateDao().getByKey("CHILDREN")?.pullCursor)
    }

    private fun activePeriodicWorkCount(): Int =
        workManager.getWorkInfosForUniqueWork(UNIQUE_PERIODIC_SYNC_WORK_NAME).get()
            .count { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }

    private fun activeOneTimeWorkCount(): Int =
        workManager.getWorkInfosForUniqueWork(UNIQUE_ONE_TIME_SYNC_WORK_NAME).get()
            .count { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
}
