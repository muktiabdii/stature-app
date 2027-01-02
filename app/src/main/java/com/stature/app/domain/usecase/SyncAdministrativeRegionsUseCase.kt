package com.stature.app.domain.usecase

import android.util.Log
import androidx.room.withTransaction
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.AdministrativeRegionDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.dao.SyncStateDao
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.RegionLevel
import com.stature.app.data.local.entity.SyncStateEntity
import com.stature.app.data.mapper.toDomain
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.data.remote.api.NetworkErrorMapper
import com.stature.app.data.remote.api.RegionApiService
import com.stature.app.data.remote.dto.RegionDto
import com.stature.app.data.remote.interceptor.SessionRequestTag
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.session.SessionCommitGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

private const val TAG = "SyncAdminRegions"
private const val KEY_ADMINISTRATIVE_REGIONS = "ADMINISTRATIVE_REGIONS"

/**
 * Use case untuk mengunduh dan menyinkronkan master data wilayah administratif
 * dari backend ke Room database lokal (Fase 4.4.2, OF22, & OF23).
 *
 * Aturan cursor versi (`ADMINISTRATIVE_REGIONS`) & keamanan konkurensi:
 * - Retained cursor HANYA dikirim apabila wilayah kerja pengguna aktif sudah memiliki
 *   record master non-placeholder yang valid di lokal ([findValidAdministrativeRegion]).
 * - HTTP call berjalan di luar [SessionCommitGate].
 * - Validasi ulang akhir sesi (`generation`, `userId`, `!isTransitionInProgress`,
 *   `!hasCorruptedCredentials`, serta kecocokan `local_user`) dan commit atomik Room
 *   (`regionDao.upsertAll` + `syncStateDao.upsert`) berjalan di dalam [SessionCommitGate]
 *   sehingga bebas TOCTOU terhadap logout, account switching, maupun region change (OF23).
 * - Lock order: `transitionMutex` → `syncMutex` → `SessionCommitGate` →
 *   `Room transaction` → `SecureTokenStorage.lock`.
 */
class SyncAdministrativeRegionsUseCase @Inject constructor(
    private val regionApiService: RegionApiService,
    private val database: StatureDatabase,
    private val regionDao: AdministrativeRegionDao,
    private val localUserDao: LocalUserDao,
    private val syncStateDao: SyncStateDao,
    private val sessionRepository: SessionRepository,
    private val commitGate: SessionCommitGate,
    private val dispatchers: CoroutineDispatchers,
) {
    suspend operator fun invoke(): AppResult<Unit, NetworkError> = withContext(dispatchers.io) {
        val initialSnapshot = sessionRepository.readSessionSnapshot()
        if (initialSnapshot.isTransitionInProgress || initialSnapshot.hasCorruptedCredentials) {
            return@withContext AppResult.Failure(NetworkError.Unauthorized("Session transition in progress."))
        }
        val expectedUserId = initialSnapshot.userId?.takeIf { it.isNotBlank() }
        val sessionTag = expectedUserId?.let { userId ->
            SessionRequestTag(initialSnapshot.generation, userId)
        }

        val currentSyncState = syncStateDao.getByKey(KEY_ADMINISTRATIVE_REGIONS)
        val activeWorkRegionCode = localUserDao.getAll().singleOrNull()?.workRegionCode
        val hasValidActiveRegion = hasValidMasterRegion(activeWorkRegionCode)
        val localVersion = if (hasValidActiveRegion) currentSyncState?.pullCursor else null

        // HTTP call berjalan TANPA menahan SessionCommitGate
        val networkResult = NetworkErrorMapper.safeCall {
            regionApiService.getRegions(version = localVersion, expectedSession = sessionTag)
        }

        when (networkResult) {
            is AppResult.Failure -> {
                Log.w(TAG, "SyncAdministrativeRegionsUseCase: region download failed: ${networkResult.error}")
                AppResult.Failure(networkResult.error)
            }
            is AppResult.Success -> {
                val response = networkResult.value
                val isUpToDate = response.data.upToDate
                val newVersion = response.data.version
                val regionDtos = response.data.regions

                // Final validation + logical commit Room terlindungi oleh shared commit barrier (OF23)
                commitGate.withLock {
                    val latestSnapshot = sessionRepository.readSessionSnapshot()
                    if (latestSnapshot.generation != initialSnapshot.generation ||
                        latestSnapshot.userId != initialSnapshot.userId ||
                        latestSnapshot.isTransitionInProgress ||
                        latestSnapshot.hasCorruptedCredentials
                    ) {
                        return@withLock AppResult.Failure(
                            NetworkError.Unauthorized("Session changed during administrative region sync."),
                        )
                    }
                    if (expectedUserId != null) {
                        val currentLocalUser = localUserDao.getAll().singleOrNull()
                        if (currentLocalUser == null || currentLocalUser.userId != expectedUserId) {
                            return@withLock AppResult.Failure(
                                NetworkError.Unauthorized("Active local user changed during administrative region sync."),
                            )
                        }
                    }

                    if (!isUpToDate && !regionDtos.isNullOrEmpty()) {
                        try {
                            val idToCodeMap = regionDtos
                                .filter { !it.id.isNullOrBlank() }
                                .associate { it.id!! to it.regionCode }

                            val sortedDtos = sortRegionsHierarchically(regionDtos)

                            val entities = sortedDtos.map { dto ->
                                val resolvedParentCode = if (!dto.parentId.isNullOrBlank()) {
                                    idToCodeMap[dto.parentId] ?: deriveParentCodeFallback(dto.regionCode, dto.regionLevel)
                                } else {
                                    null
                                }

                                AdministrativeRegionEntity(
                                    regionCode = dto.regionCode,
                                    regionName = dto.regionName,
                                    regionLevel = parseRegionLevel(dto.regionLevel),
                                    parentCode = resolvedParentCode,
                                )
                            }

                            val now = Instant.now().toString()
                            val versionToSave = newVersion ?: localVersion ?: now

                            // Satu transaksi Room atomik: kegagalan sync_state membatalkan upsert wilayah (OF23).
                            database.withTransaction {
                                regionDao.upsertAll(entities)
                                syncStateDao.upsert(
                                    SyncStateEntity(
                                        syncKey = KEY_ADMINISTRATIVE_REGIONS,
                                        pullCursor = versionToSave,
                                        lastSuccessfulSyncAt = now,
                                    ),
                                )
                            }
                            AppResult.Success(Unit)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            Log.e(TAG, "SyncAdministrativeRegionsUseCase: exception during region sync", e)
                            AppResult.Failure(NetworkError.Unknown(e))
                        }
                    } else {
                        // Jangan menimpa cursor/timestamp sukses jika wilayah aktif tetap belum valid (OF22).
                        if (hasValidActiveRegion) {
                            val now = Instant.now().toString()
                            try {
                                syncStateDao.upsert(
                                    SyncStateEntity(
                                        syncKey = KEY_ADMINISTRATIVE_REGIONS,
                                        pullCursor = localVersion ?: newVersion,
                                        lastSuccessfulSyncAt = now,
                                    ),
                                )
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                Log.e(TAG, "SyncAdministrativeRegionsUseCase: error updating sync_state", e)
                            }
                        }
                        AppResult.Success(Unit)
                    }
                }
            }
        }
    }

    private suspend fun hasValidMasterRegion(workRegionCode: String?): Boolean {
        if (workRegionCode.isNullOrBlank()) return false
        val exact = regionDao.getByCode(workRegionCode)?.toDomain()
        return findValidAdministrativeRegion(
            workRegionCode = workRegionCode,
            exact = exact,
            allRegions = { regionDao.getAll().map { it.toDomain() } },
        ) != null
    }

    private fun sortRegionsHierarchically(dtos: List<RegionDto>): List<RegionDto> {
        val levelOrder = mapOf(
            RegionLevel.PROVINCE to 1,
            RegionLevel.REGENCY to 2,
            RegionLevel.DISTRICT to 3,
            RegionLevel.VILLAGE to 4,
        )
        return dtos.sortedBy { dto ->
            val level = parseRegionLevel(dto.regionLevel)
            levelOrder[level] ?: 5
        }
    }

    private fun parseRegionLevel(levelString: String): RegionLevel {
        return try {
            RegionLevel.valueOf(levelString.uppercase())
        } catch (_: Exception) {
            RegionLevel.VILLAGE
        }
    }

    private fun deriveParentCodeFallback(regionCode: String, regionLevelString: String): String? {
        val level = parseRegionLevel(regionLevelString)
        if (level == RegionLevel.PROVINCE) return null
        if (regionCode.contains(".")) {
            val lastDotIndex = regionCode.lastIndexOf('.')
            if (lastDotIndex > 0) {
                return regionCode.substring(0, lastDotIndex)
            }
        }
        return null
    }
}
