package com.stature.app.profile

import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.model.AuthResult
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.feature.profile.ProfileViewModel
import com.stature.app.session.FakeAdministrativeRegionRepository
import com.stature.app.session.FakeLocalUserRepository
import com.stature.app.session.MainDispatcherRule
import com.stature.app.session.testDispatchers
import com.stature.app.sync.ControllableChildRepository
import com.stature.app.sync.ControllableScreeningRepository
import com.stature.app.sync.FakeSyncStatusObserver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Automated regression test deterministik untuk TC-7.1B-13 (Loading State Logout)
 * pada `ProfileViewModel`.
 *
 * Menggunakan fake `AuthRepository` berbasis `CompletableDeferred` sehingga tidak
 * menyentuh akun, storage, WorkManager, maupun database perangkat fisik.
 * Pengujian ini memverifikasi kontrak ViewModel/state, bukan rendering visual Compose
 * atau navigasi NavHost aktual.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileLogoutRegressionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class ControllableAuthRepository : AuthRepository {
        var logoutCallCount: Int = 0
            private set
        var gate: CompletableDeferred<Unit>? = null
        var exceptionToThrow: Exception? = null
        var onLogoutExecuted: (() -> Unit)? = null

        override suspend fun login(email: String, password: String): AppResult<AuthResult, LoginError> {
            error("Not expected in logout regression tests")
        }

        override suspend fun confirmAccountSwitch(confirmationId: String): AppResult<AuthResult, LoginError> {
            error("Not expected in logout regression tests")
        }

        override fun cancelAccountSwitch(confirmationId: String) = Unit

        override suspend fun confirmWorkRegionChange(confirmationId: String): AppResult<AuthResult, LoginError> {
            error("Not expected in logout regression tests")
        }

        override fun cancelWorkRegionChange(confirmationId: String) = Unit

        override suspend fun logout() {
            logoutCallCount++
            gate?.await()
            exceptionToThrow?.let { throw it }
            onLogoutExecuted?.invoke()
        }

        override suspend fun recoverPendingLogoutIfNeeded(): Boolean = false
    }

    private fun createViewModel(
        authRepo: ControllableAuthRepository,
        localUserRepo: FakeLocalUserRepository = FakeLocalUserRepository(),
    ): ProfileViewModel = ProfileViewModel(
        localUserRepository = localUserRepo,
        administrativeRegionRepository = FakeAdministrativeRegionRepository(),
        childRepository = ControllableChildRepository(),
        screeningRepository = ControllableScreeningRepository(),
        syncStatusObserver = FakeSyncStatusObserver(),
        authRepository = authRepo,
        dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
    )

    @Test
    fun `initial state is not loading logout dialog and cancel does not execute logout`() = runTest {
        val authRepo = ControllableAuthRepository()
        val vm = createViewModel(authRepo)
        try {
            advanceUntilIdle()
            // 1. Initial state
            assertFalse(vm.uiState.value.isLoggingOut)
            assertFalse(vm.uiState.value.showLogoutDialog)
            assertFalse(vm.uiState.value.logoutSuccess)
            assertFalse(vm.uiState.value.hasLogoutError)
            assertEquals(0, authRepo.logoutCallCount)

            // 2. Open and cancel dialog
            vm.onLogoutClicked()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.showLogoutDialog)
            assertFalse(vm.uiState.value.isLoggingOut)

            vm.onDismissLogoutDialog()
            advanceUntilIdle()
            assertFalse(vm.uiState.value.showLogoutDialog)
            assertFalse(vm.uiState.value.isLoggingOut)
            assertFalse(vm.uiState.value.logoutSuccess)
            assertEquals(0, authRepo.logoutCallCount)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `loading stays active prevents duplicate confirm and dismiss and navigates once`() = runTest {
        val localUserRepo = FakeLocalUserRepository()
        val gate = CompletableDeferred<Unit>()
        val authRepo = ControllableAuthRepository().apply {
            this.gate = gate
            onLogoutExecuted = { localUserRepo.user = null }
        }
        val vm = createViewModel(authRepo, localUserRepo)
        try {
            advanceUntilIdle()
            vm.onLogoutClicked()
            advanceUntilIdle()

            // 3. Start logout -> loading becomes active and stays active while awaiting gate
            vm.onConfirmLogout()
            runCurrent()
            assertTrue(vm.uiState.value.showLogoutDialog)
            assertTrue(vm.uiState.value.isLoggingOut)
            assertFalse(vm.uiState.value.logoutSuccess)
            assertEquals(1, authRepo.logoutCallCount)

            // 4. Repeated confirm calls while loading must NOT trigger duplicate logout
            vm.onConfirmLogout()
            vm.onConfirmLogout()
            runCurrent()
            assertEquals(1, authRepo.logoutCallCount)
            assertTrue(vm.uiState.value.isLoggingOut)

            // 10. Dismiss attempt while loading must be ignored cleanly
            vm.onDismissLogoutDialog()
            runCurrent()
            assertTrue(vm.uiState.value.showLogoutDialog)
            assertTrue(vm.uiState.value.isLoggingOut)
            assertEquals(1, authRepo.logoutCallCount)

            // 5 & 6. Complete logout -> loading stops, dialog closes, single nav event emitted
            gate.complete(Unit)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isLoggingOut)
            assertFalse(vm.uiState.value.showLogoutDialog)
            assertTrue(vm.uiState.value.logoutSuccess)
            assertFalse(vm.uiState.value.hasLogoutError)
            assertEquals(1, authRepo.logoutCallCount)

            // 7. Navigation event cleared after consumption and not emitted again
            vm.onLogoutNavigated()
            advanceUntilIdle()
            assertFalse(vm.uiState.value.logoutSuccess)
            assertFalse(vm.uiState.value.isLoggingOut)
        } finally {
            vm.viewModelScope.cancel()
        }
    }

    @Test
    fun `exception before session change clears loading prevents navigation and allows retry`() = runTest {
        val localUserRepo = FakeLocalUserRepository()
        val initialUser = localUserRepo.user
        val authRepo = ControllableAuthRepository().apply {
            exceptionToThrow = IllegalStateException("Simulated failure before clearing session")
        }
        val vm = createViewModel(authRepo, localUserRepo)
        try {
            advanceUntilIdle()
            vm.onLogoutClicked()
            advanceUntilIdle()

            // 8. Failure must stop loading, surface error, emit no nav event, and preserve session
            vm.onConfirmLogout()
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isLoggingOut)
            assertFalse(vm.uiState.value.showLogoutDialog)
            assertFalse(vm.uiState.value.logoutSuccess)
            assertTrue(vm.uiState.value.hasLogoutError)
            assertEquals(1, authRepo.logoutCallCount)
            assertEquals(initialUser, localUserRepo.user)

            // 9. User can reopen dialog and retry logout cleanly after failure
            authRepo.exceptionToThrow = null
            authRepo.onLogoutExecuted = { localUserRepo.user = null }
            vm.onLogoutClicked()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.showLogoutDialog)
            assertFalse(vm.uiState.value.hasLogoutError)

            vm.onConfirmLogout()
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isLoggingOut)
            assertFalse(vm.uiState.value.showLogoutDialog)
            assertTrue(vm.uiState.value.logoutSuccess)
            assertFalse(vm.uiState.value.hasLogoutError)
            assertEquals(2, authRepo.logoutCallCount)
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
