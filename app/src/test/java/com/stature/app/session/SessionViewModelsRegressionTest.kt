package com.stature.app.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.CreateChildUseCase
import com.stature.app.domain.usecase.EditChildUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetChildScreeningsUseCase
import com.stature.app.domain.usecase.GetChildrenUseCase
import com.stature.app.domain.usecase.PerformScreeningUseCase
import com.stature.app.feature.child.detail.ChildDetailViewModel
import com.stature.app.feature.child.form.ChildFormViewModel
import com.stature.app.feature.child.list.ChildListViewModel
import com.stature.app.feature.screening.form.ScreeningFormViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.ZoneId

/**
 * Regression test ViewModel untuk validasi sesi, cross-expiry, recovery,
 * akses Detail Anak, dan isolasi SessionClock (TC-7.1B-10R-A s.d. 10R-M).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelsRegressionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class ViewModelHarness(
        initialChild: com.stature.app.domain.model.Child = testChild(),
    ) {
        val sessionClock = FakeClock(TEST_BASE_TIME)
        val appClock = FakeClock(TEST_BASE_TIME)
        val sessionRepo = FakeSessionRepository()
        val localUserRepo = FakeLocalUserRepository()
        val childRepo = FakeChildRepository(listOf(initialChild), appClock)
        val screeningRepo = FakeScreeningRepository(listOf(testScreening(childId = initialChild.childId)), appClock)
        val regionRepo = FakeAdministrativeRegionRepository()
        val classifier = FakeStuntingClassifier()
        val syncTrigger = FakeSyncTrigger()
        val locationProvider = FakeLocationProvider()

        val checkSessionUseCase = CheckSessionUseCase(sessionRepo, localUserRepo, sessionClock)
        val getChildDetailUseCase = GetChildDetailUseCase(childRepo)
        val getChildScreeningsUseCase = GetChildScreeningsUseCase(screeningRepo)
        val getChildrenUseCase = GetChildrenUseCase(childRepo)
        val commitGate = com.stature.app.domain.session.NoOpSessionCommitGate
        val createChildUseCase = CreateChildUseCase(childRepo, checkSessionUseCase, sessionRepo, syncTrigger, commitGate)
        val editChildUseCase = EditChildUseCase(childRepo, checkSessionUseCase, sessionRepo, syncTrigger, commitGate)
        val performScreeningUseCase = PerformScreeningUseCase(
            childRepository = childRepo,
            checkSessionUseCase = checkSessionUseCase,
            sessionRepository = sessionRepo,
            administrativeRegionRepository = regionRepo,
            screeningRepository = screeningRepo,
            stuntingClassifier = classifier,
            syncTrigger = syncTrigger,
            clock = appClock,
            commitGate = commitGate,
        )
    }

    @Test
    fun `TC_10R_E cross-expiry on open ScreeningForm rejects submit through actual domain validation`() = runTest {
        val h = ViewModelHarness()
        val dispatchers = testDispatchers(mainDispatcherRule.testDispatcher)
        val vm = ScreeningFormViewModel(
            getChildDetailUseCase = h.getChildDetailUseCase,
            performScreeningUseCase = h.performScreeningUseCase,
            checkSessionUseCase = h.checkSessionUseCase,
            locationProvider = h.locationProvider,
            localUserRepository = h.localUserRepo,
            administrativeRegionRepository = h.regionRepo,
            clock = h.appClock,
            dispatchers = dispatchers,
            savedStateHandle = SavedStateHandle(mapOf("childId" to "child-1")),
        )
        advanceUntilIdle()
        assertFalse(vm.extras.value.isSessionExpired)

        vm.onAgeInputChanged("18")
        vm.onHeightInputChanged("80.0")

        // Advance sessionClock past 7-day grace period while form stays open
        h.sessionClock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
        vm.submitScreening()
        advanceUntilIdle()

        assertTrue(vm.extras.value.isSessionExpired)
        assertNull(vm.uiState.value.submissionSuccessScreeningId)
        assertEquals(0, h.classifier.classifyCallCount)
        assertEquals(0, h.screeningRepo.createCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)

        // TC-10R-H: recover session
        h.sessionRepo.expiresAt = h.sessionClock.current.plusSeconds(3600).toString()
        vm.refreshSessionStatus()
        advanceUntilIdle()
        assertFalse(vm.extras.value.isSessionExpired)
    }

    @Test
    fun `TC_10R_F ChildDetail locks actions on expiry while keeping profile and history readable`() = runTest {
        val h = ViewModelHarness()
        h.sessionClock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
        val dispatchers = testDispatchers(mainDispatcherRule.testDispatcher)

        val vm = ChildDetailViewModel(
            getChildDetailUseCase = h.getChildDetailUseCase,
            getChildScreeningsUseCase = h.getChildScreeningsUseCase,
            checkSessionUseCase = h.checkSessionUseCase,
            administrativeRegionRepository = h.regionRepo,
            clock = h.appClock,
            dispatchers = dispatchers,
            savedStateHandle = SavedStateHandle(mapOf("childId" to "child-1")),
        )
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isSessionExpired)
        assertNotNull(vm.uiState.value.child)
        assertEquals(1, vm.uiState.value.screenings.size)
        assertTrue(vm.uiState.value.isActive)

        // Inactive child remains inactive even when session recovers
        val inactiveHarness = ViewModelHarness(initialChild = testChild(recordStatus = "INACTIVE"))
        val inactiveVm = ChildDetailViewModel(
            getChildDetailUseCase = inactiveHarness.getChildDetailUseCase,
            getChildScreeningsUseCase = inactiveHarness.getChildScreeningsUseCase,
            checkSessionUseCase = inactiveHarness.checkSessionUseCase,
            administrativeRegionRepository = inactiveHarness.regionRepo,
            clock = inactiveHarness.appClock,
            dispatchers = dispatchers,
            savedStateHandle = SavedStateHandle(mapOf("childId" to "child-1")),
        )
        advanceUntilIdle()
        assertFalse(inactiveVm.uiState.value.isSessionExpired)
        assertFalse(inactiveVm.uiState.value.isActive)
    }

    @Test
    fun `TC_10R_I cross-expiry on add ChildForm rejects save with zero writes`() = runTest {
        val h = ViewModelHarness()
        val dispatchers = testDispatchers(mainDispatcherRule.testDispatcher)
        val vm = ChildFormViewModel(
            createChildUseCase = h.createChildUseCase,
            editChildUseCase = h.editChildUseCase,
            getChildDetailUseCase = h.getChildDetailUseCase,
            checkSessionUseCase = h.checkSessionUseCase,
            localUserRepository = h.localUserRepo,
            administrativeRegionRepository = h.regionRepo,
            clock = h.appClock,
            dispatchers = dispatchers,
            savedStateHandle = SavedStateHandle(),
        )
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSessionExpired)

        vm.onNameChanged("Anak Baru")
        vm.onDateOfBirthChanged("2025-04-01")
        vm.onAddressChanged("Jl. Melati")

        // Advance sessionClock past 7-day grace before tapping Save
        h.sessionClock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
        vm.saveChild()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isSessionExpired)
        assertFalse(vm.uiState.value.saveSuccess)
        assertEquals(0, h.childRepo.createCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)
        assertEquals(1, h.childRepo.snapshot.size)
    }

    @Test
    fun `TC_10R_J cross-expiry on edit ChildForm preserves existing child data`() = runTest {
        val h = ViewModelHarness()
        val originalChild = h.childRepo.snapshot.first()
        val dispatchers = testDispatchers(mainDispatcherRule.testDispatcher)
        val vm = ChildFormViewModel(
            createChildUseCase = h.createChildUseCase,
            editChildUseCase = h.editChildUseCase,
            getChildDetailUseCase = h.getChildDetailUseCase,
            checkSessionUseCase = h.checkSessionUseCase,
            localUserRepository = h.localUserRepo,
            administrativeRegionRepository = h.regionRepo,
            clock = h.appClock,
            dispatchers = dispatchers,
            savedStateHandle = SavedStateHandle(mapOf("childId" to "child-1")),
        )
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSessionExpired)

        vm.onNameChanged("Nama Baru Seharusnya Ditolak")
        h.sessionClock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))
        vm.saveChild()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isSessionExpired)
        assertFalse(vm.uiState.value.saveSuccess)
        assertEquals(0, h.childRepo.editCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)
        assertEquals(originalChild, h.childRepo.snapshot.first())
    }

    @Test
    fun `TC_10R_M SessionClock shift does not affect ChildList todayDate or ChildForm DOB validation`() = runTest {
        val h = ViewModelHarness()
        // Shift ONLY sessionClock forward by +10 days
        h.sessionClock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(10))
        val dispatchers = testDispatchers(mainDispatcherRule.testDispatcher)

        val listVm = ChildListViewModel(
            getChildrenUseCase = h.getChildrenUseCase,
            checkSessionUseCase = h.checkSessionUseCase,
            clock = h.appClock,
            dispatchers = dispatchers,
        )
        try {
            runCurrent()
            assertTrue(listVm.uiState.value.isSessionExpired)
            assertEquals(
                TEST_BASE_TIME.atZone(ZoneId.systemDefault()).toLocalDate(),
                listVm.uiState.value.todayDate,
            )
            assertEquals(1, listVm.uiState.value.children.size)
        } finally {
            listVm.viewModelScope.cancel()
        }

        // ChildForm DOB validation still uses appClock (TEST_BASE_TIME = 2026-11-10)
        // So 2026-11-15 must be rejected as future date even though sessionClock is 2026-11-20!
        h.sessionRepo.expiresAt = h.sessionClock.current.plusSeconds(3600).toString()
        val formVm = ChildFormViewModel(
            createChildUseCase = h.createChildUseCase,
            editChildUseCase = h.editChildUseCase,
            getChildDetailUseCase = h.getChildDetailUseCase,
            checkSessionUseCase = h.checkSessionUseCase,
            localUserRepository = h.localUserRepo,
            administrativeRegionRepository = h.regionRepo,
            clock = h.appClock,
            dispatchers = dispatchers,
            savedStateHandle = SavedStateHandle(),
        )
        advanceUntilIdle()
        formVm.onNameChanged("Tes Tanggal")
        formVm.onDateOfBirthChanged("2026-11-15")
        formVm.onAddressChanged("Jl. Test")
        formVm.saveChild()
        advanceUntilIdle()

        assertEquals("Tanggal lahir tidak boleh di masa depan", formVm.uiState.value.dobError)
        assertEquals(0, h.childRepo.createCallCount)
    }
}
