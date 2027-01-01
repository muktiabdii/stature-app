package com.stature.app.session

import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.usecase.CheckSessionUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

/**
 * Regression test untuk [CheckSessionUseCase] (TC-7.1B-10R-A s.d. 10R-D).
 */
class CheckSessionUseCaseRegressionTest {

    @Test
    fun `TC_10R_A active when current time is before expiresAt`() = runTest {
        val clock = FakeClock(TEST_EXPIRES_AT.minusSeconds(1))
        val useCase = CheckSessionUseCase(
            sessionRepository = FakeSessionRepository(),
            localUserRepository = FakeLocalUserRepository(),
            clock = clock,
        )

        val status = useCase()
        assertTrue(status is SessionStatus.Active)
        assertEquals(TEST_USER_ID, (status as SessionStatus.Active).user.userId)
    }

    @Test
    fun `TC_10R_B offline grace period boundary at expiresAt and 1 second before deadline`() = runTest {
        val clock = FakeClock(TEST_EXPIRES_AT)
        val useCase = CheckSessionUseCase(
            sessionRepository = FakeSessionRepository(),
            localUserRepository = FakeLocalUserRepository(),
            clock = clock,
        )

        // Exactly at expiresAt -> OfflineGracePeriod
        assertTrue(useCase() is SessionStatus.OfflineGracePeriod)

        // 1 second before expiresAt + 7 days -> still OfflineGracePeriod
        clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(7)).minusSeconds(1)
        assertTrue(useCase() is SessionStatus.OfflineGracePeriod)
    }

    @Test
    fun `TC_10R_B_C expired exactly at expiresAt plus 7 days and beyond`() = runTest {
        val clock = FakeClock(TEST_EXPIRES_AT.plus(Duration.ofDays(7)))
        val useCase = CheckSessionUseCase(
            sessionRepository = FakeSessionRepository(),
            localUserRepository = FakeLocalUserRepository(),
            clock = clock,
        )

        assertEquals(SessionStatus.Expired, useCase())

        clock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(10))
        assertEquals(SessionStatus.Expired, useCase())
    }

    @Test
    fun `TC_10R_D unauthenticated when token missing`() = runTest {
        val useCase = CheckSessionUseCase(
            sessionRepository = FakeSessionRepository(token = null),
            localUserRepository = FakeLocalUserRepository(),
            clock = FakeClock(TEST_BASE_TIME),
        )
        assertEquals(SessionStatus.Unauthenticated, useCase())
    }

    @Test
    fun `TC_10R_D unauthenticated when expiresAt missing or invalid`() = runTest {
        val missingUseCase = CheckSessionUseCase(
            sessionRepository = FakeSessionRepository(expiresAt = null),
            localUserRepository = FakeLocalUserRepository(),
            clock = FakeClock(TEST_BASE_TIME),
        )
        assertEquals(SessionStatus.Unauthenticated, missingUseCase())

        val invalidUseCase = CheckSessionUseCase(
            sessionRepository = FakeSessionRepository(expiresAt = "not-a-valid-iso-timestamp"),
            localUserRepository = FakeLocalUserRepository(),
            clock = FakeClock(TEST_BASE_TIME),
        )
        assertEquals(SessionStatus.Unauthenticated, invalidUseCase())
    }

    @Test
    fun `TC_10R_D unauthenticated when localUser missing`() = runTest {
        val useCase = CheckSessionUseCase(
            sessionRepository = FakeSessionRepository(),
            localUserRepository = FakeLocalUserRepository(initialUser = null),
            clock = FakeClock(TEST_BASE_TIME),
        )
        assertEquals(SessionStatus.Unauthenticated, useCase())
    }
}
