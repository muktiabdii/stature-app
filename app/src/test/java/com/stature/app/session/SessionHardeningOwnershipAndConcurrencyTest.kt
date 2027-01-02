package com.stature.app.session

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.DaoFixtures
import com.stature.app.data.local.database.ForeignKeyCallback
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.SyncStateEntity
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.remote.api.AuthApiService
import com.stature.app.data.remote.dto.AuthUserDto
import com.stature.app.data.remote.dto.LoginDataDto
import com.stature.app.data.remote.dto.LoginRequestDto
import com.stature.app.data.remote.dto.LoginResponseDto
import com.stature.app.data.repository.AuthRepositoryImpl
import com.stature.app.data.repository.LocalUserRepositoryImpl
import com.stature.app.data.repository.SessionRepositoryImpl
import com.stature.app.data.repository.UnsyncedAccountDataSummary
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.data.session.SessionTransitionState
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.CreateChildUseCase
import com.stature.app.domain.usecase.EditChildUseCase
import com.stature.app.domain.usecase.PerformScreeningUseCase
import com.stature.app.domain.usecase.ScreeningLocationInput
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
 * Automated regression test untuk Checkpoint 7.2B.1:
 * - OF-14: Durable data ownership guard pasca-logout (PENDING/FAILED/CONFLICT, SYNCED, sync_state,
 *   legacy unknown owner, empty DB, persist failure).
 * - OF-17: Fail-closed legacy session (`session_user_id == null`).
 * - OF-18: Concurrent login/logout/recovery, partial login, conditional rollback, commit failure.
 * - Gap existing: Create/Edit/PerformScreening tidak memicu syncTrigger saat OfflineGracePeriod.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SessionHardeningOwnershipAndConcurrencyTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: StatureDatabase
    private lateinit var localUserRepo: LocalUserRepositoryImpl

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
        localUserRepo = LocalUserRepositoryImpl(
            localUserDao = db.localUserDao(),
            regionDao = db.administrativeRegionDao(),
            database = db,
            syncScheduler = SyncScheduler(WorkManager.getInstance(context)),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun loginResponse(userId: String): Response<LoginResponseDto> = Response.success(
        LoginResponseDto(
            data = LoginDataDto(
                accessToken = "tok-$userId",
                expiresAt = TEST_EXPIRES_AT.toString(),
                user = AuthUserDto(
                    userId = userId,
                    name = "Nakes $userId",
                    email = "$userId@example.id",
                    role = "NAKES",
                    workRegionCode = DaoFixtures.village.regionCode,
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
        localUserOverride: com.stature.app.domain.repository.LocalUserRepository = localUserRepo,
    ) = AuthRepositoryImpl(
        authApiService = api,
        sessionStorage = storage,
        localUserRepository = localUserOverride,
        commitBarrier = barrier,
        dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        hasOperationalData = {
            db.childDao().count() > 0 ||
                db.screeningDao().count() > 0 ||
                db.pendingServerChangeDao().count() > 0 ||
                db.syncStateDao().getByKey("CHILDREN") != null
        },
        readUnsyncedSummary = {
            UnsyncedAccountDataSummary(
                unsyncedChildrenCount = db.childDao().countUnsynced(),
                unsyncedScreeningsCount = db.screeningDao().countUnsynced(),
                pendingServerChangesCount = db.pendingServerChangeDao().count(),
            )
        },
        cleanupAccountScopedCache = {
            db.pendingServerChangeDao().deleteAll()
            db.screeningDao().deleteAll()
            db.childDao().deleteAll()
            db.syncStateDao().deleteByKey("CHILDREN")
            db.localUserDao().deleteAll()
        },
        cancelAllSyncWork = {},
    )

    private suspend fun seedRegions() {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village),
        )
    }

    @Test
    fun `OF-14 account B blocked after account A logs out with PENDING FAILED CONFLICT or SYNCED data`() = runTest {
        seedRegions()
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto): Response<LoginResponseDto> =
                loginResponse(if (request.email.startsWith("a")) TEST_USER_ID else TEST_OTHER_USER_ID)
        }
        val storage = FakeSessionStorage(initialToken = null, initialExpiresAt = null, initialUserId = null, initialGeneration = 0L)
        val authRepo = createAuthRepo(api, storage)

        // Fresh empty operational DB establishes ownership for Account A
        assertTrue(authRepo.login("a@example.id", "pw") is AppResult.Success)
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)

        // Test with PENDING/FAILED/CONFLICT
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-p", syncStatus = SyncStatus.PENDING))
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-f", syncStatus = SyncStatus.FAILED))
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-c", syncStatus = SyncStatus.CONFLICT))
        authRepo.logout()
        assertTrue(db.localUserDao().getAll().isEmpty())
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)

        // Simulated process recreation
        val recreatedAuth = createAuthRepo(api, storage)
        val blockedResult = recreatedAuth.login("b@example.id", "pw")
        assertTrue(blockedResult is AppResult.Failure && blockedResult.error is LoginError.AccountSwitchBlocked)
        assertEquals(3, ((blockedResult as AppResult.Failure).error as LoginError.AccountSwitchBlocked).unsyncedCount)
        assertNull(storage.token)
        assertTrue(db.localUserDao().getAll().isEmpty())

        // Same-account login A succeeds and preserves data
        assertTrue(recreatedAuth.login("a@example.id", "pw") is AppResult.Success)
        assertEquals(3, db.childDao().count())

        // Now mark all data SYNCED only -> Account B requires explicit confirmation (7.2C)
        db.childDao().markSynced("c-p", SyncStatus.SYNCED, TEST_BASE_TIME.toString(), 1L)
        db.childDao().markSynced("c-f", SyncStatus.SYNCED, TEST_BASE_TIME.toString(), 1L)
        db.childDao().markSynced("c-c", SyncStatus.SYNCED, TEST_BASE_TIME.toString(), 1L)
        recreatedAuth.logout()
        val confirmResult = recreatedAuth.login("b@example.id", "pw")
        assertTrue(confirmResult is AppResult.Failure && confirmResult.error is LoginError.AccountSwitchConfirmationRequired)
        assertNull(storage.token)
        assertEquals(3, db.childDao().count())
    }

    @Test
    fun `OF-14 sync_state CHILDREN cursor alone blocks different account and legacy unknown data is not claimed`() = runTest {
        seedRegions()
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto): Response<LoginResponseDto> =
                loginResponse(TEST_OTHER_USER_ID)
        }
        val storage = FakeSessionStorage(initialToken = null, initialExpiresAt = null, initialUserId = null, initialGeneration = 0L)
        val authRepo = createAuthRepo(api, storage)

        // Only sync_state CHILDREN exists (no children/screenings) with unknown owner -> UNVERIFIED
        db.syncStateDao().upsert(SyncStateEntity("CHILDREN", "cursor-secret", TEST_BASE_TIME.toString()))
        assertEquals(AppResult.Failure(LoginError.UnverifiedLegacyData), authRepo.login("b@example.id", "pw"))
        assertEquals(DataOwnershipState.UNVERIFIED, storage.dataOwnership.state)
        assertNull(storage.token)
        assertNotNull(db.syncStateDao().getByKey("CHILDREN"))
    }

    @Test
    fun `OF-14 ownership persistence failure aborts logout before deleting local_user`() = runTest {
        seedRegions()
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-1", syncStatus = SyncStatus.PENDING))
        val storage = FakeSessionStorage(initialToken = "tok-a", initialUserId = TEST_USER_ID).apply {
            persistOwnershipCommitResult = false
        }
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto): Response<LoginResponseDto> = loginResponse(TEST_USER_ID)
            },
            storage = storage,
        )

        assertNotNull(runCatching { authRepo.logout() }.exceptionOrNull())
        assertEquals(1, db.localUserDao().getAll().size)
        assertNotNull(storage.token)
    }

    @Test
    fun `OF-17 legacy null userId and corrupted credentials fail closed without deleting data or ownership`() = runTest {
        seedRegions()
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-legacy", syncStatus = SyncStatus.PENDING))

        val storage = FakeSessionStorage(
            initialToken = "tok-legacy",
            initialUserId = null,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialCorrupted = true,
        )
        val checkSession = CheckSessionUseCase(SessionRepositoryImpl(storage), localUserRepo, FakeClock(TEST_BASE_TIME))
        assertEquals(SessionStatus.Unauthenticated, checkSession())
        // Read path did NOT call invalidateCorruptedSession
        assertEquals(0, storage.invalidateCorruptedCallCount)

        // Recovery on IO clears corrupted credentials, bumps gen, keeps ownership & operational data
        val prevGen = storage.generation
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto): Response<LoginResponseDto> = loginResponse(TEST_USER_ID)
            },
            storage = storage,
        )
        assertTrue(authRepo.recoverPendingLogoutIfNeeded())
        assertEquals(1, storage.invalidateCorruptedCallCount)
        assertTrue(storage.generation > prevGen)
        assertNull(storage.token)
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
        assertNotNull(db.childDao().getById("c-legacy"))
    }

    @Test
    fun `OF-18 stale login response arriving after logout cannot reactivate session`() = runTest {
        seedRegions()
        val loginGate = CompletableDeferred<Response<LoginResponseDto>>()
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto): Response<LoginResponseDto> = loginGate.await()
        }
        val storage = FakeSessionStorage(initialToken = null, initialExpiresAt = null, initialUserId = null, initialGeneration = 1L)
        val authRepo = createAuthRepo(api, storage)

        val loginResult = CompletableDeferred<AppResult<*, LoginError>>()
        launch { loginResult.complete(authRepo.login("a@example.id", "pw")) }
        runCurrent()

        // Logout completes while login HTTP is in-flight (generation advances, state back to IDLE)
        authRepo.logout()
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)

        // Stale login HTTP 200 arrives -> MUST be rejected because generation != startGeneration
        loginGate.complete(loginResponse(TEST_USER_ID))
        runCurrent()

        assertEquals(AppResult.Failure(LoginError.SessionRecoveryPending), loginResult.await())
        assertNull(storage.token)
        assertTrue(db.localUserDao().getAll().isEmpty())
    }

    @Test
    fun `OF-18 concurrent login A and login B never create token local_user mismatch`() = runTest {
        seedRegions()
        val gateA = CompletableDeferred<Response<LoginResponseDto>>()
        val gateB = CompletableDeferred<Response<LoginResponseDto>>()
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto): Response<LoginResponseDto> =
                if (request.email.startsWith("a")) gateA.await() else gateB.await()
        }
        val storage = FakeSessionStorage(initialToken = null, initialExpiresAt = null, initialUserId = null, initialGeneration = 0L)
        val authRepo = createAuthRepo(api, storage)

        val resA = CompletableDeferred<AppResult<*, LoginError>>()
        val resB = CompletableDeferred<AppResult<*, LoginError>>()
        launch { resA.complete(authRepo.login("a@example.id", "pw")) }
        launch { resB.complete(authRepo.login("b@example.id", "pw")) }
        runCurrent()

        gateA.complete(loginResponse(TEST_USER_ID))
        runCurrent()
        gateB.complete(loginResponse(TEST_OTHER_USER_ID))
        runCurrent()

        assertTrue(resA.await() is AppResult.Success)
        assertTrue(resB.await() is AppResult.Failure)
        assertEquals(TEST_USER_ID, storage.userId)
        assertEquals(listOf(TEST_USER_ID), db.localUserDao().getAll().map { it.userId })
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
    }

    @Test
    fun `OF-18 partial login rollback and recovery handle commit failures safely without clearing newer session`() = runTest {
        seedRegions()
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto): Response<LoginResponseDto> = loginResponse(TEST_USER_ID)
        }
        val storage = FakeSessionStorage(initialToken = null, initialExpiresAt = null, initialUserId = null, initialGeneration = 0L)
        storage.beginLoginCommitResult = false
        val authRepo = createAuthRepo(api, storage)

        // beginLoginTransition commit failure -> fail-closed LOGOUT_IN_PROGRESS
        assertTrue(authRepo.login("a@example.id", "pw") is AppResult.Failure)
        assertEquals(SessionTransitionState.LOGOUT_IN_PROGRESS, storage.transitionState)
        assertTrue(authRepo.recoverPendingLogoutIfNeeded())
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)

        // completeLoginTransition failure -> conditional rollback clears token and stays fail-closed until recovery
        storage.beginLoginCommitResult = true
        storage.completeLoginCommitResult = false
        assertTrue(authRepo.login("a@example.id", "pw") is AppResult.Failure)
        assertNull(storage.token)
        assertEquals(SessionTransitionState.LOGIN_IN_PROGRESS, storage.transitionState)
        assertTrue(authRepo.recoverPendingLogoutIfNeeded())
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)

        // Conditional clearCredentialsIfGeneration must NOT wipe a newer generation
        val genNew = storage.beginLoginTransition(storage.generation, "tok-new", TEST_EXPIRES_AT.toString(), TEST_USER_ID)!!
        assertTrue(!storage.clearCredentialsIfGeneration(genNew - 1L))
        assertEquals("tok-new", storage.token)
    }

    @Test
    fun `OF-09 create edit and screening do not trigger sync during OfflineGracePeriod`() = runTest {
        val sessionClock = FakeClock(TEST_EXPIRES_AT.plus(Duration.ofDays(2)))
        val appClock = FakeClock(TEST_BASE_TIME)
        val childRepo = FakeChildRepository(listOf(testChild()), appClock)
        val screeningRepo = FakeScreeningRepository(emptyList(), appClock)
        val syncTrigger = FakeSyncTrigger()
        val sessionRepo = FakeSessionRepository()
        val checkSession = CheckSessionUseCase(sessionRepo, FakeLocalUserRepository(), sessionClock)
        val gate = com.stature.app.domain.session.NoOpSessionCommitGate

        assertTrue(
            CreateChildUseCase(childRepo, checkSession, sessionRepo, syncTrigger, gate)(
                "Grace Child", "2025-01-01", Gender.MALE.name, "Jl. G", TEST_USER_ID, TEST_VILLAGE_CODE,
            ) is AppResult.Success,
        )
        assertTrue(
            EditChildUseCase(childRepo, checkSession, sessionRepo, syncTrigger, gate)(
                "child-1", "Grace Edit", "2025-05-10", Gender.FEMALE.name, "Jl. G", TEST_USER_ID,
            ) is AppResult.Success,
        )
        assertTrue(
            PerformScreeningUseCase(
                childRepository = childRepo,
                checkSessionUseCase = checkSession,
                sessionRepository = sessionRepo,
                administrativeRegionRepository = FakeAdministrativeRegionRepository(),
                screeningRepository = screeningRepo,
                stuntingClassifier = FakeStuntingClassifier(),
                syncTrigger = syncTrigger,
                clock = appClock,
                commitGate = gate,
            )("child-1", 80.0f, ScreeningLocationInput.Gps(-7.98, 112.63), customAgeMonths = 18) is AppResult.Success,
        )
        assertEquals(0, syncTrigger.triggerCount)
    }
}
