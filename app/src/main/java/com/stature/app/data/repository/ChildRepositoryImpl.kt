package com.stature.app.data.repository

import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.entity.ChildEntity
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.mapper.toDomain
import com.stature.app.domain.model.Child
import com.stature.app.domain.repository.ChildRepository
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

    override suspend fun markChildSynced(childId: String, syncedAt: String) {
        childDao.markSynced(childId, SyncStatus.SYNCED, syncedAt)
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
}

