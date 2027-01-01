package com.stature.app.sync

import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus
import com.stature.app.domain.model.PendingServerChange
import com.stature.app.domain.model.Screening
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.PendingServerChangeRepository
import com.stature.app.domain.repository.ResolveConflictResult
import com.stature.app.domain.repository.SaveConflictResult
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.sync.ConnectivityObserver
import com.stature.app.domain.sync.SyncStatusObserver
import com.stature.app.domain.sync.SyncWorkState
import com.stature.app.session.TEST_BASE_TIME
import com.stature.app.session.TEST_USER_ID
import com.stature.app.session.TEST_VILLAGE_CODE
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import java.util.UUID

internal fun conflictChild(
    childId: String = "child-conflict-1",
    name: String = "Budi Lokal",
    address: String = "Jl. Lokal No. 10",
    serverVersion: Long = 2L,
    pendingChangeId: String = "pci-local-1",
) = Child(
    childId = childId,
    name = name,
    dateOfBirth = "2024-03-15",
    gender = Gender.MALE,
    address = address,
    assignedRegionCode = TEST_VILLAGE_CODE,
    recordStatus = "ACTIVE",
    createdByUserId = TEST_USER_ID,
    updatedByUserId = TEST_USER_ID,
    createdAt = TEST_BASE_TIME.toString(),
    updatedAt = TEST_BASE_TIME.plusSeconds(600).toString(),
    syncStatus = "CONFLICT",
    syncAttemptCount = 0,
    lastSyncError = "VERSION_CONFLICT",
    syncedAt = TEST_BASE_TIME.toString(),
    pendingChangeId = pendingChangeId,
    serverVersion = serverVersion,
)

internal fun conflictSnapshot(
    childId: String = "child-conflict-1",
    name: String = "Budi Server",
    address: String = "Jl. Server No. 99",
    serverVersion: Long = 3L,
) = PendingServerChange(
    childId = childId,
    name = name,
    dateOfBirth = "2024-03-15",
    gender = Gender.MALE,
    address = address,
    recordStatus = "ACTIVE",
    serverUpdatedAt = TEST_BASE_TIME.plusSeconds(900).toString(),
    receivedAt = TEST_BASE_TIME.plusSeconds(960).toString(),
    serverVersion = serverVersion,
)

internal fun failedChild(
    childId: String = "child-failed-1",
    name: String = "Siti Gagal",
    lastSyncError: String = "RETRY_EXHAUSTED",
    attemptCount: Int = 5,
) = Child(
    childId = childId,
    name = name,
    dateOfBirth = "2024-01-10",
    gender = Gender.FEMALE,
    address = "Jl. Melati No. 5",
    assignedRegionCode = TEST_VILLAGE_CODE,
    recordStatus = "ACTIVE",
    createdByUserId = TEST_USER_ID,
    updatedByUserId = TEST_USER_ID,
    createdAt = TEST_BASE_TIME.toString(),
    updatedAt = TEST_BASE_TIME.toString(),
    syncStatus = "FAILED",
    syncAttemptCount = attemptCount,
    lastSyncError = lastSyncError,
    syncedAt = null,
    pendingChangeId = "pci-failed-1",
    serverVersion = 0L,
)

internal fun screeningWithStatus(
    screeningId: String = "scr-1",
    childId: String = "child-1",
    syncStatus: String = "PENDING",
    lastSyncError: String? = null,
    attemptCount: Int = 0,
    screenedAt: String = TEST_BASE_TIME.toString(),
) = Screening(
    screeningId = screeningId,
    childId = childId,
    createdByUserId = TEST_USER_ID,
    ageMonths = 18,
    gender = Gender.FEMALE,
    heightCm = 79.0,
    classification = NutritionalStatus.NORMAL,
    screenedAt = screenedAt,
    locationSource = "GPS",
    latitude = -7.98,
    longitude = 112.63,
    manualRegionCode = null,
    createdAt = screenedAt,
    syncStatus = syncStatus,
    syncAttemptCount = attemptCount,
    lastSyncError = lastSyncError,
    syncedAt = if (syncStatus == "SYNCED") screenedAt else null,
)

internal class ControllableChildRepository(
    initialChildren: List<Child> = emptyList(),
    private val pendingChangeRepository: ControllablePendingServerChangeRepository? = null,
) : ChildRepository {
    private val childrenFlow = MutableStateFlow(initialChildren)

    var throwOnObserve: Boolean = false
    var throwOnNextEmission: Boolean = false
    var activeCollectors: Int = 0
        private set
    var totalSubscriptions: Int = 0
        private set

    var createCallCount: Int = 0
        private set
    var editCallCount: Int = 0
        private set
    var resetFailedCallCount: Int = 0
        private set
    var resolveUseServerCallCount: Int = 0
        private set
    var resolveReapplyLocalCallCount: Int = 0
        private set

    val snapshot: List<Child> get() = childrenFlow.value

    fun emitChildren(children: List<Child>) {
        childrenFlow.value = children
    }

    override suspend fun createChild(
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        createdByUserId: String,
        assignedRegionCode: String,
    ) {
        createCallCount++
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
    }

    override suspend fun getChildById(childId: String): Child? =
        childrenFlow.value.firstOrNull { it.childId == childId }

    override fun observeChildById(childId: String): Flow<Child?> =
        childrenFlow.map { list -> list.firstOrNull { it.childId == childId } }

    override fun observeActiveChildren(): Flow<List<Child>> =
        childrenFlow
            .onStart {
                if (throwOnObserve) {
                    throw IllegalStateException("Simulated active child read failure")
                }
            }
            .map { list -> list.filter { it.recordStatus == "ACTIVE" }.sortedBy { it.name } }

    override fun observeAllChildren(): Flow<List<Child>> =
        childrenFlow
            .onStart {
                totalSubscriptions++
                activeCollectors++
                if (throwOnObserve) {
                    throw IllegalStateException("Simulated initial child read failure")
                }
            }
            .onCompletion {
                activeCollectors--
            }
            .map { list ->
                if (throwOnNextEmission) {
                    throwOnNextEmission = false
                    throw IllegalStateException("Simulated child stream failure")
                }
                list.sortedBy { it.name }
            }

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

    override suspend fun resolveConflictUseServerData(childId: String): ResolveConflictResult {
        resolveUseServerCallCount++
        val local = childrenFlow.value.firstOrNull { it.childId == childId }
            ?: return ResolveConflictResult.ChildNotFound
        if (local.syncStatus != "CONFLICT") return ResolveConflictResult.NotInConflict
        val snap = pendingChangeRepository?.getPendingChangeByChildId(childId)
            ?: return ResolveConflictResult.SnapshotNotFound
        val snapVersion = snap.serverVersion
            ?: return ResolveConflictResult.InvalidSnapshot("Missing version")
        if (snapVersion <= 0L) return ResolveConflictResult.InvalidSnapshot("Invalid version")

        childrenFlow.value = childrenFlow.value.map { child ->
            if (child.childId == childId) {
                child.copy(
                    name = snap.name,
                    dateOfBirth = snap.dateOfBirth,
                    gender = snap.gender,
                    address = snap.address,
                    recordStatus = snap.recordStatus,
                    updatedAt = snap.serverUpdatedAt,
                    syncStatus = "SYNCED",
                    syncAttemptCount = 0,
                    lastSyncError = null,
                    syncedAt = snap.receivedAt,
                    pendingChangeId = null,
                    serverVersion = snapVersion,
                )
            } else {
                child
            }
        }
        pendingChangeRepository.deletePendingChangeByChildId(childId)
        return ResolveConflictResult.Success
    }

    override suspend fun resolveConflictReapplyLocalData(childId: String): ResolveConflictResult {
        resolveReapplyLocalCallCount++
        val local = childrenFlow.value.firstOrNull { it.childId == childId }
            ?: return ResolveConflictResult.ChildNotFound
        if (local.syncStatus != "CONFLICT") return ResolveConflictResult.NotInConflict
        val snap = pendingChangeRepository?.getPendingChangeByChildId(childId)
            ?: return ResolveConflictResult.SnapshotNotFound
        val snapVersion = snap.serverVersion
            ?: return ResolveConflictResult.InvalidSnapshot("Missing version")
        if (snapVersion <= 0L) return ResolveConflictResult.InvalidSnapshot("Invalid version")

        childrenFlow.value = childrenFlow.value.map { child ->
            if (child.childId == childId) {
                child.copy(
                    syncStatus = "PENDING",
                    syncAttemptCount = 0,
                    lastSyncError = null,
                    pendingChangeId = UUID.randomUUID().toString(),
                    serverVersion = snapVersion,
                )
            } else {
                child
            }
        }
        pendingChangeRepository.deletePendingChangeByChildId(childId)
        return ResolveConflictResult.Success
    }

    override suspend fun markChildSyncFailed(childId: String, errorCode: String) {}
    override suspend fun resetStuckSyncingChildren() {}

    override suspend fun resetFailedChildForRetry(childId: String) {
        resetFailedCallCount++
        childrenFlow.value = childrenFlow.value.map { child ->
            if (child.childId == childId && child.syncStatus == "FAILED") {
                child.copy(syncStatus = "PENDING", syncAttemptCount = 0, lastSyncError = null)
            } else {
                child
            }
        }
    }

    override suspend fun updateChildRecordStatus(childId: String, recordStatus: String) {}
    override suspend fun countChildren(): Int = childrenFlow.value.size
    override suspend fun markBatchSyncingChildren(childIds: List<String>) {}
    override suspend fun revertSyncingChildrenToPending(childIds: List<String>) {}
    override suspend fun handleChildTemporaryFailure(childId: String) {}
}

internal class ControllableScreeningRepository(
    initialScreenings: List<Screening> = emptyList(),
    private val childNameLookup: (String) -> String = { "Anak Uji" },
) : ScreeningRepository {
    private val screeningsFlow = MutableStateFlow(initialScreenings)

    var throwOnObserve: Boolean = false
    var throwOnNextEmission: Boolean = false
    var activeCollectors: Int = 0
        private set
    var totalSubscriptions: Int = 0
        private set

    var createCallCount: Int = 0
        private set
    var resetFailedCallCount: Int = 0
        private set

    val snapshot: List<Screening> get() = screeningsFlow.value

    fun emitScreenings(screenings: List<Screening>) {
        screeningsFlow.value = screenings
    }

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
        error("Not expected in this test suite")
    }

    override suspend fun getScreeningById(screeningId: String): Screening? =
        screeningsFlow.value.firstOrNull { it.screeningId == screeningId }

    override fun observeScreeningsByChildId(childId: String): Flow<List<Screening>> =
        screeningsFlow.map { list ->
            list.filter { it.childId == childId }.sortedByDescending { it.screenedAt }
        }

    override fun observeAllActiveScreenings(): Flow<List<ActiveScreeningItem>> =
        screeningsFlow
            .onStart {
                totalSubscriptions++
                activeCollectors++
                if (throwOnObserve) {
                    throw IllegalStateException("Simulated initial screening read failure")
                }
            }
            .onCompletion {
                activeCollectors--
            }
            .map { list ->
                if (throwOnNextEmission) {
                    throwOnNextEmission = false
                    throw IllegalStateException("Simulated screening stream failure")
                }
                list.map { ActiveScreeningItem(it, childNameLookup(it.childId)) }
            }

    override suspend fun getPendingSyncScreenings(limit: Int): List<Screening> =
        screeningsFlow.value.filter { it.syncStatus == "PENDING" }.take(limit)

    override suspend fun getSyncingScreenings(): List<Screening> =
        screeningsFlow.value.filter { it.syncStatus == "SYNCING" }

    override suspend fun markScreeningSynced(screeningId: String, syncedAt: String) {}
    override suspend fun markScreeningSyncFailed(screeningId: String, errorCode: String) {}
    override suspend fun resetStuckSyncingScreenings() {}

    override suspend fun resetFailedScreeningForRetry(screeningId: String) {
        resetFailedCallCount++
        screeningsFlow.value = screeningsFlow.value.map { screening ->
            if (screening.screeningId == screeningId && screening.syncStatus == "FAILED") {
                screening.copy(syncStatus = "PENDING", syncAttemptCount = 0, lastSyncError = null)
            } else {
                screening
            }
        }
    }

    override suspend fun countScreenings(): Int = screeningsFlow.value.size
    override suspend fun countScreeningsByChildId(childId: String): Int =
        screeningsFlow.value.count { it.childId == childId }

    override suspend fun markBatchSyncingScreenings(screeningIds: List<String>) {}
    override suspend fun revertSyncingScreeningsToPending(screeningIds: List<String>) {}
    override suspend fun handleScreeningTemporaryFailure(screeningId: String) {}
}

internal class ControllablePendingServerChangeRepository(
    initialChanges: List<PendingServerChange> = emptyList(),
) : PendingServerChangeRepository {
    private val mapFlow = MutableStateFlow(initialChanges.associateBy { it.childId })

    val snapshot: Map<String, PendingServerChange> get() = mapFlow.value

    override suspend fun upsertPendingChange(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        recordStatus: String,
        serverUpdatedAt: String,
        receivedAt: String,
    ) {}

    override suspend fun getPendingChangeByChildId(childId: String): PendingServerChange? =
        mapFlow.value[childId]

    override fun observePendingChangeByChildId(childId: String): Flow<PendingServerChange?> =
        mapFlow.map { it[childId] }

    override suspend fun getAllPendingChanges(): List<PendingServerChange> =
        mapFlow.value.values.toList()

    override fun observeAllPendingChanges(): Flow<List<PendingServerChange>> =
        mapFlow.map { it.values.toList() }

    override suspend fun deletePendingChangeByChildId(childId: String) {
        mapFlow.value = mapFlow.value - childId
    }

    override suspend fun deleteAllPendingChanges() {
        mapFlow.value = emptyMap()
    }

    override suspend fun countPendingChanges(): Int = mapFlow.value.size
}

internal class FakeConnectivityObserver(
    initialOnline: Boolean = true,
) : ConnectivityObserver {
    val onlineFlow = MutableStateFlow(initialOnline)
    override val isOnline: Flow<Boolean> = onlineFlow
}

internal class FakeSyncStatusObserver(
    initialWorkState: SyncWorkState = SyncWorkState(),
    var lastPullSyncAt: String? = null,
) : SyncStatusObserver {
    val workStateFlow = MutableStateFlow(initialWorkState)
    override val syncWorkState: Flow<SyncWorkState> = workStateFlow
    override suspend fun getLastChildrenPullSyncAt(): String? = lastPullSyncAt
}
