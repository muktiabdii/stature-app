package com.stature.app.data.repository

import com.stature.app.data.local.dao.ScreeningDao
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.ScreeningEntity
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.mapper.toDomain
import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.Screening
import com.stature.app.domain.repository.ScreeningRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Implementasi [ScreeningRepository] menggunakan DAO dan mapper.
 *
 * Skrining bersifat immutable setelah dibuat. Hanya kolom sinkronisasi
 * yang dapat diupdate (docs/domain-rules.md §3).
 */
internal class ScreeningRepositoryImpl(
    private val screeningDao: ScreeningDao,
) : ScreeningRepository {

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
        val now = java.time.Instant.now().toString()
        val entity = ScreeningEntity(
            screeningId = UUID.randomUUID().toString(),
            childId = childId,
            createdByUserId = createdByUserId,
            ageMonths = ageMonths,
            gender = GenderEntity.valueOf(gender),
            heightCm = heightCm,
            classification = com.stature.app.data.local.entity.Classification.valueOf(classification),
            screenedAt = screenedAt,
            locationSource = com.stature.app.data.local.entity.LocationSource.valueOf(locationSource),
            latitude = latitude,
            longitude = longitude,
            manualRegionCode = manualRegionCode,
            createdAt = now,
            syncStatus = SyncStatus.PENDING,
            syncAttemptCount = 0,
            lastSyncError = null,
            syncedAt = null,
        )
        screeningDao.insert(entity)
        return entity.toDomain()
    }

    override suspend fun getScreeningById(screeningId: String): Screening? {
        return screeningDao.getById(screeningId)?.toDomain()
    }

    override fun observeScreeningsByChildId(childId: String): Flow<List<Screening>> {
        return screeningDao.observeByChildId(childId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeAllActiveScreenings(): Flow<List<ActiveScreeningItem>> {
        return screeningDao.observeAllActiveScreenings().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getPendingSyncScreenings(limit: Int): List<Screening> {
        return screeningDao.getPendingSync(limit).map { it.toDomain() }
    }

    override suspend fun getSyncingScreenings(): List<Screening> {
        return screeningDao.getSyncing().map { it.toDomain() }
    }

    override suspend fun markScreeningSynced(screeningId: String, syncedAt: String) {
        screeningDao.markSynced(screeningId, SyncStatus.SYNCED, syncedAt)
    }

    override suspend fun markScreeningSyncFailed(screeningId: String, errorCode: String) {
        screeningDao.markSyncFailed(screeningId, SyncStatus.FAILED, errorCode)
    }

    override suspend fun resetStuckSyncingScreenings() {
        screeningDao.resetStuckSyncing()
    }

    override suspend fun resetFailedScreeningForRetry(screeningId: String) {
        screeningDao.resetFailedForRetry(screeningId)
    }

    override suspend fun countScreenings(): Int {
        return screeningDao.count()
    }

    override suspend fun countScreeningsByChildId(childId: String): Int {
        return screeningDao.countByChildId(childId)
    }

    override suspend fun markBatchSyncingScreenings(screeningIds: List<String>) {
        if (screeningIds.isNotEmpty()) {
            screeningDao.markBatchSyncing(screeningIds)
        }
    }

    override suspend fun revertSyncingScreeningsToPending(screeningIds: List<String>) {
        if (screeningIds.isNotEmpty()) {
            screeningDao.revertSyncingToPending(screeningIds)
        }
    }

    override suspend fun handleScreeningTemporaryFailure(screeningId: String) {
        screeningDao.handleTemporaryFailure(screeningId)
    }

    override suspend fun claimScreeningForSync(screeningId: String): Boolean {
        return screeningDao.markSyncingIfPending(screeningId) == 1
    }

    override suspend fun markScreeningSyncedIfSyncing(screeningId: String, syncedAt: String): Boolean {
        return screeningDao.markSyncedIfSyncing(screeningId, SyncStatus.SYNCED, syncedAt) == 1
    }

    override suspend fun markScreeningSyncFailedIfSyncing(screeningId: String, errorCode: String): Boolean {
        return screeningDao.markSyncFailedIfSyncing(screeningId, SyncStatus.FAILED, errorCode) == 1
    }

    override suspend fun revertSyncingScreeningToPendingIfSyncing(screeningId: String): Boolean {
        return screeningDao.revertSyncingToPendingIfSyncing(screeningId) == 1
    }

    override suspend fun handleScreeningTemporaryFailureIfSyncing(screeningId: String): Boolean {
        return screeningDao.handleTemporaryFailureIfSyncing(screeningId) == 1
    }
}

