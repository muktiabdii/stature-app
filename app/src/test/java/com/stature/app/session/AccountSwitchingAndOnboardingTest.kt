package com.stature.app.session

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
import com.stature.app.data.remote.dto.AuthUserDto
import com.stature.app.data.remote.dto.LoginDataDto
import com.stature.app.data.remote.dto.LoginRequestDto
import com.stature.app.data.remote.dto.LoginResponseDto
import com.stature.app.data.remote.dto.RegionDataDto
import com.stature.app.data.remote.dto.RegionDto
import com.stature.app.data.remote.dto.RegionResponseDto
import com.stature.app.data.remote.interceptor.SessionRequestTag
import com.stature.app.data.repository.AdministrativeRegionRepositoryImpl
import com.stature.app.data.repository.AuthRepositoryImpl
import com.stature.app.data.repository.ChildRepositoryImpl
import com.stature.app.data.repository.LocalUserRepositoryImpl
import com.stature.app.data.repository.SessionRepositoryImpl
import com.stature.app.data.repository.UnsyncedAccountDataSummary
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.data.session.SessionTransitionState
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.repository.UserPreferencesRepository
import com.stature.app.domain.usecase.CheckOperationalSyncPrerequisiteUseCase
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetPrivacyConsentUseCase
import com.stature.app.domain.usecase.OperationalSyncPrerequisiteResult
import com.stature.app.domain.usecase.SavePrivacyConsentUseCase
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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
 * Automated regression test untuk Checkpoint 7.2C & sisa coverage 7.2B.1:
 * - OF-06 & OF-07: Account switching blocker, dialog konfirmasi, controlled Room cache cleanup
 *   atomik (referensi wilayah global tetap tersedia), rollback transaksi, dan recovery idempoten.
 * - OF-12: Privacy consent per akun (tidak diwariskan antar akun / dari global legacy).
 * - OF-08 & OF-10: Region readiness spesifik pengguna & prerequisite sync operasional.
 * - Section G: Perubahan `work_region_code` pada akun sama memicu fail-closed mismatch.
 * - Remaining 7.2B.1: concurrent logout & recovery, partial login meninggalkan `local_user`,
 *   conditional stale revert.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AccountSwitchingAndOnboardingTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: StatureDatabase
    private lateinit var localUserRepo: LocalUserRepositoryImpl
    private lateinit var regionRepo: AdministrativeRegionRepositoryImpl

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
        regionRepo = AdministrativeRegionRepositoryImpl(db.administrativeRegionDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private class InMemoryUserPreferencesRepository : UserPreferencesRepository {
        private val consents = MutableStateFlow<Map<String, Boolean>>(emptyMap())
        override fun isPrivacyConsentAccepted(userId: String): Flow<Boolean> =
            consents.map { map -> map[userId] ?: false }

        override suspend fun getPrivacyConsentAccepted(userId: String): Boolean =
            consents.value[userId] ?: false

        override suspend fun setPrivacyConsentAccepted(userId: String, accepted: Boolean) {
            consents.value = consents.value + (userId to accepted)
        }
    }

    private fun loginResponse(
        userId: String,
        regionCode: String = DaoFixtures.village.regionCode,
    ): Response<LoginResponseDto> = Response.success(
        LoginResponseDto(
            data = LoginDataDto(
                accessToken = "tok-$userId",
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
        failCleanupAfterDelete: Boolean = false,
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
        readUnsyncedSummary = {
            UnsyncedAccountDataSummary(
                unsyncedChildrenCount = db.childDao().countUnsynced(),
                unsyncedScreeningsCount = db.screeningDao().countUnsynced(),
                pendingServerChangesCount = db.pendingServerChangeDao().count(),
            )
        },
        cleanupAccountScopedCache = {
            db.withTransaction {
                if (db.childDao().countUnsynced() > 0 ||
                    db.screeningDao().countUnsynced() > 0 ||
                    db.pendingServerChangeDao().count() > 0
                ) {
                    throw IllegalStateException("Unsynced or conflict data exists")
                }
                db.pendingServerChangeDao().deleteAll()
                db.screeningDao().deleteAll()
                db.childDao().deleteAll()
                if (failCleanupAfterDelete) {
                    throw IllegalStateException("Simulated failure mid-cleanup transaction")
                }
                db.syncStateDao().deleteByKey("CHILDREN")
                db.localUserDao().deleteAll()
            }
        },
        cancelAllSyncWork = cancelAllSyncWork,
    )

    private suspend fun seedRegions() {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village, DaoFixtures.village2),
        )
    }

    @Test
    fun `account switch blocked for PENDING SYNCING FAILED CONFLICT and pending_server_changes`() = runTest {
        seedRegions()
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto) =
                loginResponse(if (request.email.startsWith("a")) TEST_USER_ID else TEST_OTHER_USER_ID)
        }
        val storage = FakeSessionStorage(initialToken = null, initialExpiresAt = null, initialUserId = null, initialGeneration = 0L)
        val authRepo = createAuthRepo(api, storage)

        assertTrue(authRepo.login("a@example.id", "pw") is AppResult.Success)
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-1", syncStatus = SyncStatus.SYNCED))
        db.screeningDao().insert(DaoFixtures.screeningEntity(screeningId = "s-1", childId = "c-1", syncStatus = SyncStatus.SYNCED))
        authRepo.logout()

        for (status in listOf(SyncStatus.PENDING, SyncStatus.SYNCING, SyncStatus.FAILED, SyncStatus.CONFLICT)) {
            db.childDao().upsert(DaoFixtures.childEntity(childId = "c-1", syncStatus = status))
            val res = authRepo.login("b@example.id", "pw")
            assertTrue("Expected block for $status", res is AppResult.Failure && res.error is LoginError.AccountSwitchBlocked)
            assertNull(storage.token)
            assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
        }

        // Unresolved pending_server_changes on an otherwise SYNCED child also blocks switch
        db.childDao().upsert(DaoFixtures.childEntity(childId = "c-1", syncStatus = SyncStatus.SYNCED))
        db.pendingServerChangeDao().upsert(
            PendingServerChangeEntity(
                childId = "c-1",
                name = "Server",
                dateOfBirth = "2023-06-15",
                gender = GenderEntity.MALE,
                address = "Jl. S",
                recordStatus = RecordStatus.ACTIVE,
                serverUpdatedAt = TEST_BASE_TIME.toString(),
                receivedAt = TEST_BASE_TIME.toString(),
                serverVersion = 2L,
            ),
        )
        val conflictRes = authRepo.login("b@example.id", "pw")
        assertTrue(conflictRes is AppResult.Failure && conflictRes.error is LoginError.AccountSwitchBlocked)
        assertTrue(((conflictRes as AppResult.Failure).error as LoginError.AccountSwitchBlocked).hasUnresolvedConflictSnapshot)
    }

    @Test
    fun `account switch confirmation cancel keeps data and confirm cleans cache atomically keeping regions`() = runTest {
        seedRegions()
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto) =
                loginResponse(
                    userId = if (request.email.startsWith("a")) TEST_USER_ID else TEST_OTHER_USER_ID,
                    regionCode = if (request.email.startsWith("a")) DaoFixtures.village.regionCode else DaoFixtures.village2.regionCode,
                )
        }
        val storage = FakeSessionStorage(initialToken = null, initialExpiresAt = null, initialUserId = null, initialGeneration = 0L)
        var cancelSyncCalls = 0
        val authRepo = createAuthRepo(api, storage, cancelAllSyncWork = { cancelSyncCalls++ })

        assertTrue(authRepo.login("a@example.id", "pw") is AppResult.Success)
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-synced", syncStatus = SyncStatus.SYNCED))
        db.screeningDao().insert(DaoFixtures.screeningEntity(screeningId = "s-synced", childId = "c-synced", syncStatus = SyncStatus.SYNCED))
        db.syncStateDao().upsert(SyncStateEntity("CHILDREN", "cursor-a", TEST_BASE_TIME.toString()))
        db.syncStateDao().upsert(SyncStateEntity("ADMINISTRATIVE_REGIONS", "reg-v1", TEST_BASE_TIME.toString()))
        authRepo.logout()

        // Step 1: B gets confirmation required
        val confirmErr = (authRepo.login("b@example.id", "pw") as AppResult.Failure).error as LoginError.AccountSwitchConfirmationRequired
        // Cancel preserves everything
        authRepo.cancelAccountSwitch(confirmErr.confirmationId)
        assertEquals(1, db.childDao().count())
        assertEquals(1, db.screeningDao().count())
        assertEquals("cursor-a", db.syncStateDao().getByKey("CHILDREN")?.pullCursor)
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
        assertTrue(authRepo.confirmAccountSwitch(confirmErr.confirmationId) is AppResult.Failure)

        // Step 2: Retry -> stale if new unsynced data appears before confirm!
        val confirmErr2 = (authRepo.login("b@example.id", "pw") as AppResult.Failure).error as LoginError.AccountSwitchConfirmationRequired
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-new-unsynced", syncStatus = SyncStatus.PENDING))
        val recheckBlocked = authRepo.confirmAccountSwitch(confirmErr2.confirmationId)
        assertTrue(recheckBlocked is AppResult.Failure && recheckBlocked.error is LoginError.AccountSwitchBlocked)
        assertEquals(2, db.childDao().count())

        // Step 3: Clean data -> confirm succeeds atomically, keeps global regions
        db.childDao().markSynced("c-new-unsynced", SyncStatus.SYNCED, TEST_BASE_TIME.toString(), 1L)
        val confirmErr3 = (authRepo.login("b@example.id", "pw") as AppResult.Failure).error as LoginError.AccountSwitchConfirmationRequired
        val switchOk = authRepo.confirmAccountSwitch(confirmErr3.confirmationId)
        assertTrue(switchOk is AppResult.Success)
        assertTrue(cancelSyncCalls >= 2)
        assertEquals(0, db.childDao().count())
        assertEquals(0, db.screeningDao().count())
        assertNull(db.syncStateDao().getByKey("CHILDREN"))
        assertEquals("reg-v1", db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS")?.pullCursor)
        assertEquals(5, db.administrativeRegionDao().count())
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_OTHER_USER_ID), storage.dataOwnership)
        assertEquals(DaoFixtures.village2.regionCode, storage.lastWorkRegionCode)
        assertFalse(storage.hasWorkRegionMismatch)
    }

    @Test
    fun `cleanup failure rolls back Room transaction and recovery differentiates pre vs post cleanup`() = runTest {
        seedRegions()
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto) =
                loginResponse(if (request.email.startsWith("a")) TEST_USER_ID else TEST_OTHER_USER_ID)
        }
        val storage = FakeSessionStorage(initialToken = null, initialExpiresAt = null, initialUserId = null, initialGeneration = 0L)
        val failingRepo = createAuthRepo(api, storage, failCleanupAfterDelete = true)

        assertTrue(failingRepo.login("a@example.id", "pw") is AppResult.Success)
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-1", syncStatus = SyncStatus.SYNCED))
        failingRepo.logout()

        val confirmId = ((failingRepo.login("b@example.id", "pw") as AppResult.Failure).error as LoginError.AccountSwitchConfirmationRequired).confirmationId
        assertTrue(failingRepo.confirmAccountSwitch(confirmId) is AppResult.Failure)
        assertEquals(SessionTransitionState.ACCOUNT_SWITCH_IN_PROGRESS, storage.transitionState)
        // Room transaction rolled back -> Account A's child still exists!
        assertEquals(1, db.childDao().count())

        // Recovery sees operational data still present -> preserves OWNED(A)
        assertTrue(failingRepo.recoverPendingLogoutIfNeeded())
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
        assertFalse(failingRepo.recoverPendingLogoutIfNeeded())

        // Now simulate crash AFTER cleanup committed (explicit CLEANUP_COMMITTED phase + ACCOUNT_SWITCH_IN_PROGRESS)
        db.childDao().deleteAll()
        storage.beginAccountSwitchTransition(storage.generation)
        storage.persistTransitionPhase(com.stature.app.domain.model.TransitionPhase.CLEANUP_COMMITTED)
        assertTrue(failingRepo.recoverPendingLogoutIfNeeded())
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertEquals(DataOwnership(DataOwnershipState.NONE, null), storage.dataOwnership)
        assertNull(storage.token)
    }

    @Test
    fun `OF-12 privacy consent per account and OF-08 OF-10 region readiness and work region mismatch`() = runTest {
        seedRegions()
        val prefs = InMemoryUserPreferencesRepository()
        val storage = FakeSessionStorage(
            initialToken = "tok-a",
            initialUserId = TEST_USER_ID,
            initialOwnership = DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID),
            initialLastWorkRegionCode = DaoFixtures.village.regionCode,
        )
        val clock = FakeClock(TEST_BASE_TIME)
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID, workRegionCode = DaoFixtures.village.regionCode))
        val sessionRepo = SessionRepositoryImpl(storage)
        val checkSession = CheckSessionUseCase(sessionRepo, localUserRepo, clock)
        val getConsent = GetPrivacyConsentUseCase(prefs)
        val saveConsent = SavePrivacyConsentUseCase(prefs, checkSession)
        val prereq = CheckOperationalSyncPrerequisiteUseCase(checkSession, getConsent, regionRepo, sessionRepo)

        // Consent missing initially -> blocks operational sync
        assertEquals(OperationalSyncPrerequisiteResult.PrivacyConsentRequired, prereq())
        assertTrue(saveConsent(true))
        assertTrue(getConsent(TEST_USER_ID))
        assertFalse(getConsent(TEST_OTHER_USER_ID))
        assertTrue(prereq() is OperationalSyncPrerequisiteResult.Ready)

        // Same-account workRegionCode with placeholder row only (name == code) -> RegionSetupRequired
        db.administrativeRegionDao().upsert(
            com.stature.app.data.local.entity.AdministrativeRegionEntity(
                regionCode = "99.99.99.999",
                regionName = "99.99.99.999",
                regionLevel = com.stature.app.data.local.entity.RegionLevel.VILLAGE,
                parentCode = null,
            ),
        )
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID, workRegionCode = "99.99.99.999"))
        assertEquals(OperationalSyncPrerequisiteResult.RegionSetupRequired, prereq())

        // OfflineGracePeriod blocks operational sync
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID, workRegionCode = DaoFixtures.village.regionCode))
        clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(2))
        assertEquals(OperationalSyncPrerequisiteResult.SessionNotActive, prereq())
        clock.current = TEST_BASE_TIME

        // Same-account login with changed work_region_code while operational data exists -> blocked fail-closed (OF-19)
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-old-region", syncStatus = SyncStatus.PENDING))
        val api = object : AuthApiService {
            override suspend fun login(request: LoginRequestDto) =
                loginResponse(TEST_USER_ID, regionCode = DaoFixtures.village2.regionCode)
        }
        val authRepo = createAuthRepo(api, storage)
        authRepo.logout()
        val loginResult = authRepo.login("a@example.id", "pw")
        assertTrue(loginResult is AppResult.Failure && loginResult.error is LoginError.WorkRegionChangeBlocked)
        assertTrue(storage.hasWorkRegionMismatch)
        assertEquals(DaoFixtures.village.regionCode, storage.lastWorkRegionCode)
        assertNull(storage.token)
        assertEquals(1, db.childDao().count())

        // Even with an Active session token, work_region_mismatch blocks operational sync prerequisite
        storage.token = "tok-a"
        storage.userId = TEST_USER_ID
        storage.expiresAt = TEST_EXPIRES_AT.toString()
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID, workRegionCode = DaoFixtures.village.regionCode))
        assertEquals(OperationalSyncPrerequisiteResult.WorkRegionMismatch, prereq())
    }

    @Test
    fun `stale region sync response does not overwrite sync_state after session change`() = runTest {
        seedRegions()
        val storage = FakeSessionStorage(initialToken = "tok-a", initialUserId = TEST_USER_ID, initialGeneration = 1L)
        val regionGate = CompletableDeferred<Response<RegionResponseDto>>()
        val api = object : RegionApiService {
            override suspend fun getRegions(version: String?, expectedSession: SessionRequestTag?) =
                regionGate.await()
        }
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
        regionGate.complete(
            Response.success(
                RegionResponseDto(
                    data = RegionDataDto(
                        version = "v-stale",
                        upToDate = false,
                        regions = listOf(
                            RegionDto(
                                id = "r1",
                                _regionCode = "11",
                                _regionName = "Aceh",
                                _regionLevel = "PROVINCE",
                            ),
                        ),
                    ),
                    message = "ok",
                    statusCode = 200,
                ),
            ),
        )
        runCurrent()

        assertTrue(deferred.await() is AppResult.Failure)
        assertNull(db.syncStateDao().getByKey("ADMINISTRATIVE_REGIONS"))
    }

    @Test
    fun `remaining 7_2B_1 coverage partial login with local_user recovery and conditional stale revert`() = runTest {
        seedRegions()
        val childRepo = ChildRepositoryImpl(db.childDao(), db.pendingServerChangeDao(), db)
        db.childDao().insert(DaoFixtures.childEntity(childId = "c-rev", syncStatus = SyncStatus.SYNCING, pendingChangeId = "pci-new"))
        // Stale revert with old changeId must NOT reset record claimed with pci-new
        assertFalse(childRepo.revertSyncingChildToPendingIfMatching("c-rev", "pci-old"))
        assertEquals(SyncStatus.SYNCING, db.childDao().getById("c-rev")?.syncStatus)

        // Partial login leaving local_user + LOGIN_IN_PROGRESS -> startup recovery cleans both safely
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
        val storage = FakeSessionStorage(
            initialToken = "tok-partial",
            initialUserId = TEST_USER_ID,
            initialTransitionState = SessionTransitionState.LOGIN_IN_PROGRESS,
        )
        val authRepo = createAuthRepo(
            api = object : AuthApiService {
                override suspend fun login(request: LoginRequestDto) = loginResponse(TEST_USER_ID)
            },
            storage = storage,
        )
        assertTrue(authRepo.recoverPendingLogoutIfNeeded())
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertNull(storage.token)
        assertTrue(db.localUserDao().getAll().isEmpty())
        assertEquals(DataOwnership(DataOwnershipState.OWNED, TEST_USER_ID), storage.dataOwnership)
    }
}
