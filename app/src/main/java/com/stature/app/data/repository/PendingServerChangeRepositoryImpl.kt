package com.stature.app.data.repository

import com.stature.app.data.local.dao.PendingServerChangeDao
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.PendingServerChangeEntity
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.mapper.toDomain
import com.stature.app.domain.model.PendingServerChange
import com.stature.app.domain.repository.PendingServerChangeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Implementasi [PendingServerChangeRepository] menggunakan DAO dan mapper.
 *
 * Repository menyediakan abstraksi akses data perubahan profil menunggu dari server
 * dengan domain model sebagai tipe data.
 */
internal class PendingServerChangeRepositoryImpl(
    private val pendingChangeDao: PendingServerChangeDao,
) : PendingServerChangeRepository {

    override suspend fun upsertPendingChange(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        recordStatus: String,
        serverUpdatedAt: String,
        receivedAt: String,
    ) {
        val entity = PendingServerChangeEntity(
            childId = childId,
            name = name,
            dateOfBirth = dateOfBirth,
            gender = GenderEntity.valueOf(gender),
            address = address,
            recordStatus = RecordStatus.valueOf(recordStatus),
            serverUpdatedAt = serverUpdatedAt,
            receivedAt = receivedAt,
        )
        pendingChangeDao.upsert(entity)
    }

    override suspend fun getPendingChangeByChildId(childId: String): PendingServerChange? {
        return pendingChangeDao.getByChildId(childId)?.toDomain()
    }

    override fun observePendingChangeByChildId(childId: String): Flow<PendingServerChange?> {
        return pendingChangeDao.observeByChildId(childId).map { it?.toDomain() }
    }

    override suspend fun getAllPendingChanges(): List<PendingServerChange> {
        return pendingChangeDao.getAll().map { it.toDomain() }
    }

    override fun observeAllPendingChanges(): Flow<List<PendingServerChange>> {
        return pendingChangeDao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun deletePendingChangeByChildId(childId: String) {
        pendingChangeDao.deleteByChildId(childId)
    }

    override suspend fun deleteAllPendingChanges() {
        pendingChangeDao.deleteAll()
    }

    override suspend fun countPendingChanges(): Int {
        return pendingChangeDao.count()
    }
}

