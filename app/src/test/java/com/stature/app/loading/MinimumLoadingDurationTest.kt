package com.stature.app.loading

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stature.app.core.common.result.AppResult
import com.stature.app.core.common.util.DEFAULT_MIN_LOADING_DURATION_MS
import com.stature.app.core.common.util.awaitMinimumLoadingDuration
import com.stature.app.data.local.dao.DaoFixtures
import com.stature.app.data.local.database.ForeignKeyCallback
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.repository.AdministrativeRegionRepositoryImpl
import com.stature.app.data.remote.api.RegionApiService
import com.stature.app.data.remote.dto.RegionDataDto
import com.stature.app.data.remote.dto.RegionDto
import com.stature.app.data.remote.dto.RegionResponseDto
import com.stature.app.data.remote.interceptor.SessionRequestTag
import com.stature.app.domain.inference.InferenceError
import com.stature.app.domain.inference.InferenceInput
import com.stature.app.domain.inference.InferenceResult
import com.stature.app.domain.inference.StuntingClassifier
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.model.NutritionalStatus
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.PerformScreeningUseCase
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import com.stature.app.feature.auth.region.RegionSetupStatus
import com.stature.app.feature.auth.region.RegionSetupViewModel
import com.stature.app.feature.screening.form.ScreeningFormViewModel
import com.stature.app.session.FakeAdministrativeRegionRepository
import com.stature.app.session.FakeChildRepository
import com.stature.app.session.FakeClock
import com.stature.app.session.FakeLocalUserRepository
import com.stature.app.session.FakeLocationProvider
import com.stature.app.session.FakeScreeningRepository
import com.stature.app.session.FakeSessionRepository
import com.stature.app.session.FakeSyncTrigger
import com.stature.app.session.MainDispatcherRule
import com.stature.app.session.TEST_BASE_TIME
import com.stature.app.session.testChild
import com.stature.app.session.testDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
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
import java.io.IOException
import java.util.concurrent.Executor

/**
 * Automated regression test deterministik (virtual coroutine time) untuk:
 * - Helper `awaitMinimumLoadingDuration`
 * - `RegionSetupViewModel` (onboarding download wilayah, minimum 1.000 ms)
 * - `ScreeningFormViewModel` (proses perhitungan hasil skrining, minimum 1.000 ms)
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MinimumLoadingDurationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private lateinit var db: StatureDatabase

    @Before
    fun setUp() {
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
    fun tearDown() {
        db.close()
    }

    private class FakeRegionApiService(
        var delayMs: Long = 0L,
        var failWith: Throwable? = null,
    ) : RegionApiService {
        var callCount: Int = 0
            private set

        override suspend fun getRegions(
            version: String?,
            expectedSession: SessionRequestTag?,
        ): Response<RegionResponseDto> {
            callCount++
            if (delayMs > 0L) delay(delayMs)
            failWith?.let { throw it }
            return Response.success(
                RegionResponseDto(
                    data = RegionDataDto(
                        upToDate = false,
                        version = "v2",
                        regions = listOf(
                            RegionDto(
                                id = "id-1",
                                _regionCode = DaoFixtures.village.regionCode,
                                _regionName = DaoFixtures.village.regionName,
                                _regionLevel = "VILLAGE",
                            ),
                        ),
                    ),
                ),
            )
        }
    }

    private class ControllableClassifier(
        var delayMs: Long = 0L,
        var shouldFail: Boolean = false,
    ) : StuntingClassifier {
        var callCount: Int = 0
            private set

        override suspend fun classify(input: InferenceInput): AppResult<InferenceResult, InferenceError> {
            callCount++
            if (delayMs > 0L) delay(delayMs)
            return if (shouldFail) {
                AppResult.Failure(InferenceError.RuntimeFailure(IllegalStateException("Simulated")))
            } else {
                AppResult.Success(InferenceResult(NutritionalStatus.NORMAL))
            }
        }
    }

    @Test
    fun `awaitMinimumLoadingDuration handles faster, equal, slower, and cancellation`() = runTest(mainDispatcherRule.testDispatcher) {
        // Faster: 200 ms elapsed -> waits exactly 800 ms
        val startFast = testScheduler.currentTime
        advanceTimeBy(200L)
        awaitMinimumLoadingDuration(startFast, DEFAULT_MIN_LOADING_DURATION_MS) { testScheduler.currentTime }
        assertEquals(1_000L, testScheduler.currentTime - startFast)

        // Equal: 1.000 ms elapsed -> waits 0 ms
        val startEqual = testScheduler.currentTime
        advanceTimeBy(1_000L)
        awaitMinimumLoadingDuration(startEqual, DEFAULT_MIN_LOADING_DURATION_MS) { testScheduler.currentTime }
        assertEquals(1_000L, testScheduler.currentTime - startEqual)

        // Slower: 1.500 ms elapsed -> waits 0 ms (no fixed additional delay)
        val startSlow = testScheduler.currentTime
        advanceTimeBy(1_500L)
        awaitMinimumLoadingDuration(startSlow, DEFAULT_MIN_LOADING_DURATION_MS) { testScheduler.currentTime }
        assertEquals(1_500L, testScheduler.currentTime - startSlow)

        // Cancellation-safe during wait
        var wasCanceled = false
        val startCancel = testScheduler.currentTime
        val job = launch {
            try {
                awaitMinimumLoadingDuration(startCancel, DEFAULT_MIN_LOADING_DURATION_MS) { testScheduler.currentTime }
            } catch (ce: CancellationException) {
                wasCanceled = true
                throw ce
            }
        }
        runCurrent()
        advanceTimeBy(300L)
        job.cancel()
        advanceUntilIdle()
        assertTrue(wasCanceled)
    }

    @Test
    fun `RegionSetupViewModel enforces 5000ms min loading without duplicate calls or error delay`() = runTest(mainDispatcherRule.testDispatcher) {
        db.administrativeRegionDao().upsertAll(
            listOf(DaoFixtures.province, DaoFixtures.regency, DaoFixtures.district, DaoFixtures.village),
        )
        db.localUserDao().upsert(DaoFixtures.localUser)
        val localUserRepo = FakeLocalUserRepository(
            LocalUser(DaoFixtures.localUser.userId, DaoFixtures.localUser.workRegionCode, DaoFixtures.localUser.lastLoginAt),
        )
        val regionRepo = AdministrativeRegionRepositoryImpl(db.administrativeRegionDao())
        val apiFast = FakeRegionApiService(delayMs = 200L)
        val sessionRepo = FakeSessionRepository(userId = DaoFixtures.localUser.userId)
        val syncUseCaseFast = SyncAdministrativeRegionsUseCase(
            regionApiService = apiFast,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = com.stature.app.domain.session.NoOpSessionCommitGate,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val vmFast = RegionSetupViewModel(syncUseCaseFast, regionRepo, localUserRepo, sessionRepo).apply {
            elapsedMillisProvider = { testScheduler.currentTime }
        }
        try {
            // Double call while active must NOT trigger duplicate API download
            runCurrent()
            vmFast.startRegionDownload()
            advanceTimeBy(500L)
            runCurrent()
            assertEquals(1, apiFast.callCount)
            assertTrue(vmFast.uiState.value.status is RegionSetupStatus.Loading)
            assertTrue(vmFast.uiState.value.progress in 0.0f..0.90f)
            assertTrue(vmFast.isProgressJobActive)

            // At 4.999 ms still loading and progress never reaches 100% before min duration completes
            advanceTimeBy(4_499L)
            runCurrent()
            assertTrue(vmFast.uiState.value.status is RegionSetupStatus.Loading)
            assertTrue(vmFast.uiState.value.progress <= 0.90f)

            // At 5.000 ms finishes with Success, progress = 1.0f, and progressJob stopped
            advanceTimeBy(1L)
            runCurrent()
            assertTrue(vmFast.uiState.value.status is RegionSetupStatus.Success)
            assertEquals(1.0f, vmFast.uiState.value.progress, 0.0f)
            assertFalse(vmFast.isProgressJobActive)
            assertEquals(1, apiFast.callCount)
        } finally {
            vmFast.viewModelScope.cancel()
        }

        // Exact 5.000 ms download finishes at 5.000 ms with 0 extra delay
        val apiExact = FakeRegionApiService(delayMs = 5_000L)
        val syncUseCaseExact = SyncAdministrativeRegionsUseCase(
            regionApiService = apiExact,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = com.stature.app.domain.session.NoOpSessionCommitGate,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val tExactStart = testScheduler.currentTime
        val vmExact = RegionSetupViewModel(syncUseCaseExact, regionRepo, localUserRepo, sessionRepo).apply {
            elapsedMillisProvider = { testScheduler.currentTime }
        }
        try {
            runCurrent()
            advanceTimeBy(4_999L)
            runCurrent()
            assertTrue(vmExact.uiState.value.status is RegionSetupStatus.Loading)
            assertTrue(vmExact.uiState.value.progress <= 0.90f)
            advanceTimeBy(1L)
            runCurrent()
            assertTrue(vmExact.uiState.value.status is RegionSetupStatus.Success)
            assertEquals(1.0f, vmExact.uiState.value.progress, 0.0f)
            assertFalse(vmExact.isProgressJobActive)
            assertEquals(5_000L, testScheduler.currentTime - tExactStart)
        } finally {
            vmExact.viewModelScope.cancel()
        }

        // Slow download (5.400 ms) must NOT add extra delay and caps progress at 90% until done
        val apiSlow = FakeRegionApiService(delayMs = 5_400L)
        val syncUseCaseSlow = SyncAdministrativeRegionsUseCase(
            regionApiService = apiSlow,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = com.stature.app.domain.session.NoOpSessionCommitGate,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val tSlowStart = testScheduler.currentTime
        val vmSlow = RegionSetupViewModel(syncUseCaseSlow, regionRepo, localUserRepo, sessionRepo).apply {
            elapsedMillisProvider = { testScheduler.currentTime }
        }
        try {
            runCurrent()
            advanceTimeBy(5_200L)
            runCurrent()
            assertTrue(vmSlow.uiState.value.status is RegionSetupStatus.Loading)
            assertTrue(vmSlow.uiState.value.progress <= 0.90f)
            advanceTimeBy(200L)
            runCurrent()
            assertTrue(vmSlow.uiState.value.status is RegionSetupStatus.Success)
            assertEquals(1.0f, vmSlow.uiState.value.progress, 0.0f)
            assertFalse(vmSlow.isProgressJobActive)
            assertEquals(5_400L, testScheduler.currentTime - tSlowStart)
        } finally {
            vmSlow.viewModelScope.cancel()
        }

        // Cancellation stops progress coroutine cleanly
        val apiCancel = FakeRegionApiService(delayMs = 2_000L)
        val syncUseCaseCancel = SyncAdministrativeRegionsUseCase(
            regionApiService = apiCancel,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = com.stature.app.domain.session.NoOpSessionCommitGate,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val vmCancel = RegionSetupViewModel(syncUseCaseCancel, regionRepo, localUserRepo, sessionRepo).apply {
            elapsedMillisProvider = { testScheduler.currentTime }
        }
        runCurrent()
        advanceTimeBy(400L)
        runCurrent()
        assertTrue(vmCancel.isProgressJobActive)
        vmCancel.viewModelScope.cancel()
        runCurrent()
        assertFalse(vmCancel.isProgressJobActive)

        // Failure with empty Room cache must show Error immediately (no min delay) & stop progress
        db.clearAllTables()
        val apiFail = FakeRegionApiService(delayMs = 150L, failWith = IOException("Offline"))
        val syncUseCaseFail = SyncAdministrativeRegionsUseCase(
            regionApiService = apiFail,
            database = db,
            regionDao = db.administrativeRegionDao(),
            localUserDao = db.localUserDao(),
            syncStateDao = db.syncStateDao(),
            sessionRepository = sessionRepo,
            commitGate = com.stature.app.domain.session.NoOpSessionCommitGate,
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
        val tFailStart = testScheduler.currentTime
        val vmFail = RegionSetupViewModel(syncUseCaseFail, regionRepo, localUserRepo, sessionRepo).apply {
            elapsedMillisProvider = { testScheduler.currentTime }
        }
        try {
            runCurrent()
            advanceTimeBy(150L)
            runCurrent()
            assertTrue(vmFail.uiState.value.status is RegionSetupStatus.Error)
            assertEquals(0.0f, vmFail.uiState.value.progress, 0.0f)
            assertFalse(vmFail.isProgressJobActive)
            assertEquals(150L, testScheduler.currentTime - tFailStart)
        } finally {
            vmFail.viewModelScope.cancel()
        }
    }

    @Test
    fun `ScreeningFormViewModel enforces 1000ms min loading on success and immediate feedback on error`() = runTest(mainDispatcherRule.testDispatcher) {
        val dispatchers = testDispatchers(mainDispatcherRule.testDispatcher)
        val clock = FakeClock(TEST_BASE_TIME)
        val childRepo = FakeChildRepository(listOf(testChild()), clock)
        val screeningRepo = FakeScreeningRepository(emptyList(), clock)
        val regionRepo = FakeAdministrativeRegionRepository()
        val sessionRepo = FakeSessionRepository()
        val localUserRepo = FakeLocalUserRepository()
        val checkSession = CheckSessionUseCase(sessionRepo, localUserRepo, clock)
        val syncTrigger = FakeSyncTrigger()

        fun buildVm(classifier: StuntingClassifier) = ScreeningFormViewModel(
            getChildDetailUseCase = GetChildDetailUseCase(childRepo),
            performScreeningUseCase = PerformScreeningUseCase(
                childRepository = childRepo,
                checkSessionUseCase = checkSession,
                sessionRepository = sessionRepo,
                administrativeRegionRepository = regionRepo,
                screeningRepository = screeningRepo,
                stuntingClassifier = classifier,
                syncTrigger = syncTrigger,
                clock = clock,
                commitGate = com.stature.app.domain.session.NoOpSessionCommitGate,
            ),
            checkSessionUseCase = checkSession,
            locationProvider = FakeLocationProvider(),
            localUserRepository = localUserRepo,
            administrativeRegionRepository = regionRepo,
            clock = clock,
            dispatchers = dispatchers,
            savedStateHandle = SavedStateHandle(mapOf("childId" to "child-1")),
        ).apply {
            elapsedMillisProvider = { testScheduler.currentTime }
        }

        // Fast submit (200 ms) -> stays loading until 1.000 ms, no duplicate submit
        val fastClassifier = ControllableClassifier(delayMs = 200L)
        val vmFast = buildVm(fastClassifier)
        try {
            advanceUntilIdle()
            vmFast.onAgeInputChanged("18")
            vmFast.onHeightInputChanged("80.0")

            val submitStart = testScheduler.currentTime
            vmFast.submitScreening()
            runCurrent()
            vmFast.submitScreening() // double submit ignored
            advanceTimeBy(500L)
            runCurrent()
            assertTrue(vmFast.uiState.value.isSubmitting)
            assertNull(vmFast.uiState.value.submissionSuccessScreeningId)
            assertEquals(1, fastClassifier.callCount)
            assertEquals(1, screeningRepo.createCallCount)

            advanceTimeBy(500L)
            runCurrent()
            assertFalse(vmFast.uiState.value.isSubmitting)
            assertNotNull(vmFast.uiState.value.submissionSuccessScreeningId)
            assertEquals(1_000L, testScheduler.currentTime - submitStart)
            assertEquals(1, fastClassifier.callCount)
            assertEquals(1, screeningRepo.createCallCount)
            assertEquals(1, syncTrigger.triggerCount)
        } finally {
            vmFast.viewModelScope.cancel()
        }

        // Slow submit (1.500 ms) -> finishes immediately with no fixed additional delay
        val slowClassifier = ControllableClassifier(delayMs = 1_500L)
        val vmSlow = buildVm(slowClassifier)
        try {
            advanceUntilIdle()
            vmSlow.onAgeInputChanged("18")
            vmSlow.onHeightInputChanged("80.0")
            val slowStart = testScheduler.currentTime
            vmSlow.submitScreening()
            runCurrent()
            advanceTimeBy(1_500L)
            runCurrent()
            assertFalse(vmSlow.uiState.value.isSubmitting)
            assertNotNull(vmSlow.uiState.value.submissionSuccessScreeningId)
            assertEquals(1_500L, testScheduler.currentTime - slowStart)
        } finally {
            vmSlow.viewModelScope.cancel()
        }

        // Error case (150 ms) -> dialog shown immediately without waiting for 1.000 ms
        val failingClassifier = ControllableClassifier(delayMs = 150L, shouldFail = true)
        val vmErr = buildVm(failingClassifier)
        try {
            advanceUntilIdle()
            vmErr.onAgeInputChanged("18")
            vmErr.onHeightInputChanged("80.0")
            val errorStart = testScheduler.currentTime
            vmErr.submitScreening()
            runCurrent()
            advanceTimeBy(150L)
            runCurrent()
            assertFalse(vmErr.uiState.value.isSubmitting)
            assertNotNull(vmErr.extras.value.calculationErrorKind)
            assertEquals(150L, testScheduler.currentTime - errorStart)
        } finally {
            vmErr.viewModelScope.cancel()
        }
    }
}
