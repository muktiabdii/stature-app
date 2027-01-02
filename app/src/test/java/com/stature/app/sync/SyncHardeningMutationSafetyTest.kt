package com.stature.app.sync

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.DaoFixtures
import com.stature.app.data.local.database.ForeignKeyCallback
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.data.remote.api.SyncApiService
import com.stature.app.data.remote.dto.PullChildrenResponseDto
import com.stature.app.data.remote.dto.PushChildResultDto
import com.stature.app.data.remote.dto.PushResultsDto
import com.stature.app.data.remote.dto.PushSyncRequestDto
import com.stature.app.data.remote.dto.PushSyncResponseDto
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
import com.stature.app.data.sync.SyncManager
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.data.sync.SyncWorker
import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.SessionAuthContext
import com.stature.app.domain.model.SessionSnapshot
import com.stature.app.domain.repository.UserPreferencesRepository
import com.stature.app.domain.usecase.CheckOperationalSyncPrerequisiteUseCase
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetPrivacyConsentUseCase
import com.stature.app.domain.usecase.PullSyncUseCase
import com.stature.app.domain.usecase.PushSyncUseCase
import com.stature.app.session.FakeClock
import com.stature.app.session.FakeSessionStorage
import com.stature.app.session.MainDispatcherRule
import com.stature.app.session.TEST_BASE_TIME
import com.stature.app.session.TEST_EXPIRES_AT
import com.stature.app.session.TEST_USER_ID
import com.stature.app.session.testDispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.lang.reflect.Constructor
import java.time.Duration
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * Automated regression test untuk OF-15 & OF-16 (Checkpoint 7.2B.1):
 * - Request `/sync/` tanpa `SessionRequestTag` ditolak fail-closed.
 * - `SessionSnapshot.isActiveFor()` menolak `userId == null`.
 * - Conditional DAO update (`markSyncedIfMatching`, `handleTemporaryFailureIfMatching`,
 *   `revertSyncingToPendingIfMatching`) melindungi edit lokal baru & mengembalikan 0 row safely.
 * - `PushSyncUseCase` menghormati `SessionCommitBarrier` saat transisi sesi terjadi di tengah
 *   failure loop maupun sebelum DAO mutation.
 * - `SyncWorker.doWork()` menolak sesi non-`Active`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SyncHardeningMutationSafetyTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: StatureDatabase
    private lateinit var childRepo: ChildRepositoryImpl
    private lateinit var screeningRepo: ScreeningRepositoryImpl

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
        childRepo = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db)
        screeningRepo = ScreeningRepositoryImpl(db.screeningDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedUser() {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village),
        )
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
    }

    private fun fakeChain(request: Request): Interceptor.Chain = object : Interceptor.Chain {
        override fun request(): Request = request
        override fun proceed(request: Request): Response = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("{}".toResponseBody("application/json".toMediaType()))
            .build()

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
    fun `OF-15 TokenInterceptor rejects sync request without SessionRequestTag and null userId snapshot`() {
        val storage = FakeSessionStorage(initialToken = "tok", initialUserId = TEST_USER_ID)
        val interceptor = TokenInterceptor(SecureTokenProvider(storage, FakeClock(TEST_BASE_TIME)))

        val untaggedSyncReq = Request.Builder()
            .url("https://example.test/api/v1/sync/push")
            .build()
        assertTrue(
            runCatching { interceptor.intercept(fakeChain(untaggedSyncReq)) }.exceptionOrNull()
                is SessionInvalidatedException,
        )

        val nullUserSnapshot = SessionSnapshot(
            generation = 1L,
            token = "tok",
            expiresAt = TEST_EXPIRES_AT.toString(),
            userId = null,
        )
        assertFalse(nullUserSnapshot.isActiveFor(1L, TEST_USER_ID, TEST_BASE_TIME))
    }

    @Test
    fun `OF-16 conditional DAO updates protect concurrent edit and return false on zero affected rows`() = runTest {
        seedUser()
        db.childDao().insert(
            DaoFixtures.childEntity(
                childId = "child-race",
                name = "V1",
                syncStatus = SyncStatus.SYNCING,
                pendingChangeId = "pci-v1",
            ),
        )
        // Simulate concurrent local edit generating new pending_change_id and PENDING status
        db.childDao().updateChildWithSync(
            childId = "child-race",
            name = "V2 Edit",
            dateOfBirth = "2023-06-15",
            gender = GenderEntity.MALE,
            address = "Jl. Baru",
            updatedByUserId = TEST_USER_ID,
            updatedAt = TEST_EXPIRES_AT.toString(),
            pendingChangeId = "pci-v2",
        )

        assertFalse(childRepo.markChildSyncedIfMatching("child-race", "pci-v1", TEST_EXPIRES_AT.toString(), 5L))
        assertFalse(childRepo.handleChildTemporaryFailureIfMatching("child-race", "pci-v1"))
        assertFalse(childRepo.markChildSyncFailedIfMatching("child-race", "pci-v1", "FORBIDDEN_REGION"))
        assertFalse(childRepo.revertSyncingChildToPendingIfMatching("child-race", "pci-v1"))

        val after = db.childDao().getById("child-race")!!
        assertEquals("V2 Edit", after.name)
        assertEquals(SyncStatus.PENDING, after.syncStatus)
        assertEquals("pci-v2", after.pendingChangeId)
        assertEquals(0, after.syncAttemptCount)
    }

    @Test
    fun `OF-16 session change during PushSyncUseCase failure loop stops incrementing attempt counts`() = runTest {
        seedUser()
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-1", pendingChangeId = "pci-1", syncStatus = SyncStatus.PENDING))
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-2", pendingChangeId = "pci-2", syncStatus = SyncStatus.PENDING))

        val storage = FakeSessionStorage(initialToken = "tok", initialUserId = TEST_USER_ID, initialGeneration = 1L)
        val barrier = SessionCommitBarrier()
        val api = object : SyncApiService {
            override suspend fun pushSync(
                request: PushSyncRequestDto,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PushSyncResponseDto> {
                // Invalidate session right before failure is processed under barrier
                storage.beginLogoutTransition()
                throw IOException("Network dropped")
            }

            override suspend fun pullChildren(
                cursor: String?,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PullChildrenResponseDto> = error("unused")
        }

        val pushUseCase = PushSyncUseCase(
            syncApiService = api,
            childDao = db.childDao(),
            screeningDao = db.screeningDao(),
            localUserDao = db.localUserDao(),
            childRepository = childRepo,
            screeningRepository = screeningRepo,
            sessionRepository = SessionRepositoryImpl(storage),
            commitBarrier = barrier,
            clock = FakeClock(TEST_BASE_TIME),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        val result = pushUseCase(SessionAuthContext(1L, TEST_USER_ID))
        assertTrue(result is AppResult.Failure && result.error is NetworkError.Unauthorized)
        assertEquals(SyncStatus.PENDING, db.childDao().getById("c-1")?.syncStatus)
        assertEquals(0, db.childDao().getById("c-1")?.syncAttemptCount)
        assertEquals(SyncStatus.PENDING, db.childDao().getById("c-2")?.syncStatus)
        assertEquals(0, db.childDao().getById("c-2")?.syncAttemptCount)
    }

    @Test
    fun `OF-16 PushSyncUseCase treats stale zero-row response as safe no-op without false success count`() = runTest {
        seedUser()
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-noop", pendingChangeId = "pci-orig", syncStatus = SyncStatus.PENDING))

        val storage = FakeSessionStorage(initialToken = "tok", initialUserId = TEST_USER_ID, initialGeneration = 3L)
        val responseGate = CompletableDeferred<retrofit2.Response<PushSyncResponseDto>>()
        val api = object : SyncApiService {
            override suspend fun pushSync(
                request: PushSyncRequestDto,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PushSyncResponseDto> = responseGate.await()

            override suspend fun pullChildren(
                cursor: String?,
                expectedSession: SessionRequestTag,
            ): retrofit2.Response<PullChildrenResponseDto> = error("unused")
        }

        val pushUseCase = PushSyncUseCase(
            syncApiService = api,
            childDao = db.childDao(),
            screeningDao = db.screeningDao(),
            localUserDao = db.localUserDao(),
            childRepository = childRepo,
            screeningRepository = screeningRepo,
            sessionRepository = SessionRepositoryImpl(storage),
            commitBarrier = SessionCommitBarrier(),
            clock = FakeClock(TEST_BASE_TIME),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )

        val deferred = CompletableDeferred<AppResult<com.stature.app.domain.usecase.PushSyncSummary, NetworkError>>()
        launch { deferred.complete(pushUseCase(SessionAuthContext(3L, TEST_USER_ID))) }
        runCurrent()

        // Concurrent edit updates pending_change_id while request is in-flight
        db.childDao().updateChildWithSync(
            childId = "c-noop",
            name = "Edited In Flight",
            dateOfBirth = "2023-06-15",
            gender = GenderEntity.MALE,
            address = "Jl. Edit",
            updatedByUserId = TEST_USER_ID,
            updatedAt = TEST_EXPIRES_AT.toString(),
            pendingChangeId = "pci-new",
        )
        responseGate.complete(
            retrofit2.Response.success(
                PushSyncResponseDto(
                    PushResultsDto(
                        children = listOf(
                            PushChildResultDto(
                                entityId = "c-noop",
                                changeId = "pci-orig",
                                receiptStatus = "ACCEPTED",
                                serverVersion = 7L,
                            ),
                        ),
                    ),
                ),
            ),
        )
        runCurrent()

        val summary = (deferred.await() as AppResult.Success).value
        assertEquals(0, summary.syncedChildrenCount)
        assertEquals("pci-new", db.childDao().getById("c-noop")?.pendingChangeId)
        assertEquals(SyncStatus.PENDING, db.childDao().getById("c-noop")?.syncStatus)
    }

    @Test
    fun `SyncWorker refuses execution directly on OfflineGracePeriod session without calling API`() = runTest {
        seedUser()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        runCatching { WorkManager.initialize(context, Configuration.Builder().build()) }
        val storage = FakeSessionStorage(
            initialToken = "tok",
            initialUserId = TEST_USER_ID,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
        )
        val clock = FakeClock(TEST_EXPIRES_AT.plus(Duration.ofDays(2)))
        var apiCalls = 0
        val api = object : SyncApiService {
            override suspend fun pushSync(request: PushSyncRequestDto, expectedSession: SessionRequestTag) =
                error("should not be called").also { apiCalls++ }

            override suspend fun pullChildren(cursor: String?, expectedSession: SessionRequestTag) =
                error("should not be called").also { apiCalls++ }
        }
        val sessionRepo = SessionRepositoryImpl(storage)
        val barrier = SessionCommitBarrier()
        val dispatchers = testDispatchers(mainDispatcherRule.testDispatcher)
        val localUserRepo = LocalUserRepositoryImpl(db.localUserDao(), db.administrativeRegionDao(), db, SyncScheduler(WorkManager.getInstance(context)))
        val prefsRepo = object : UserPreferencesRepository {
            override fun isPrivacyConsentAccepted(userId: String) = kotlinx.coroutines.flow.flowOf(true)
            override suspend fun getPrivacyConsentAccepted(userId: String): Boolean = true
            override suspend fun setPrivacyConsentAccepted(userId: String, accepted: Boolean) {}
        }
        val checkPrereq = CheckOperationalSyncPrerequisiteUseCase(
            checkSessionUseCase = CheckSessionUseCase(sessionRepo, localUserRepo, clock),
            getPrivacyConsentUseCase = GetPrivacyConsentUseCase(prefsRepo),
            administrativeRegionRepository = AdministrativeRegionRepositoryImpl(db.administrativeRegionDao()),
            sessionRepository = sessionRepo,
        )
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
        val params = buildWorkerParams()
        val worker = SyncWorker(context, params, manager, checkPrereq)

        assertEquals(ListenableWorker.Result.failure(), worker.doWork())
        assertEquals(0, apiCalls)
    }

    private fun buildWorkerParams(): WorkerParameters {
        val ctor: Constructor<WorkerParameters> = WorkerParameters::class.java.declaredConstructors
            .first { it.parameterTypes.size >= 8 } as Constructor<WorkerParameters>
        ctor.isAccessible = true
        val directExec = Executor { it.run() }
        return ctor.newInstance(
            java.util.UUID.randomUUID(),
            androidx.work.Data.EMPTY,
            emptyList<String>(),
            WorkerParameters.RuntimeExtras(),
            0,
            0,
            directExec,
            kotlinx.coroutines.Dispatchers.Unconfined,
            androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor(directExec),
            object : androidx.work.WorkerFactory() {
                override fun createWorker(
                    appContext: android.content.Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker? = null
            },
            androidx.work.ProgressUpdater { _, _, _ -> error("unused") },
            androidx.work.ForegroundUpdater { _, _, _ -> error("unused") },
        )
    }
}
