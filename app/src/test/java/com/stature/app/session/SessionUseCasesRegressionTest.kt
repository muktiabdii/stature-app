package com.stature.app.session

import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.model.Gender
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.CreateChildUseCase
import com.stature.app.domain.usecase.EditChildUseCase
import com.stature.app.domain.usecase.PerformScreeningError
import com.stature.app.domain.usecase.PerformScreeningUseCase
import com.stature.app.domain.usecase.SaveChildError
import com.stature.app.domain.usecase.ScreeningLocationInput
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

/**
 * Regression test domain layer untuk validasi sesi pada [PerformScreeningUseCase],
 * [CreateChildUseCase], dan [EditChildUseCase] (TC-7.1B-10R-A s.d. 10R-M).
 */
class SessionUseCasesRegressionTest {

    private class Harness(
        initialSessionClock: FakeClock = FakeClock(TEST_BASE_TIME),
        initialAppClock: FakeClock = FakeClock(TEST_BASE_TIME),
        initialSessionRepo: FakeSessionRepository = FakeSessionRepository(),
        initialLocalUserRepo: FakeLocalUserRepository = FakeLocalUserRepository(),
    ) {
        val sessionClock = initialSessionClock
        val appClock = initialAppClock
        val sessionRepo = initialSessionRepo
        val localUserRepo = initialLocalUserRepo
        val childRepo = FakeChildRepository(listOf(testChild()), appClock)
        val screeningRepo = FakeScreeningRepository(listOf(testScreening()), appClock)
        val regionRepo = FakeAdministrativeRegionRepository()
        val classifier = FakeStuntingClassifier()
        val syncTrigger = FakeSyncTrigger()

        val checkSessionUseCase = CheckSessionUseCase(sessionRepo, localUserRepo, sessionClock)
        val commitGate = com.stature.app.domain.session.NoOpSessionCommitGate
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
        val createChildUseCase = CreateChildUseCase(childRepo, checkSessionUseCase, sessionRepo, syncTrigger, commitGate)
        val editChildUseCase = EditChildUseCase(childRepo, checkSessionUseCase, sessionRepo, syncTrigger, commitGate)
    }

    @Test
    fun `TC_10R_A active session allows screening create and edit`() = runTest {
        val h = Harness()

        val scrResult = h.performScreeningUseCase(
            childId = "child-1",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Manual(TEST_VILLAGE_CODE),
            customAgeMonths = 18,
        )
        assertTrue(scrResult is AppResult.Success)
        assertEquals(1, h.classifier.classifyCallCount)
        assertEquals(1, h.screeningRepo.createCallCount)

        val createResult = h.createChildUseCase(
            name = "Budi Baru",
            dateOfBirth = "2025-01-10",
            gender = Gender.MALE.name,
            address = "Jl. Kenanga",
            createdByUserId = TEST_USER_ID,
            assignedRegionCode = TEST_VILLAGE_CODE,
        )
        assertTrue(createResult is AppResult.Success)
        assertEquals(1, h.childRepo.createCallCount)

        val editResult = h.editChildUseCase(
            childId = "child-1",
            name = "Naura Updated",
            dateOfBirth = "2025-05-10",
            gender = Gender.FEMALE.name,
            address = "Jl. Mawar No. 9",
            updatedByUserId = TEST_USER_ID,
        )
        assertTrue(editResult is AppResult.Success)
        assertEquals(1, h.childRepo.editCallCount)
        assertEquals(3, h.syncTrigger.triggerCount)
    }

    @Test
    fun `TC_10R_B_M offline grace period allows operations and keeps data timestamps on AppClock`() = runTest {
        val h = Harness()
        // Shift ONLY sessionClock into grace period (expiresAt + 3 days)
        h.sessionClock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(3))
        // appClock remains at TEST_BASE_TIME
        assertEquals(TEST_BASE_TIME, h.appClock.now())

        val scrResult = h.performScreeningUseCase(
            childId = "child-1",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Gps(-7.98, 112.63),
            customAgeMonths = 18,
        )
        assertTrue(scrResult is AppResult.Success)
        val savedScreening = (scrResult as AppResult.Success).value
        assertEquals(TEST_BASE_TIME.toString(), savedScreening.screenedAt)

        val createResult = h.createChildUseCase(
            name = "Raka Grace",
            dateOfBirth = "2025-02-01",
            gender = Gender.MALE.name,
            address = "Jl. Anggrek",
            createdByUserId = TEST_USER_ID,
            assignedRegionCode = TEST_VILLAGE_CODE,
        )
        assertTrue(createResult is AppResult.Success)
        val newChild = h.childRepo.snapshot.last()
        assertEquals(TEST_BASE_TIME.toString(), newChild.createdAt)
        assertEquals(TEST_BASE_TIME.toString(), newChild.updatedAt)

        val editResult = h.editChildUseCase(
            childId = "child-1",
            name = "Naura Grace Edit",
            dateOfBirth = "2025-05-10",
            gender = Gender.FEMALE.name,
            address = "Jl. Melati No. 2",
            updatedByUserId = TEST_USER_ID,
        )
        assertTrue(editResult is AppResult.Success)
        assertEquals(TEST_BASE_TIME.toString(), h.childRepo.getChildById("child-1")?.updatedAt)
    }

    @Test
    fun `TC_10R_C_G expired session rejects all mutations with zero side effects`() = runTest {
        val h = Harness()
        val originalChildren = h.childRepo.snapshot
        val originalScreenings = h.screeningRepo.snapshot
        h.sessionClock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(7))

        val scrResult = h.performScreeningUseCase(
            childId = "child-1",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Gps(-7.98, 112.63),
            customAgeMonths = 18,
        )
        assertEquals(AppResult.Failure(PerformScreeningError.UserNotAuthenticated), scrResult)

        val createResult = h.createChildUseCase(
            name = "Should Not Save",
            dateOfBirth = "2025-01-01",
            gender = Gender.MALE.name,
            address = "Jl. X",
            createdByUserId = TEST_USER_ID,
            assignedRegionCode = TEST_VILLAGE_CODE,
        )
        assertEquals(AppResult.Failure(SaveChildError.UserNotAuthenticated), createResult)

        val editResult = h.editChildUseCase(
            childId = "child-1",
            name = "Should Not Edit",
            dateOfBirth = "2025-05-10",
            gender = Gender.FEMALE.name,
            address = "Jl. Y",
            updatedByUserId = TEST_USER_ID,
        )
        assertEquals(AppResult.Failure(SaveChildError.UserNotAuthenticated), editResult)

        assertEquals(0, h.classifier.classifyCallCount)
        assertEquals(0, h.screeningRepo.createCallCount)
        assertEquals(0, h.childRepo.createCallCount)
        assertEquals(0, h.childRepo.editCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)
        assertEquals(originalChildren, h.childRepo.snapshot)
        assertEquals(originalScreenings, h.screeningRepo.snapshot)
    }

    @Test
    fun `TC_10R_D unauthenticated conditions reject all mutations without inference or writes`() = runTest {
        val configs = listOf(
            Triple<String?, String?, Boolean>(null, TEST_EXPIRES_AT.toString(), true),
            Triple<String?, String?, Boolean>("jwt", "invalid-date", true),
            Triple<String?, String?, Boolean>("jwt", TEST_EXPIRES_AT.toString(), false),
        )

        for ((token, expiresAt, hasUser) in configs) {
            val h = Harness(
                initialSessionRepo = FakeSessionRepository(token = token, expiresAt = expiresAt),
                initialLocalUserRepo = FakeLocalUserRepository(if (hasUser) testLocalUser() else null),
            )
            assertEquals(
                AppResult.Failure(PerformScreeningError.UserNotAuthenticated),
                h.performScreeningUseCase(
                    childId = "child-1",
                    heightCm = 80.0f,
                    locationInput = ScreeningLocationInput.Gps(-7.98, 112.63),
                    customAgeMonths = 18,
                ),
            )
            assertEquals(
                AppResult.Failure(SaveChildError.UserNotAuthenticated),
                h.createChildUseCase("A", "2025-01-01", "MALE", "Jl. A", TEST_USER_ID, TEST_VILLAGE_CODE),
            )
            assertEquals(
                AppResult.Failure(SaveChildError.UserNotAuthenticated),
                h.editChildUseCase("child-1", "B", "2025-01-01", "FEMALE", "Jl. B", TEST_USER_ID),
            )
            assertEquals(0, h.classifier.classifyCallCount)
            assertEquals(0, h.screeningRepo.createCallCount)
            assertEquals(0, h.childRepo.createCallCount)
            assertEquals(0, h.childRepo.editCallCount)
            assertEquals(0, h.syncTrigger.triggerCount)
        }
    }

    @Test
    fun `TC_10R_H session recovery re-enables screening create and edit with old data intact`() = runTest {
        val h = Harness()
        h.sessionClock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(8))

        assertTrue(
            h.performScreeningUseCase(
                childId = "child-1",
                heightCm = 80.0f,
                locationInput = ScreeningLocationInput.Gps(-7.98, 112.63),
                customAgeMonths = 18,
            ) is AppResult.Failure,
        )

        // Renew session token expiry
        h.sessionRepo.expiresAt = h.sessionClock.current.plusSeconds(3600).toString()

        assertTrue(
            h.performScreeningUseCase(
                childId = "child-1",
                heightCm = 80.0f,
                locationInput = ScreeningLocationInput.Gps(-7.98, 112.63),
                customAgeMonths = 18,
            ) is AppResult.Success,
        )
        assertTrue(
            h.createChildUseCase("Anak Baru", "2025-03-01", "MALE", "Jl. Baru", TEST_USER_ID, TEST_VILLAGE_CODE)
                is AppResult.Success,
        )
        assertTrue(
            h.editChildUseCase("child-1", "Naura Pulih", "2025-05-10", "FEMALE", "Jl. Baru", TEST_USER_ID)
                is AppResult.Success,
        )
        // Old screening still present + 1 new screening
        assertEquals(2, h.screeningRepo.snapshot.size)
        assertEquals(2, h.childRepo.snapshot.size)
    }

    @Test
    fun `TC_10R_K session expiring during inference blocks save and sync`() = runTest {
        val h = Harness()
        h.classifier.onClassify = {
            // Advance ONLY sessionClock past 7-day grace while ONNX inference is running
            h.sessionClock.current = TEST_EXPIRES_AT.plus(Duration.ofDays(7))
        }

        val result = h.performScreeningUseCase(
            childId = "child-1",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Gps(-7.98, 112.63),
            customAgeMonths = 18,
        )

        assertEquals(AppResult.Failure(PerformScreeningError.UserNotAuthenticated), result)
        assertEquals(1, h.classifier.classifyCallCount)
        assertEquals(0, h.screeningRepo.createCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)
    }

    @Test
    fun `TC_10R_L account switch during inference blocks save with wrong userId`() = runTest {
        val h = Harness()
        h.classifier.onClassify = {
            // Switch active account during inference
            h.localUserRepo.user = testLocalUser(userId = TEST_OTHER_USER_ID)
        }

        val result = h.performScreeningUseCase(
            childId = "child-1",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Gps(-7.98, 112.63),
            customAgeMonths = 18,
        )

        assertEquals(AppResult.Failure(PerformScreeningError.UserNotAuthenticated), result)
        assertEquals(1, h.classifier.classifyCallCount)
        assertEquals(0, h.screeningRepo.createCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)
    }

    @Test
    fun `TC_10R_M create and edit reject mismatched userId from caller`() = runTest {
        val h = Harness()

        val createResult = h.createChildUseCase(
            name = "Anak Salah User",
            dateOfBirth = "2025-01-01",
            gender = Gender.MALE.name,
            address = "Jl. X",
            createdByUserId = TEST_OTHER_USER_ID,
            assignedRegionCode = TEST_VILLAGE_CODE,
        )
        assertEquals(AppResult.Failure(SaveChildError.UserNotAuthenticated), createResult)

        val editResult = h.editChildUseCase(
            childId = "child-1",
            name = "Edit Salah User",
            dateOfBirth = "2025-05-10",
            gender = Gender.FEMALE.name,
            address = "Jl. Y",
            updatedByUserId = TEST_OTHER_USER_ID,
        )
        assertEquals(AppResult.Failure(SaveChildError.UserNotAuthenticated), editResult)
        assertEquals(0, h.childRepo.createCallCount)
        assertEquals(0, h.childRepo.editCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)
    }

    @Test
    fun `AC06_AC14 manual location validates valid blank mismatched and non-village regions with zero side effects`() = runTest {
        val h = Harness()
        val originalScreenings = h.screeningRepo.snapshot

        // 1. Blank / whitespace manual region
        val blankResult = h.performScreeningUseCase(
            childId = "child-1",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Manual("   "),
            customAgeMonths = 18,
        )
        assertTrue(blankResult is AppResult.Failure && blankResult.error is PerformScreeningError.InvalidLocation)

        // 2. Manual region different from authenticated workRegionCode
        val mismatchResult = h.performScreeningUseCase(
            childId = "child-1",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Manual("35.07.13.9999"),
            customAgeMonths = 18,
        )
        assertTrue(mismatchResult is AppResult.Failure && mismatchResult.error is PerformScreeningError.InvalidLocation)

        assertEquals(0, h.classifier.classifyCallCount)
        assertEquals(0, h.screeningRepo.createCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)
        assertEquals(originalScreenings, h.screeningRepo.snapshot)

        // 3. Non-VILLAGE region matching workRegionCode (DISTRICT)
        val districtRegion = com.stature.app.domain.model.AdministrativeRegion(
            regionCode = TEST_VILLAGE_CODE,
            regionName = "Kecamatan Uji",
            regionLevel = "DISTRICT",
            parentCode = "35.73",
        )
        val nonVillageRegionRepo = object : com.stature.app.domain.repository.AdministrativeRegionRepository {
            override suspend fun upsertRegion(regionCode: String, regionName: String, regionLevel: String, parentCode: String?) {}
            override suspend fun upsertRegions(regions: List<com.stature.app.domain.model.AdministrativeRegion>) {}
            override suspend fun getRegionByCode(regionCode: String) = if (regionCode == TEST_VILLAGE_CODE) districtRegion else null
            override suspend fun getRegionsByLevel(regionLevel: String) = listOf(districtRegion)
            override suspend fun getChildRegions(parentCode: String) = emptyList<com.stature.app.domain.model.AdministrativeRegion>()
            override fun observeRegionsByLevel(regionLevel: String) = kotlinx.coroutines.flow.MutableStateFlow(listOf(districtRegion))
            override fun observeChildRegions(parentCode: String) = kotlinx.coroutines.flow.MutableStateFlow(emptyList<com.stature.app.domain.model.AdministrativeRegion>())
            override suspend fun getAllRegions() = listOf(districtRegion)
            override suspend fun countRegions() = 1
            override suspend fun countRegionsByLevel(regionLevel: String) = 1
            override suspend fun resolveRegionHierarchy(villageCode: String) = "Kecamatan Uji"
        }
        val nonVillageUseCase = PerformScreeningUseCase(
            childRepository = h.childRepo,
            checkSessionUseCase = h.checkSessionUseCase,
            sessionRepository = h.sessionRepo,
            administrativeRegionRepository = nonVillageRegionRepo,
            screeningRepository = h.screeningRepo,
            stuntingClassifier = h.classifier,
            syncTrigger = h.syncTrigger,
            clock = h.appClock,
            commitGate = h.commitGate,
        )
        val nonVillageResult = nonVillageUseCase(
            childId = "child-1",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Manual(TEST_VILLAGE_CODE),
            customAgeMonths = 18,
        )
        assertTrue(nonVillageResult is AppResult.Failure && nonVillageResult.error is PerformScreeningError.InvalidLocation)
        assertEquals(0, h.classifier.classifyCallCount)
        assertEquals(0, h.screeningRepo.createCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)
        assertEquals(originalScreenings, h.screeningRepo.snapshot)

        // 4. Valid manual region matching workRegionCode & VILLAGE
        val validResult = h.performScreeningUseCase(
            childId = "child-1",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Manual(TEST_VILLAGE_CODE),
            customAgeMonths = 18,
        )
        assertTrue(validResult is AppResult.Success)
        val saved = (validResult as AppResult.Success).value
        assertEquals("MANUAL", saved.locationSource)
        assertEquals(TEST_VILLAGE_CODE, saved.manualRegionCode)
        assertEquals(null, saved.latitude)
        assertEquals(null, saved.longitude)
        assertEquals(1, h.classifier.classifyCallCount)
        assertEquals(1, h.screeningRepo.createCallCount)
        assertEquals(1, h.syncTrigger.triggerCount)
    }

    @Test
    fun `AC11 inactive child profile is rejected without inference db write or sync trigger`() = runTest {
        val h = Harness()
        val inactiveChild = testChild(childId = "child-inactive", recordStatus = "INACTIVE")
        val childRepoWithInactive = FakeChildRepository(listOf(inactiveChild), h.appClock)
        val originalScreenings = h.screeningRepo.snapshot
        val useCase = PerformScreeningUseCase(
            childRepository = childRepoWithInactive,
            checkSessionUseCase = h.checkSessionUseCase,
            sessionRepository = h.sessionRepo,
            administrativeRegionRepository = h.regionRepo,
            screeningRepository = h.screeningRepo,
            stuntingClassifier = h.classifier,
            syncTrigger = h.syncTrigger,
            clock = h.appClock,
            commitGate = h.commitGate,
        )

        val result = useCase(
            childId = "child-inactive",
            heightCm = 80.0f,
            locationInput = ScreeningLocationInput.Gps(-7.98, 112.63),
            customAgeMonths = 18,
        )

        assertEquals(AppResult.Failure(PerformScreeningError.ChildInactive), result)
        assertEquals(0, h.classifier.classifyCallCount)
        assertEquals(0, h.screeningRepo.createCallCount)
        assertEquals(0, h.syncTrigger.triggerCount)
        assertEquals(originalScreenings, h.screeningRepo.snapshot)
    }
}
