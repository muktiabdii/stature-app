package com.stature.app.session

import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.inference.InferenceError
import com.stature.app.domain.inference.InferenceInput
import com.stature.app.domain.inference.InferenceResult
import com.stature.app.domain.inference.StuntingClassifier
import com.stature.app.domain.location.LocationCoordinates
import com.stature.app.domain.location.LocationError
import com.stature.app.domain.location.LocationProvider
import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.AdministrativeRegion
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.DataOwnership
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.model.NutritionalStatus
import com.stature.app.domain.model.PendingServerChange
import com.stature.app.domain.model.Screening
import com.stature.app.domain.model.SessionSnapshot
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.repository.ResolveConflictResult
import com.stature.app.domain.repository.SaveConflictResult
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.sync.SyncTrigger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.Instant
import java.util.UUID

internal const val TEST_VILLAGE_CODE = "35.73.01.1001"
internal const val TEST_USER_ID = "user-nakes-1"
internal const val TEST_OTHER_USER_ID = "user-nakes-2"
internal val TEST_BASE_TIME: Instant = Instant.parse("2026-11-10T08:00:00Z")
internal val TEST_EXPIRES_AT: Instant = TEST_BASE_TIME.plusSeconds(3600)

internal fun testLocalUser(
    userId: String = TEST_USER_ID,
    workRegionCode: String = TEST_VILLAGE_CODE,
    lastLoginAt: String = TEST_BASE_TIME.toString(),
) = LocalUser(
    userId = userId,
    workRegionCode = workRegionCode,
    lastLoginAt = lastLoginAt,
    name = "Sari Wulandari",
    email = "sari@example.id",
)

internal fun testChild(
    childId: String = "child-1",
    name: String = "Naura Aulia",
    dateOfBirth: String = "2025-05-10",
    gender: Gender = Gender.FEMALE,
    address: String = "Jl. Melati No. 1",
    assignedRegionCode: String = TEST_VILLAGE_CODE,
    recordStatus: String = "ACTIVE",
    createdByUserId: String = TEST_USER_ID,
    updatedByUserId: String? = null,
    createdAt: String = TEST_BASE_TIME.toString(),
    updatedAt: String = TEST_BASE_TIME.toString(),
) = Child(
    childId = childId,
    name = name,
    dateOfBirth = dateOfBirth,
    gender = gender,
    address = address,
    assignedRegionCode = assignedRegionCode,
    recordStatus = recordStatus,
    createdByUserId = createdByUserId,
    updatedByUserId = updatedByUserId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = "SYNCED",
    syncAttemptCount = 0,
    lastSyncError = null,
    syncedAt = TEST_BASE_TIME.toString(),
    pendingChangeId = null,
    serverVersion = 1L,
)

internal fun testScreening(
    screeningId: String = "scr-existing-1",
    childId: String = "child-1",
    createdByUserId: String = TEST_USER_ID,
    screenedAt: String = TEST_BASE_TIME.toString(),
) = Screening(
    screeningId = screeningId,
    childId = childId,
    createdByUserId = createdByUserId,
    ageMonths = 18,
    gender = Gender.FEMALE,
    heightCm = 78.0,
    classification = NutritionalStatus.NORMAL,
    screenedAt = screenedAt,
    locationSource = "GPS",
    latitude = -7.98,
    longitude = 112.63,
    manualRegionCode = null,
    createdAt = screenedAt,
    syncStatus = "PENDING",
    syncAttemptCount = 0,
    lastSyncError = null,
    syncedAt = null,
)

internal class FakeClock(var current: Instant) : AppClock {
    override fun now(): Instant = current
}

internal class FakeSessionRepository(
    var token: String? = "fake-jwt-token",
    var expiresAt: String? = TEST_EXPIRES_AT.toString(),
    var userId: String? = TEST_USER_ID,
    var generation: Long = 0L,
    var isLogoutInProgress: Boolean = false,
    var isLoginInProgress: Boolean = false,
    var hasCorruptedCredentials: Boolean = false,
    var dataOwnership: DataOwnership = DataOwnership(),
) : SessionRepository {
    override fun readToken(): String? = token
    override fun readExpiresAt(): String? = expiresAt
    override fun readSessionSnapshot(): SessionSnapshot = SessionSnapshot(
        generation = generation,
        token = token,
        expiresAt = expiresAt,
        userId = userId,
        isLogoutInProgress = isLogoutInProgress,
        isLoginInProgress = isLoginInProgress,
        hasCorruptedCredentials = hasCorruptedCredentials,
        dataOwnership = dataOwnership,
    )
}

internal class FakeLocalUserRepository(
    initialUser: LocalUser? = testLocalUser(),
) : LocalUserRepository {
    private val userFlow = MutableStateFlow(initialUser)
    var overrideAllUsers: List<LocalUser>? = null

    var user: LocalUser?
        get() = userFlow.value
        set(value) {
            userFlow.value = value
        }

    override suspend fun upsertLocalUser(
        userId: String,
        workRegionCode: String,
        lastLoginAt: String,
        name: String?,
        email: String?,
    ) {
        userFlow.value = LocalUser(userId, workRegionCode, lastLoginAt, name, email)
    }

    override suspend fun getLocalUser(): LocalUser? =
        (overrideAllUsers ?: listOfNotNull(userFlow.value)).singleOrNull()

    override suspend fun getAllLocalUsers(): List<LocalUser> =
        overrideAllUsers ?: listOfNotNull(userFlow.value)

    override fun observeLocalUser(): Flow<LocalUser?> = userFlow
    override suspend fun updateLastLoginAt(lastLoginAt: String) {
        userFlow.value = userFlow.value?.copy(lastLoginAt = lastLoginAt)
    }

    override suspend fun deleteLocalUser() {
        userFlow.value = null
    }

    override suspend fun getWorkRegionCode(): String? = userFlow.value?.workRegionCode
    override suspend fun isLoggedIn(): Boolean = userFlow.value != null
}

internal class FakeChildRepository(
    initialChildren: List<Child> = emptyList(),
    private val appClock: AppClock = FakeClock(TEST_BASE_TIME),
) : ChildRepository {
    private val childrenFlow = MutableStateFlow(initialChildren)
    var createCallCount = 0
    var editCallCount = 0

    val snapshot: List<Child> get() = childrenFlow.value

    override suspend fun createChild(
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        createdByUserId: String,
        assignedRegionCode: String,
    ) {
        createCallCount++
        val now = appClock.now().toString()
        val created = Child(
            childId = UUID.randomUUID().toString(),
            name = name,
            dateOfBirth = dateOfBirth,
            gender = Gender.valueOf(gender),
            address = address,
            assignedRegionCode = assignedRegionCode,
            recordStatus = "ACTIVE",
            createdByUserId = createdByUserId,
            updatedByUserId = null,
            createdAt = now,
            updatedAt = now,
            syncStatus = "PENDING",
            syncAttemptCount = 0,
            lastSyncError = null,
            syncedAt = null,
            pendingChangeId = UUID.randomUUID().toString(),
            serverVersion = 0L,
        )
        childrenFlow.value = childrenFlow.value + created
    }

    override suspend fun editChild(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        updatedByUserId: String,
    ) {
        editCallCount++
        val now = appClock.now().toString()
        var found = false
        childrenFlow.value = childrenFlow.value.map { child ->
            if (child.childId == childId) {
                found = true
                child.copy(
                    name = name,
                    dateOfBirth = dateOfBirth,
                    gender = Gender.valueOf(gender),
                    address = address,
                    updatedByUserId = updatedByUserId,
                    updatedAt = now,
                    syncStatus = "PENDING",
                    pendingChangeId = UUID.randomUUID().toString(),
                )
            } else {
                child
            }
        }
        if (!found) throw IllegalArgumentException("Child not found: $childId")
    }

    override suspend fun getChildById(childId: String): Child? =
        childrenFlow.value.firstOrNull { it.childId == childId }

    override fun observeChildById(childId: String): Flow<Child?> =
        childrenFlow.map { list -> list.firstOrNull { it.childId == childId } }

    override fun observeActiveChildren(): Flow<List<Child>> =
        childrenFlow.map { list -> list.filter { it.recordStatus == "ACTIVE" }.sortedBy { it.name } }

    override fun observeAllChildren(): Flow<List<Child>> =
        childrenFlow.map { list -> list.sortedBy { it.name } }

    override suspend fun getPendingSyncChildren(limit: Int): List<Child> =
        childrenFlow.value.filter { it.syncStatus == "PENDING" }.take(limit)

    override suspend fun getSyncingChildren(): List<Child> =
        childrenFlow.value.filter { it.syncStatus == "SYNCING" }

    override suspend fun markChildSynced(childId: String, syncedAt: String, serverVersion: Long) {}
    override suspend fun markChildConflict(childId: String, errorCode: String) {}
    override suspend fun saveConflictSnapshotAndMarkConflict(
        snapshot: PendingServerChange,
        errorCode: String,
    ): SaveConflictResult = SaveConflictResult.SUCCESS

    override suspend fun resolveConflictUseServerData(childId: String): ResolveConflictResult =
        ResolveConflictResult.Success

    override suspend fun resolveConflictReapplyLocalData(childId: String): ResolveConflictResult =
        ResolveConflictResult.Success

    override suspend fun markChildSyncFailed(childId: String, errorCode: String) {}
    override suspend fun resetStuckSyncingChildren() {}
    override suspend fun resetFailedChildForRetry(childId: String) {}
    override suspend fun updateChildRecordStatus(childId: String, recordStatus: String) {}
    override suspend fun countChildren(): Int = childrenFlow.value.size
    override suspend fun markBatchSyncingChildren(childIds: List<String>) {}
    override suspend fun revertSyncingChildrenToPending(childIds: List<String>) {}
    override suspend fun handleChildTemporaryFailure(childId: String) {}
}

internal class FakeScreeningRepository(
    initialScreenings: List<Screening> = emptyList(),
    private val appClock: AppClock = FakeClock(TEST_BASE_TIME),
) : ScreeningRepository {
    private val screeningsFlow = MutableStateFlow(initialScreenings)
    var createCallCount = 0

    val snapshot: List<Screening> get() = screeningsFlow.value

    override suspend fun createScreening(
        childId: String,
        createdByUserId: String,
        ageMonths: Int,
        gender: String,
        heightCm: Double,
        classification: String,
        screenedAt: String,
        locationSource: String,
        latitude: Double?,
        longitude: Double?,
        manualRegionCode: String?,
    ): Screening {
        createCallCount++
        val created = Screening(
            screeningId = UUID.randomUUID().toString(),
            childId = childId,
            createdByUserId = createdByUserId,
            ageMonths = ageMonths,
            gender = Gender.valueOf(gender),
            heightCm = heightCm,
            classification = NutritionalStatus.valueOf(classification),
            screenedAt = screenedAt,
            locationSource = locationSource,
            latitude = latitude,
            longitude = longitude,
            manualRegionCode = manualRegionCode,
            createdAt = appClock.now().toString(),
            syncStatus = "PENDING",
            syncAttemptCount = 0,
            lastSyncError = null,
            syncedAt = null,
        )
        screeningsFlow.value = screeningsFlow.value + created
        return created
    }

    override suspend fun getScreeningById(screeningId: String): Screening? =
        screeningsFlow.value.firstOrNull { it.screeningId == screeningId }

    override fun observeScreeningsByChildId(childId: String): Flow<List<Screening>> =
        screeningsFlow.map { list ->
            list.filter { it.childId == childId }.sortedByDescending { it.screenedAt }
        }

    override fun observeAllActiveScreenings(): Flow<List<ActiveScreeningItem>> =
        screeningsFlow.map { list ->
            list.map { ActiveScreeningItem(it, "Naura Aulia") }
        }

    override suspend fun getPendingSyncScreenings(limit: Int): List<Screening> =
        screeningsFlow.value.filter { it.syncStatus == "PENDING" }.take(limit)

    override suspend fun getSyncingScreenings(): List<Screening> =
        screeningsFlow.value.filter { it.syncStatus == "SYNCING" }

    override suspend fun markScreeningSynced(screeningId: String, syncedAt: String) {}
    override suspend fun markScreeningSyncFailed(screeningId: String, errorCode: String) {}
    override suspend fun resetStuckSyncingScreenings() {}
    override suspend fun resetFailedScreeningForRetry(screeningId: String) {}
    override suspend fun countScreenings(): Int = screeningsFlow.value.size
    override suspend fun countScreeningsByChildId(childId: String): Int =
        screeningsFlow.value.count { it.childId == childId }

    override suspend fun markBatchSyncingScreenings(screeningIds: List<String>) {}
    override suspend fun revertSyncingScreeningsToPending(screeningIds: List<String>) {}
    override suspend fun handleScreeningTemporaryFailure(screeningId: String) {}
}

internal class FakeAdministrativeRegionRepository : AdministrativeRegionRepository {
    private val defaultVillage = AdministrativeRegion(
        regionCode = TEST_VILLAGE_CODE,
        regionName = "Desa Sumberejo",
        regionLevel = "VILLAGE",
        parentCode = "35.73.01",
    )

    override suspend fun upsertRegion(
        regionCode: String,
        regionName: String,
        regionLevel: String,
        parentCode: String?,
    ) {}

    override suspend fun upsertRegions(regions: List<AdministrativeRegion>) {}
    override suspend fun getRegionByCode(regionCode: String): AdministrativeRegion? =
        if (regionCode == TEST_VILLAGE_CODE) defaultVillage else null

    override suspend fun getRegionsByLevel(regionLevel: String): List<AdministrativeRegion> =
        listOf(defaultVillage)

    override suspend fun getChildRegions(parentCode: String): List<AdministrativeRegion> = emptyList()
    override fun observeRegionsByLevel(regionLevel: String): Flow<List<AdministrativeRegion>> =
        MutableStateFlow(listOf(defaultVillage))

    override fun observeChildRegions(parentCode: String): Flow<List<AdministrativeRegion>> =
        MutableStateFlow(emptyList())

    override suspend fun getAllRegions(): List<AdministrativeRegion> = listOf(defaultVillage)
    override suspend fun countRegions(): Int = 1
    override suspend fun countRegionsByLevel(regionLevel: String): Int = 1
    override suspend fun resolveRegionHierarchy(villageCode: String): String =
        "Desa Sumberejo, Kec. Pakis, Kab. Malang"
}

internal class FakeStuntingClassifier(
    private val resultStatus: NutritionalStatus = NutritionalStatus.NORMAL,
    var onClassify: ((InferenceInput) -> Unit)? = null,
) : StuntingClassifier {
    var classifyCallCount = 0

    override suspend fun classify(
        input: InferenceInput,
    ): AppResult<InferenceResult, InferenceError> {
        classifyCallCount++
        onClassify?.invoke(input)
        return AppResult.Success(InferenceResult(resultStatus))
    }
}

internal class FakeSyncTrigger : SyncTrigger {
    var triggerCount = 0
    override fun triggerOneTimeSync() {
        triggerCount++
    }
}

internal class FakeLocationProvider(
    private val latitude: Double = -7.98,
    private val longitude: Double = 112.63,
) : LocationProvider {
    override suspend fun getCurrentLocation(): AppResult<LocationCoordinates, LocationError> =
        AppResult.Success(LocationCoordinates(latitude = latitude, longitude = longitude))
}

internal fun testDispatchers(dispatcher: CoroutineDispatcher): CoroutineDispatchers =
    CoroutineDispatchers(main = dispatcher, io = dispatcher, default = dispatcher)

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val testDispatcher: TestDispatcher = UnconfinedTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(testDispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
