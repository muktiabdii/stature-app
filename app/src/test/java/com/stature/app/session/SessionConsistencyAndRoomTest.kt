package com.stature.app.session

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.stature.app.data.local.dao.DaoFixtures
import com.stature.app.data.local.database.ForeignKeyCallback
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.repository.LocalUserRepositoryImpl
import com.stature.app.data.repository.SessionRepositoryImpl
import com.stature.app.data.session.SessionTransitionState
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.usecase.CheckSessionUseCase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

/**
 * Regression test konsistensi sesi & singleton `local_user` dengan in-memory Room (Checkpoint 7.2B):
 * - Token tanpa `local_user`
 * - `local_user` tanpa token
 * - Ketidakcocokan `session_user_id` dengan `local_user.userId`
 * - Kompatibilitas sesi legacy pra-7.2B (`session_user_id == null` dengan tepat 1 baris `local_user`)
 * - Deteksi legacy multiple `local_user` rows (fail-closed, tidak memilih secara arbitrer)
 * - Penegakan singleton transaksi pada `LocalUserRepositoryImpl.upsertLocalUser()`
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SessionConsistencyAndRoomTest {

    private lateinit var db: StatureDatabase
    private lateinit var syncScheduler: SyncScheduler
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
        runCatching {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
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

    private suspend fun seedRegions() {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village),
        )
    }

    @Test
    fun `token without local_user returns Unauthenticated`() = runTest {
        val storage = FakeSessionStorage(initialToken = "jwt", initialUserId = TEST_USER_ID)
        val useCase = CheckSessionUseCase(SessionRepositoryImpl(storage), localUserRepo, FakeClock(TEST_BASE_TIME))
        assertEquals(SessionStatus.Unauthenticated, useCase())
    }

    @Test
    fun `local_user without token returns Unauthenticated`() = runTest {
        seedRegions()
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
        val storage = FakeSessionStorage(initialToken = null, initialUserId = TEST_USER_ID)
        val useCase = CheckSessionUseCase(SessionRepositoryImpl(storage), localUserRepo, FakeClock(TEST_BASE_TIME))
        assertEquals(SessionStatus.Unauthenticated, useCase())
    }

    @Test
    fun `mismatched session_user_id and local_user returns Unauthenticated`() = runTest {
        seedRegions()
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
        val storage = FakeSessionStorage(initialToken = "jwt", initialUserId = TEST_OTHER_USER_ID)
        val useCase = CheckSessionUseCase(SessionRepositoryImpl(storage), localUserRepo, FakeClock(TEST_BASE_TIME))
        assertEquals(SessionStatus.Unauthenticated, useCase())
    }

    @Test
    fun `OF-17 legacy session with null session_user_id fails closed as Unauthenticated`() = runTest {
        seedRegions()
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
        val storage = FakeSessionStorage(
            initialToken = "legacy-jwt",
            initialUserId = null,
            initialTransitionState = SessionTransitionState.IDLE,
        )
        val useCase = CheckSessionUseCase(SessionRepositoryImpl(storage), localUserRepo, FakeClock(TEST_BASE_TIME))
        assertEquals(SessionStatus.Unauthenticated, useCase())
    }

    @Test
    fun `legacy multiple local_user rows fail closed without picking arbitrarily`() = runTest {
        seedRegions()
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_USER_ID))
        db.localUserDao().upsert(DaoFixtures.localUser.copy(userId = TEST_OTHER_USER_ID))
        val storage = FakeSessionStorage(initialToken = "jwt", initialUserId = TEST_USER_ID)
        val useCase = CheckSessionUseCase(SessionRepositoryImpl(storage), localUserRepo, FakeClock(TEST_BASE_TIME))

        assertEquals(SessionStatus.Unauthenticated, useCase())
        assertNull(localUserRepo.getLocalUser())
        assertEquals(2, localUserRepo.getAllLocalUsers().size)
        // Upsert refuses without deleting existing rows
        val thrown = runCatching {
            localUserRepo.upsertLocalUser(TEST_USER_ID, DaoFixtures.village.regionCode, TEST_BASE_TIME.toString())
        }.exceptionOrNull()
        assertNotNull(thrown)
        assertEquals(2, db.localUserDao().getAll().size)
    }

    @Test
    fun `upsertLocalUser enforces singleton allowing same user update and rejecting different user`() = runTest {
        seedRegions()
        localUserRepo.upsertLocalUser(TEST_USER_ID, DaoFixtures.village.regionCode, TEST_BASE_TIME.toString(), "A", "a@b.id")
        // Same user update succeeds and keeps count == 1
        localUserRepo.upsertLocalUser(
            TEST_USER_ID,
            DaoFixtures.village.regionCode,
            TEST_EXPIRES_AT.toString(),
            "A Updated",
            "a@b.id",
        )
        assertEquals(1, db.localUserDao().getAll().size)
        assertEquals("A Updated", localUserRepo.getLocalUser()?.name)

        // Different user rejected without deleting original row
        val thrown = runCatching {
            localUserRepo.upsertLocalUser(
                TEST_OTHER_USER_ID,
                DaoFixtures.village.regionCode,
                TEST_EXPIRES_AT.toString(),
                "B",
                "b@b.id",
            )
        }.exceptionOrNull()
        assertNotNull(thrown)
        assertEquals(listOf(TEST_USER_ID), db.localUserDao().getAll().map { it.userId })
    }
}
