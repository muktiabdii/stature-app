package com.stature.app.domain.usecase

import android.util.Log
import androidx.room.withTransaction
import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.dao.SyncStateDao
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.local.entity.SyncStateEntity
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.mapper.toChildEntity
import com.stature.app.data.mapper.toPendingServerChangeDomain
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.data.remote.api.NetworkErrorMapper
import com.stature.app.data.remote.api.SyncApiService
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.SaveConflictResult
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val TAG = "PullSyncUseCase"
private const val KEY_CHILDREN = "CHILDREN"

data class PullSyncSummary(
    val pagesProcessedCount: Int,
    val totalPulledProfilesCount: Int,
    val appliedSyncedProfilesCount: Int,
    val pendingServerChangesCount: Int,
)

/**
 * Use case untuk menarik (pull) pembaruan profil anak dari server (Fase 6.2.2).
 *
 * Mendukung cursor pagination, conflict resolution (SYNCED vs PENDING/SYNCING/FAILED),
 * transaksi atomik per halaman di Room DB, dan pembaruan cursor di `sync_state`.
 */
class PullSyncUseCase @Inject constructor(
    private val syncApiService: SyncApiService,
    private val database: StatureDatabase,
    private val childDao: ChildDao,
    private val localUserDao: LocalUserDao,
    private val syncStateDao: SyncStateDao,
    private val childRepository: ChildRepository,
    private val clock: AppClock,
    private val dispatchers: CoroutineDispatchers,
) {

    suspend operator fun invoke(): AppResult<PullSyncSummary, NetworkError> = withContext(dispatchers.io) {
        // 1. Ambil work_region_code dari pengguna lokal aktif
        val activeUser = localUserDao.getActiveUser()
            ?: run {
                Log.w(TAG, "PullSyncUseCase aborted: No active local user found.")
                return@withContext AppResult.Failure(
                    NetworkError.Unauthorized("No active local user found for pull sync."),
                )
            }
        val workRegionCode = activeUser.workRegionCode

        // 2. Ambil cursor terakhir dari sync_state (sync_key = "CHILDREN")
        val initialSyncState = syncStateDao.getByKey(KEY_CHILDREN)
        var currentCursor: String? = initialSyncState?.pullCursor

        var pagesProcessedCount = 0
        var totalPulledProfilesCount = 0
        var appliedSyncedProfilesCount = 0
        var pendingServerChangesCount = 0

        var hasMore = true

        // 3. Loop pagination berdasarkan has_more dan next_cursor
        while (hasMore) {
            val networkResult = NetworkErrorMapper.safeCall {
                syncApiService.pullChildren(cursor = currentCursor)
            }

            when (networkResult) {
                is AppResult.Failure -> {
                    Log.w(TAG, "Pull HTTP request failed for cursor '$currentCursor': ${networkResult.error}")
                    // Hentikan pagination dan kembalikan error. Cursor di DB TIDAK dimajukan.
                    return@withContext AppResult.Failure(networkResult.error)
                }

                is AppResult.Success -> {
                    val responseBody = networkResult.value
                    val pulledItems = responseBody.data
                    val nextCursor = responseBody.nextCursor
                    val serverHasMore = responseBody.hasMore

                    pagesProcessedCount++
                    totalPulledProfilesCount += pulledItems.size

                    // 4. Proses penerapan data per halaman di dalam Room Database Transaction
                    val receivedAt = clock.now().toString()
                    var pageAppliedSyncedCount = 0
                    var pagePendingChangesCount = 0

                    try {
                        database.withTransaction {
                            for (dto in pulledItems) {
                                // Re-query profil lokal di dalam transaksi untuk atomisitas penuh
                                val existingLocalChild = childDao.getById(dto.childId)

                                when {
                                    existingLocalChild == null -> {
                                        // Case A: Profil baru -> insert langsung dengan status SYNCED
                                        val newEntity = dto.toChildEntity(
                                            workRegionCode = workRegionCode,
                                            receivedAt = receivedAt,
                                        )
                                        childDao.upsert(newEntity)
                                        pageAppliedSyncedCount++
                                    }

                                    existingLocalChild.syncStatus == SyncStatus.SYNCED -> {
                                        // Case B: Profil lokal sudah SYNCED -> terapkan perubahan dari server
                                        // Pertahankan created_at, created_by_user_id, updated_by_user_id, assigned_region_code
                                        val updatedEntity = existingLocalChild.copy(
                                            name = dto.name,
                                            dateOfBirth = dto.dateOfBirth,
                                            gender = GenderEntity.valueOf(dto.gender),
                                            address = dto.address,
                                            recordStatus = RecordStatus.valueOf(dto.recordStatus),
                                            updatedAt = dto.updatedAt,
                                            syncedAt = receivedAt,
                                            syncStatus = SyncStatus.SYNCED,
                                            pendingChangeId = null,
                                            serverVersion = dto.serverVersion,
                                        )
                                        childDao.upsert(updatedEntity)
                                        pageAppliedSyncedCount++
                                    }

                                    else -> {
                                        // Case C: Profil lokal PENDING, SYNCING, FAILED, atau CONFLICT
                                        // Dilarang menimpa tabel children! Dilarang mengisi server_version sambil PENDING!
                                        // Gunakan childRepository.saveConflictSnapshotAndMarkConflict() untuk atomisitas penuh.
                                        val snapshot = dto.toPendingServerChangeDomain(receivedAt)
                                        val saveResult = childRepository.saveConflictSnapshotAndMarkConflict(
                                            snapshot = snapshot,
                                            errorCode = "PULL_CONFLICT",
                                        )
                                        when (saveResult) {
                                            SaveConflictResult.SUCCESS -> {
                                                pagePendingChangesCount++
                                            }
                                            SaveConflictResult.REJECTED -> {
                                                Log.w(
                                                    TAG,
                                                    "Pull conflict snapshot rejected for child ${dto.childId} (invalid, outdated, or conflicting content).",
                                                )
                                                if (existingLocalChild.syncStatus == SyncStatus.SYNCING) {
                                                    childRepository.revertSyncingChildrenToPending(listOf(dto.childId))
                                                }
                                            }
                                            SaveConflictResult.CHILD_NOT_FOUND -> {
                                                Log.w(
                                                    TAG,
                                                    "Child ${dto.childId} not found in local DB when processing pull conflict.",
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 5. Simpan cursor & timestamp sinkronisasi HANYA setelah seluruh data halaman berhasil diterapkan
                            syncStateDao.upsert(
                                SyncStateEntity(
                                    syncKey = KEY_CHILDREN,
                                    pullCursor = nextCursor,
                                    lastSuccessfulSyncAt = receivedAt,
                                ),
                            )
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Database transaction failed during pull page processing", e)
                        return@withContext AppResult.Failure(NetworkError.Unknown(e))
                    }

                    appliedSyncedProfilesCount += pageAppliedSyncedCount
                    pendingServerChangesCount += pagePendingChangesCount

                    // Tentukan kelanjutan pagination
                    currentCursor = nextCursor
                    // Hentikan loop jika has_more == false atau next_cursor == null/blank atau data kosong
                    hasMore = serverHasMore && !nextCursor.isNullOrBlank()
                }
            }
        }

        AppResult.Success(
            PullSyncSummary(
                pagesProcessedCount = pagesProcessedCount,
                totalPulledProfilesCount = totalPulledProfilesCount,
                appliedSyncedProfilesCount = appliedSyncedProfilesCount,
                pendingServerChangesCount = pendingServerChangesCount,
            ),
        )
    }
}
