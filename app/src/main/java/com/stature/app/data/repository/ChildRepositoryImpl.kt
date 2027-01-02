package com.stature.app.data.repository

import androidx.room.withTransaction
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.PendingServerChangeDao
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.ChildEntity
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.mapper.toDomain
import com.stature.app.data.mapper.toEntity
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.PendingServerChange
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.ResolveConflictResult
import com.stature.app.domain.repository.SaveConflictResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Implementasi [ChildRepository] menggunakan DAO dan mapper.
 *
 * Operasi atomik yang mengubah profil dan sinkronisasi dilakukan di sini,
 * memastikan sync_status = PENDING dan pending_change_id baru
 * (docs/domain-rules.md §2).
 */
internal class ChildRepositoryImpl(
    private val childDao: ChildDao,
    private val pendingChangeDao: PendingServerChangeDao,
    private val database: StatureDatabase,
) : ChildRepository {

    override suspend fun createChild(
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        createdByUserId: String,
        assignedRegionCode: String,
    ) {
        val now = java.time.Instant.now().toString()
        val entity = ChildEntity(
            childId = UUID.randomUUID().toString(),
            name = name,
            dateOfBirth = dateOfBirth,
            gender = GenderEntity.valueOf(gender),
            address = address,
            assignedRegionCode = assignedRegionCode,
            recordStatus = RecordStatus.ACTIVE,
            createdByUserId = createdByUserId,
            updatedByUserId = null,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
            syncAttemptCount = 0,
            lastSyncError = null,
            syncedAt = null,
            pendingChangeId = UUID.randomUUID().toString(),
            serverVersion = 0L,
        )
        childDao.insert(entity)
    }

    override suspend fun editChild(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        updatedByUserId: String,
    ) {
        val now = java.time.Instant.now().toString()
        val found = childDao.updateChildWithSync(
            childId = childId,
            name = name,
            dateOfBirth = dateOfBirth,
            gender = GenderEntity.valueOf(gender),
            address = address,
            updatedByUserId = updatedByUserId,
            updatedAt = now,
            pendingChangeId = UUID.randomUUID().toString(),
        )
        if (!found) throw IllegalArgumentException("Child not found: $childId")
    }

    override suspend fun getChildById(childId: String): Child? {
        return childDao.getById(childId)?.toDomain()
    }

    override fun observeChildById(childId: String): Flow<Child?> {
        return childDao.observeById(childId).map { it?.toDomain() }
    }

    override fun observeActiveChildren(): Flow<List<Child>> {
        return childDao.observeActiveChildren().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeAllChildren(): Flow<List<Child>> {
        return childDao.observeAllChildren().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getPendingSyncChildren(limit: Int): List<Child> {
        return childDao.getPendingSync(limit).map { it.toDomain() }
    }

    override suspend fun getSyncingChildren(): List<Child> {
        return childDao.getSyncing().map { it.toDomain() }
    }

    override suspend fun markChildSynced(
        childId: String,
        syncedAt: String,
        serverVersion: Long,
    ) {
        require(serverVersion > 0L) { "serverVersion must be positive (> 0), got: $serverVersion" }
        childDao.markSynced(childId, SyncStatus.SYNCED, syncedAt, serverVersion)
    }

    override suspend fun markChildConflict(childId: String, errorCode: String) {
        childDao.markChildConflict(childId, errorCode)
    }

    override suspend fun saveConflictSnapshotAndMarkConflict(
        snapshot: PendingServerChange,
        errorCode: String,
    ): SaveConflictResult {
        val res: SaveConflictResult = database.withTransaction {
            val childExists = childDao.getById(snapshot.childId) != null
            if (!childExists) {
                android.util.Log.w(
                    "ChildRepositoryImpl",
                    "Cannot save conflict snapshot: child ${snapshot.childId} does not exist in local database.",
                )
                SaveConflictResult.CHILD_NOT_FOUND
            } else {
                val entity = snapshot.toEntity()
                val saved = pendingChangeDao.upsertWithSnapshotProtection(entity)
                if (saved) {
                    childDao.markChildConflict(snapshot.childId, errorCode)
                    SaveConflictResult.SUCCESS
                } else {
                    android.util.Log.w(
                        "ChildRepositoryImpl",
                        "Conflict snapshot rejected for child ${snapshot.childId} (invalid or outdated serverVersion=${snapshot.serverVersion}).",
                    )
                    SaveConflictResult.REJECTED
                }
            }
        }
        return res
    }

    override suspend fun resolveConflictUseServerData(childId: String): ResolveConflictResult {
        val res: ResolveConflictResult = database.withTransaction {
            val localChild = childDao.getById(childId)
                ?: return@withTransaction ResolveConflictResult.ChildNotFound

            if (localChild.syncStatus != SyncStatus.CONFLICT) {
                return@withTransaction ResolveConflictResult.NotInConflict
            }

            val snapshot = pendingChangeDao.getByChildId(childId)
                ?: return@withTransaction ResolveConflictResult.SnapshotNotFound

            if (snapshot.childId != localChild.childId) {
                return@withTransaction ResolveConflictResult.InvalidSnapshot(
                    "Snapshot childId (${snapshot.childId}) does not match local childId (${localChild.childId})",
                )
            }

            val snapVer = snapshot.serverVersion
            if (snapVer == null || snapVer <= 0L) {
                return@withTransaction ResolveConflictResult.InvalidSnapshot(
                    "Snapshot serverVersion is missing or non-positive ($snapVer)",
                )
            }

            val updatedEntity = localChild.copy(
                name = snapshot.name,
                dateOfBirth = snapshot.dateOfBirth,
                gender = snapshot.gender,
                address = snapshot.address,
                recordStatus = snapshot.recordStatus,
                updatedAt = snapshot.serverUpdatedAt,
                syncStatus = SyncStatus.SYNCED,
                syncAttemptCount = 0,
                lastSyncError = null,
                syncedAt = snapshot.receivedAt,
                pendingChangeId = null,
                serverVersion = snapVer,
            )
            val rowsUpdated = childDao.update(updatedEntity)
            if (rowsUpdated != 1) {
                throw IllegalStateException("Failed to update child profile $childId: expected 1 row updated, got $rowsUpdated")
            }
            pendingChangeDao.deleteByChildId(childId)
            ResolveConflictResult.Success
        }
        return res
    }

    override suspend fun resolveConflictReapplyLocalData(childId: String): ResolveConflictResult {
        val res: ResolveConflictResult = database.withTransaction {
            val localChild = childDao.getById(childId)
                ?: return@withTransaction ResolveConflictResult.ChildNotFound

            if (localChild.syncStatus != SyncStatus.CONFLICT) {
                return@withTransaction ResolveConflictResult.NotInConflict
            }

            val snapshot = pendingChangeDao.getByChildId(childId)
                ?: return@withTransaction ResolveConflictResult.SnapshotNotFound

            if (snapshot.childId != localChild.childId) {
                return@withTransaction ResolveConflictResult.InvalidSnapshot(
                    "Snapshot childId (${snapshot.childId}) does not match local childId (${localChild.childId})",
                )
            }

            val snapVer = snapshot.serverVersion
            if (snapVer == null || snapVer <= 0L) {
                return@withTransaction ResolveConflictResult.InvalidSnapshot(
                    "Snapshot serverVersion is missing or non-positive ($snapVer)",
                )
            }

            val nowIso = java.time.Instant.now().toString()
            val updatedEntity = localChild.copy(
                syncStatus = SyncStatus.PENDING,
                syncAttemptCount = 0,
                lastSyncError = null,
                pendingChangeId = UUID.randomUUID().toString(),
                serverVersion = snapVer,
                updatedAt = nowIso,
            )
            val rowsUpdated = childDao.update(updatedEntity)
            if (rowsUpdated != 1) {
                throw IllegalStateException("Failed to update child profile $childId: expected 1 row updated, got $rowsUpdated")
            }
            pendingChangeDao.deleteByChildId(childId)
            ResolveConflictResult.Success
        }
        return res
    }

    override suspend fun markChildSyncFailed(childId: String, errorCode: String) {
        childDao.markSyncFailed(childId, SyncStatus.FAILED, errorCode)
    }

    override suspend fun resetStuckSyncingChildren() {
        childDao.resetStuckSyncing()
    }

    override suspend fun resetFailedChildForRetry(childId: String) {
        childDao.resetFailedForRetry(childId)
    }

    override suspend fun updateChildRecordStatus(childId: String, recordStatus: String) {
        childDao.updateRecordStatus(childId, recordStatus)
    }

    override suspend fun countChildren(): Int {
        return childDao.count()
    }

    override suspend fun markBatchSyncingChildren(childIds: List<String>) {
        if (childIds.isNotEmpty()) {
            childDao.markBatchSyncing(childIds)
        }
    }

    override suspend fun revertSyncingChildrenToPending(childIds: List<String>) {
        if (childIds.isNotEmpty()) {
            childDao.revertSyncingToPending(childIds)
        }
    }

    override suspend fun handleChildTemporaryFailure(childId: String) {
        childDao.handleTemporaryFailure(childId)
    }

    override suspend fun claimChildForSync(childId: String, expectedChangeId: String): Boolean {
        return childDao.markSyncingIfMatching(childId, expectedChangeId) == 1
    }

    override suspend fun markChildSyncedIfMatching(
        childId: String,
        expectedChangeId: String,
        syncedAt: String,
        serverVersion: Long,
    ): Boolean {
        require(serverVersion > 0L) { "serverVersion must be positive (> 0), got: $serverVersion" }
        return childDao.markSyncedIfMatching(
            childId = childId,
            expectedChangeId = expectedChangeId,
            syncStatus = SyncStatus.SYNCED,
            syncedAt = syncedAt,
            serverVersion = serverVersion,
        ) == 1
    }

    override suspend fun markChildSyncFailedIfMatching(
        childId: String,
        expectedChangeId: String,
        errorCode: String,
    ): Boolean {
        return childDao.markSyncFailedIfMatching(
            childId = childId,
            expectedChangeId = expectedChangeId,
            syncStatus = SyncStatus.FAILED,
            errorCode = errorCode,
        ) == 1
    }

    override suspend fun saveConflictSnapshotForSyncingChild(
        snapshot: PendingServerChange,
        expectedChangeId: String,
        errorCode: String,
    ): SaveConflictResult {
        return database.withTransaction {
            val localChild = childDao.getById(snapshot.childId)
                ?: return@withTransaction SaveConflictResult.CHILD_NOT_FOUND
            if (localChild.syncStatus != SyncStatus.SYNCING || localChild.pendingChangeId != expectedChangeId) {
                return@withTransaction SaveConflictResult.REJECTED
            }
            val saved = pendingChangeDao.upsertWithSnapshotProtection(snapshot.toEntity())
            if (!saved) {
                return@withTransaction SaveConflictResult.REJECTED
            }
            val rows = childDao.markChildConflictIfMatching(snapshot.childId, expectedChangeId, errorCode)
            if (rows == 1) SaveConflictResult.SUCCESS else SaveConflictResult.REJECTED
        }
    }

    override suspend fun revertSyncingChildToPendingIfMatching(
        childId: String,
        expectedChangeId: String,
    ): Boolean {
        return childDao.revertSyncingToPendingIfMatching(childId, expectedChangeId) == 1
    }

    override suspend fun handleChildTemporaryFailureIfMatching(
        childId: String,
        expectedChangeId: String,
    ): Boolean {
        return childDao.handleTemporaryFailureIfMatching(childId, expectedChangeId) == 1
    }
}

