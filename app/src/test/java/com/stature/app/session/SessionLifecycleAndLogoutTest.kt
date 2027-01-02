package com.stature.app.session

import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import com.stature.app.data.remote.dto.AuthUserDto
import com.stature.app.data.remote.dto.LoginDataDto
import com.stature.app.data.remote.dto.LoginRequestDto
import com.stature.app.data.remote.dto.LoginResponseDto
import com.stature.app.data.repository.AuthRepositoryImpl
import com.stature.app.data.repository.SessionRepositoryImpl
import com.stature.app.data.repository.UnsyncedAccountDataSummary
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.data.session.SessionTransitionState
import com.stature.app.domain.model.DataOwnershipState
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.feature.profile.ProfileViewModel
import com.stature.app.sync.ControllableChildRepository
import com.stature.app.sync.ControllableScreeningRepository
import com.stature.app.sync.FakeSyncStatusObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.util.concurrent.Executor

/**
 * Regression test untuk Checkpoint 7.2B & 7.2B.1:
 * - Logout durable, idempoten, mempertahankan data operasional & durable ownership (Room in-memory).
 * - Kegagalan di setiap langkah cleanup (OF-04 & OF-05).
 * - Cancellation sebelum dan sesudah invalidasi (OF-11).
 * - Simulasi process recreation dari state persisten.
 * - Login ditolak selama pemulihan logout belum selesai dan tidak menimpa akun lain.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SessionLifecycleAndLogoutTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: StatureDatabase

    @Before
    fun setUpDb() {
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
    fun tearDownDb() {
        db.close()
    }

    private class FakeAuthApiService(
        private val userId: String = TEST_USER_ID,
        private val regionCode: String = DaoFixtures.village.regionCode,
    ) : AuthApiService {
        var callCount = 0
        override suspend fun login(request: LoginRequestDto): Response<LoginResponseDto> {
            callCount++
            return Response.success(
                LoginResponseDto(
                    data = LoginDataDto(
                        accessToken = "new-token-$userId",
                        expiresAt = TEST_EXPIRES_AT.toString(),
                        user = AuthUserDto(
                            userId = userId,
                            name = "Nakes $userId",
                            email = request.email,
                            role = "NAKES",
                            workRegionCode = regionCode,
                        ),
                    ),
                    message = "ok",
                    statusCode = 200,
                ),
            )
        }
    }

    private class RoomBackedLocalUserRepo(
        private val db: StatureDatabase,
    ) : LocalUserRepository {
        var failDelete = false
        var deleteCallCount = 0
        var deleteGate: CompletableDeferred<Unit>? = null

        override suspend fun upsertLocalUser(
            userId: String,
            workRegionCode: String,
            lastLoginAt: String,
            name: String?,
            email: String?,
        ) {
            db.localUserDao().upsert(
                com.stature.app.data.local.entity.LocalUserEntity(
                    userId = userId,
                    workRegionCode = workRegionCode,
                    lastLoginAt = lastLoginAt,
                    name = name,
                    email = email,
                ),
            )
        }

        override suspend fun getLocalUser(): LocalUser? = getAllLocalUsers().singleOrNull()
        override suspend fun getAllLocalUsers(): List<LocalUser> = db.localUserDao().getAll().map {
            LocalUser(it.userId, it.workRegionCode, it.lastLoginAt, it.name, it.email)
        }

        override fun observeLocalUser(): Flow<LocalUser?> = MutableStateFlow(null)
        override suspend fun updateLastLoginAt(lastLoginAt: String) {}
        override suspend fun deleteLocalUser() {
            deleteCallCount++
            deleteGate?.await()
            if (failDelete) {
                throw IllegalStateException("Simulated Room deleteAll failure")
            }
            db.localUserDao().deleteAll()
        }

        override suspend fun getWorkRegionCode(): String? = getLocalUser()?.workRegionCode
        override suspend fun isLoggedIn(): Boolean = getAllLocalUsers().size == 1
    }

    private fun createAuthRepo(
        api: AuthApiService = FakeAuthApiService(),
        storage: FakeSessionStorage,
        localUserRepo: LocalUserRepository,
        commitBarrier: SessionCommitBarrier = SessionCommitBarrier(),
        cancelAllSyncWork: () -> Unit = {},
    ) = AuthRepositoryImpl(
        authApiService = api,
        sessionStorage = storage,
        localUserRepository = localUserRepo,
        commitBarrier = commitBarrier,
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
        cancelAllSyncWork = cancelAllSyncWork,
    )

    private suspend fun seedOperationalData() {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village),
        )
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
        db.childDao().insert(
            DaoFixtures.childEntity(
                childId = "child-pending-1",
                name = "Anak Pending",
                syncStatus = SyncStatus.PENDING,
            ),
        )
        db.screeningDao().insert(
            DaoFixtures.screeningEntity(
                screeningId = "scr-pending-1",
                childId = "child-pending-1",
                syncStatus = SyncStatus.PENDING,
            ),
        )
        db.pendingServerChangeDao().upsert(
            PendingServerChangeEntity(
                childId = "child-pending-1",
                name = "Anak Server",
                dateOfBirth = "2023-06-15",
                gender = GenderEntity.MALE,
                address = "Jl. Server",
                recordStatus = RecordStatus.ACTIVE,
                serverUpdatedAt = "2025-01-02T10:00:00Z",
                receivedAt = "2025-01-02T10:05:00Z",
                serverVersion = 2L,
            ),
        )
        db.syncStateDao().upsert(
            SyncStateEntity(
                syncKey = "CHILDREN",
                pullCursor = "cursor-123",
                lastSuccessfulSyncAt = TEST_BASE_TIME.toString(),
            ),
        )
    }

    @Test
    fun `logout completes cleanly offline and preserves all operational Room data and ownership`() = runTest {
        seedOperationalData()
        val storage = FakeSessionStorage()
        val localUserRepo = RoomBackedLocalUserRepo(db)
        val events = mutableListOf<String>()
        val authRepo = createAuthRepo(
            storage = storage,
            localUserRepo = localUserRepo,
            cancelAllSyncWork = { events.add("cancel_sync") },
        )

        val initialChild = db.childDao().getById("child-pending-1")
        val initialScreening = db.screeningDao().getById("scr-pending-1")
        val initialConflict = db.pendingServerChangeDao().getByChildId("child-pending-1")
        val initialSyncState = db.syncStateDao().getByKey("CHILDREN")
        val initialRegionCount = db.administrativeRegionDao().count()

        val initialGen = storage.generation
        authRepo.logout()

        assertEquals(listOf("cancel_sync"), events)
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertNull(storage.token)
        assertNull(storage.expiresAt)
        assertNull(storage.userId)
        assertTrue(storage.generation > initialGen)
        assertTrue(db.localUserDao().getAll().isEmpty())
        assertEquals(DataOwnershipState.OWNED, storage.dataOwnership.state)
        assertEquals(TEST_USER_ID, storage.dataOwnership.ownerUserId)

        assertEquals(initialChild, db.childDao().getById("child-pending-1"))
        assertEquals(initialScreening, db.screeningDao().getById("scr-pending-1"))
        assertEquals(initialConflict, db.pendingServerChangeDao().getByChildId("child-pending-1"))
        assertEquals(initialSyncState, db.syncStateDao().getByKey("CHILDREN"))
        assertEquals(initialRegionCount, db.administrativeRegionDao().count())
    }

    @Test
    fun `logout failure at step 1 beginLogoutTransition aborts without deleting local state`() = runTest {
        seedOperationalData()
        val storage = FakeSessionStorage().apply { failBeginLogout = true }
        val localUserRepo = RoomBackedLocalUserRepo(db)
        var syncCancelCount = 0
        val authRepo = createAuthRepo(
            storage = storage,
            localUserRepo = localUserRepo,
            cancelAllSyncWork = { syncCancelCount++ },
        )

        assertNotNull(runCatching { authRepo.logout() }.exceptionOrNull())
        assertEquals(0, syncCancelCount)
        assertEquals(0, localUserRepo.deleteCallCount)
        assertEquals(1, db.localUserDao().getAll().size)
        assertNotNull(storage.token)
    }

    @Test
    fun `logout failure at step 2 cancelAllSyncWork leaves fail-closed recovery marker and blocks login`() = runTest {
        seedOperationalData()
        val storage = FakeSessionStorage()
        val localUserRepo = RoomBackedLocalUserRepo(db)
        val authApi = FakeAuthApiService()
        var failCancel = true
        val authRepo = createAuthRepo(
            api = authApi,
            storage = storage,
            localUserRepo = localUserRepo,
            cancelAllSyncWork = { if (failCancel) throw IllegalStateException("WorkManager failure") },
        )
        val checkSession = CheckSessionUseCase(
            SessionRepositoryImpl(storage),
            localUserRepo,
            FakeClock(TEST_BASE_TIME),
        )

        assertNotNull(runCatching { authRepo.logout() }.exceptionOrNull())
        assertEquals(SessionTransitionState.LOGOUT_IN_PROGRESS, storage.transitionState)
        assertEquals(SessionStatus.Unauthenticated, checkSession())
        assertEquals(AppResult.Failure(LoginError.SessionRecoveryPending), authRepo.login("a@b.id", "pw"))
        assertEquals(0, authApi.callCount)

        failCancel = false
        authRepo.logout()
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertNull(storage.token)
        assertTrue(db.localUserDao().getAll().isEmpty())
    }

    @Test
    fun `OF-04 Room deleteAll failure still cancels background sync first and recovers on retry`() = runTest {
        seedOperationalData()
        val storage = FakeSessionStorage()
        val localUserRepo = RoomBackedLocalUserRepo(db).apply { failDelete = true }
        var syncCancelCount = 0
        val authRepo = createAuthRepo(
            storage = storage,
            localUserRepo = localUserRepo,
            cancelAllSyncWork = { syncCancelCount++ },
        )

        assertNotNull(runCatching { authRepo.logout() }.exceptionOrNull())
        assertEquals(1, syncCancelCount)
        assertEquals(SessionTransitionState.LOGOUT_IN_PROGRESS, storage.transitionState)
        assertEquals(1, db.localUserDao().getAll().size)

        // Simulate process recreation with NEW repository instance sharing persistent storage + DB
        localUserRepo.failDelete = false
        val recreatedAuthRepo = createAuthRepo(
            storage = storage,
            localUserRepo = localUserRepo,
            cancelAllSyncWork = { syncCancelCount++ },
        )
        assertTrue(recreatedAuthRepo.recoverPendingLogoutIfNeeded())
        assertEquals(2, syncCancelCount)
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertNull(storage.token)
        assertTrue(db.localUserDao().getAll().isEmpty())
        assertFalse(recreatedAuthRepo.recoverPendingLogoutIfNeeded())
        assertNotNull(db.childDao().getById("child-pending-1"))
    }

    @Test
    fun `logout failure at step 4 and step 5 keep LOGOUT_IN_PROGRESS until retry completes`() = runTest {
        seedOperationalData()
        val storage = FakeSessionStorage().apply { clearCredentialsCommitResult = false }
        val localUserRepo = RoomBackedLocalUserRepo(db)
        val authRepo = createAuthRepo(storage = storage, localUserRepo = localUserRepo)

        assertNotNull(runCatching { authRepo.logout() }.exceptionOrNull())
        assertEquals(SessionTransitionState.LOGOUT_IN_PROGRESS, storage.transitionState)
        assertEquals(AppResult.Failure(LoginError.SessionRecoveryPending), authRepo.login("a@b.id", "pw"))

        storage.clearCredentialsCommitResult = true
        storage.completeLogoutCommitResult = false
        assertNotNull(runCatching { authRepo.logout() }.exceptionOrNull())
        assertEquals(SessionTransitionState.LOGOUT_IN_PROGRESS, storage.transitionState)
        assertNull(storage.token)
        assertEquals(AppResult.Failure(LoginError.SessionRecoveryPending), authRepo.login("a@b.id", "pw"))

        storage.completeLogoutCommitResult = true
        assertTrue(authRepo.recoverPendingLogoutIfNeeded())
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
    }

    @Test
    fun `cancellation after invalidation leaves durable LOGOUT_IN_PROGRESS recoverable later`() = runTest {
        seedOperationalData()
        val storage = FakeSessionStorage()
        val gate = CompletableDeferred<Unit>()
        val localUserRepo = RoomBackedLocalUserRepo(db).apply { deleteGate = gate }
        val authRepo = createAuthRepo(storage = storage, localUserRepo = localUserRepo)

        val job = launch { authRepo.logout() }
        runCurrent()
        assertEquals(SessionTransitionState.LOGOUT_IN_PROGRESS, storage.transitionState)

        job.cancel()
        runCurrent()
        assertTrue(job.isCancelled)
        assertEquals(SessionTransitionState.LOGOUT_IN_PROGRESS, storage.transitionState)

        localUserRepo.deleteGate = null
        assertTrue(authRepo.recoverPendingLogoutIfNeeded())
        assertEquals(SessionTransitionState.IDLE, storage.transitionState)
        assertTrue(db.localUserDao().getAll().isEmpty())
    }

    @Test
    fun `login does not delete or overwrite different existing local_user row`() = runTest {
        seedOperationalData()
        val storage = FakeSessionStorage(
            initialToken = null,
            initialExpiresAt = null,
            initialUserId = TEST_USER_ID,
            initialTransitionState = SessionTransitionState.IDLE,
        )
        val localUserRepo = RoomBackedLocalUserRepo(db)
        val authRepo = createAuthRepo(
            api = FakeAuthApiService(userId = TEST_OTHER_USER_ID),
            storage = storage,
            localUserRepo = localUserRepo,
        )

        val result = authRepo.login("other@example.id", "secret123")
        assertTrue(result is AppResult.Failure && result.error is LoginError.AccountSwitchBlocked)
        assertEquals(listOf(TEST_USER_ID), db.localUserDao().getAll().map { it.userId })
        assertNull(storage.token)
    }

    @Test
    fun `OF-11 ProfileViewModel rethrows CancellationException and clears isLoggingOut without false states`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val authRepo = object : AuthRepository {
            override suspend fun login(email: String, password: String) = error("unused")
            override suspend fun confirmAccountSwitch(confirmationId: String) = error("unused")
            override fun cancelAccountSwitch(confirmationId: String) = Unit
            override suspend fun confirmWorkRegionChange(confirmationId: String) = error("unused")
            override fun cancelWorkRegionChange(confirmationId: String) = Unit
            override suspend fun logout() {
                gate.complete(Unit)
                throw CancellationException("Cancelled by test")
            }
            override suspend fun recoverPendingLogoutIfNeeded(): Boolean = false
        }

        val vm = ProfileViewModel(
            localUserRepository = FakeLocalUserRepository(),
            administrativeRegionRepository = FakeAdministrativeRegionRepository(),
            childRepository = ControllableChildRepository(),
            screeningRepository = ControllableScreeningRepository(),
            syncStatusObserver = FakeSyncStatusObserver(),
            authRepository = authRepo,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        try {
            advanceUntilIdle()
            vm.onLogoutClicked()
            advanceUntilIdle()
            vm.onConfirmLogout()
            advanceUntilIdle()

            assertTrue(gate.isCompleted)
            assertFalse(vm.uiState.value.isLoggingOut)
            assertFalse(vm.uiState.value.logoutSuccess)
            assertFalse(vm.uiState.value.hasLogoutError)
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
