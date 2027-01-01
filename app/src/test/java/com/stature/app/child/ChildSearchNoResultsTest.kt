package com.stature.app.child

import androidx.lifecycle.viewModelScope
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetActiveChildrenUseCase
import com.stature.app.domain.usecase.GetChildrenUseCase
import com.stature.app.feature.child.list.ChildListViewModel
import com.stature.app.feature.screening.select.SelectChildViewModel
import com.stature.app.session.FakeClock
import com.stature.app.session.FakeLocalUserRepository
import com.stature.app.session.FakeSessionRepository
import com.stature.app.session.MainDispatcherRule
import com.stature.app.session.TEST_BASE_TIME
import com.stature.app.session.testChild
import com.stature.app.session.testDispatchers
import com.stature.app.sync.ControllableChildRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Automated regression test untuk TC-7.1B-05 (Search No Results) pada
 * `ChildListViewModel` dan `SelectChildViewModel`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChildSearchNoResultsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createChildListViewModel(
        childRepo: ControllableChildRepository,
    ): ChildListViewModel {
        val checkSession = CheckSessionUseCase(
            sessionRepository = FakeSessionRepository(),
            localUserRepository = FakeLocalUserRepository(),
            clock = FakeClock(TEST_BASE_TIME),
        )
        return ChildListViewModel(
            getChildrenUseCase = GetChildrenUseCase(childRepo),
            checkSessionUseCase = checkSession,
            clock = FakeClock(TEST_BASE_TIME),
            dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
        )
    }

    private fun createSelectChildViewModel(
        childRepo: ControllableChildRepository,
    ): SelectChildViewModel = SelectChildViewModel(
        getActiveChildrenUseCase = GetActiveChildrenUseCase(childRepo),
        clock = FakeClock(TEST_BASE_TIME),
        dispatchers = testDispatchers(mainDispatcherRule.testDispatcher),
    )

    @Test
    fun `ChildListViewModel distinguishes match, no results, clear, empty, and error`() = runTest {
        val child1 = testChild(childId = "c1", name = "Naura Aulia")
        val child2 = testChild(childId = "c2", name = "Budi Santoso")
        val childRepo = ControllableChildRepository(listOf(child1, child2))
        val vm = createChildListViewModel(childRepo)
        try {
            runCurrent()
            assertEquals(2, vm.uiState.value.children.size)
            assertNull(vm.uiState.value.errorMessageRes)

            // Match query
            vm.onSearchQueryChanged("Nau")
            assertEquals(listOf("c1"), vm.uiState.value.children.map { it.childId })

            // Non-matching query -> no results condition
            vm.onSearchQueryChanged("Zzz")
            assertTrue(vm.uiState.value.children.isEmpty())
            assertTrue(vm.uiState.value.searchQuery.isNotBlank())
            assertNull(vm.uiState.value.errorMessageRes)

            // Clear query -> restores full list
            vm.onSearchQueryChanged("")
            assertEquals(2, vm.uiState.value.children.size)

            // Truly empty list -> blank query + empty children
            childRepo.emitChildren(emptyList())
            runCurrent()
            assertTrue(vm.uiState.value.children.isEmpty())
            assertTrue(vm.uiState.value.searchQuery.isBlank())
            assertNull(vm.uiState.value.errorMessageRes)
        } finally {
            vm.viewModelScope.cancel()
        }

        // Load error must NOT be treated as no-search-results
        val errorRepo = ControllableChildRepository().apply { throwOnObserve = true }
        val errorVm = createChildListViewModel(errorRepo)
        try {
            runCurrent()
            assertFalse(errorVm.uiState.value.isLoading)
            assertNotNull(errorVm.uiState.value.errorMessageRes)
            assertTrue(errorVm.uiState.value.children.isEmpty())
        } finally {
            errorVm.viewModelScope.cancel()
        }
    }

    @Test
    fun `SelectChildViewModel distinguishes match, no results, clear, empty, and error`() = runTest {
        val child1 = testChild(childId = "c1", name = "Naura Aulia")
        val child2 = testChild(childId = "c2", name = "Budi Santoso")
        val childRepo = ControllableChildRepository(listOf(child1, child2))
        val vm = createSelectChildViewModel(childRepo)
        try {
            runCurrent()
            assertTrue(vm.uiState.value.hasAnyActiveChild)
            assertEquals(2, vm.uiState.value.children.size)
            assertNull(vm.uiState.value.errorMessage)

            // Match query
            vm.onSearchQueryChanged("Bud")
            assertEquals(listOf("c2"), vm.uiState.value.children.map { it.childId })

            // Non-matching query -> no results condition
            vm.onSearchQueryChanged("TidakAda")
            assertTrue(vm.uiState.value.hasAnyActiveChild)
            assertTrue(vm.uiState.value.children.isEmpty())
            assertTrue(vm.uiState.value.searchQuery.isNotBlank())
            assertNull(vm.uiState.value.errorMessage)

            // Clear query -> restores full list
            vm.onSearchQueryChanged("")
            assertEquals(2, vm.uiState.value.children.size)

            // Truly empty active children
            childRepo.emitChildren(emptyList())
            runCurrent()
            assertFalse(vm.uiState.value.hasAnyActiveChild)
            assertTrue(vm.uiState.value.children.isEmpty())
            assertNull(vm.uiState.value.errorMessage)
        } finally {
            vm.viewModelScope.cancel()
        }

        // Load error must NOT be treated as no-search-results
        val errorRepo = ControllableChildRepository().apply { throwOnObserve = true }
        val errorVm = createSelectChildViewModel(errorRepo)
        try {
            runCurrent()
            assertFalse(errorVm.uiState.value.isLoading)
            assertNotNull(errorVm.uiState.value.errorMessage)
        } finally {
            errorVm.viewModelScope.cancel()
        }
    }
}
