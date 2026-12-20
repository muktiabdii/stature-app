package com.stature.app.domain.usecase

import android.util.Log
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.local.dao.AdministrativeRegionDao
import com.stature.app.data.local.dao.SyncStateDao
import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.RegionLevel
import com.stature.app.data.local.entity.SyncStateEntity
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.data.remote.api.NetworkErrorMapper
import com.stature.app.data.remote.api.RegionApiService
import com.stature.app.data.remote.dto.RegionDto
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

private const val TAG = "StatureRegionSync"
private const val KEY_ADMINISTRATIVE_REGIONS = "ADMINISTRATIVE_REGIONS"

/**
 * Use case untuk mengunduh dan menyinkronkan master data wilayah administratif
 * dari backend ke Room database lokal (Fase 4.4.2).
 *
 * Mengikuti kontrak GET /api/v1/reference/regions?version= dan data-model.md §sync_state.
 */
class SyncAdministrativeRegionsUseCase @Inject constructor(
    private val regionApiService: RegionApiService,
    private val regionDao: AdministrativeRegionDao,
    private val syncStateDao: SyncStateDao,
    private val dispatchers: CoroutineDispatchers,
) {
    suspend operator fun invoke(): AppResult<Unit, NetworkError> = withContext(dispatchers.io) {
        Log.d(TAG, "SyncAdministrativeRegionsUseCase: starting region sync...")

        val currentSyncState = syncStateDao.getByKey(KEY_ADMINISTRATIVE_REGIONS)
        val localVersion = currentSyncState?.pullCursor

        Log.d(TAG, "SyncAdministrativeRegionsUseCase: local region version=$localVersion")

        val networkResult = NetworkErrorMapper.safeCall {
            regionApiService.getRegions(version = localVersion)
        }

        when (networkResult) {
            is AppResult.Failure -> {
                Log.w(TAG, "SyncAdministrativeRegionsUseCase: region download failed: ${networkResult.error}")
                // Jika jaringan/server gagal, pertahankan data lokal yang ada dan kembalikan Failure secara aman
                AppResult.Failure(networkResult.error)
            }
            is AppResult.Success -> {
                val response = networkResult.value
                val isUpToDate = response.data.upToDate
                val newVersion = response.data.version
                val regionDtos = response.data.regions

                Log.d(TAG, "StatureRegionSync [DIAGNOSTIC]: API response upToDate=$isUpToDate, version=$newVersion, regionDtos count=${regionDtos?.size}")

                if (!isUpToDate && !regionDtos.isNullOrEmpty()) {
                    Log.d(TAG, "SyncAdministrativeRegionsUseCase: received ${regionDtos.size} regions, version=$newVersion")

                    // 1. Peta dari UUID (id) ke regionCode administratif
                    val idToCodeMap = regionDtos
                        .filter { !it.id.isNullOrBlank() }
                        .associate { it.id!! to it.regionCode }

                    // Sampel 3 wilayah pertama untuk diagnostik
                    regionDtos.take(3).forEach { dto ->
                        Log.d(TAG, "StatureRegionSync [SAMPLE]: id=${dto.id}, code=${dto.regionCode}, name=${dto.regionName}, level=${dto.regionLevel}, parentId=${dto.parentId}")
                    }

                    // 2. Urutkan berdasarkan hierarki (PROVINCE -> REGENCY -> DISTRICT -> VILLAGE)
                    // agar parent disisipkan sebelum child untuk menjaga FK constraint
                    val sortedDtos = sortRegionsHierarchically(regionDtos)

                    // 3. Petakan DTO ke Room Entity dengan resolusi parentId (UUID) -> parentCode (administrative regionCode)
                    val entities = sortedDtos.map { dto ->
                        val resolvedParentCode = if (!dto.parentId.isNullOrBlank()) {
                            idToCodeMap[dto.parentId] ?: deriveParentCodeFallback(dto.regionCode, dto.regionLevel)
                        } else null

                        AdministrativeRegionEntity(
                            regionCode = dto.regionCode,
                            regionName = dto.regionName,
                            regionLevel = parseRegionLevel(dto.regionLevel),
                            parentCode = resolvedParentCode,
                        )
                    }

                    regionDao.upsertAll(entities)
                    val countAfterUpsert = regionDao.count()
                    Log.d(TAG, "StatureRegionSync [DIAGNOSTIC]: successfully upserted ${entities.size} entities. Room total region count is now $countAfterUpsert")

                    val now = Instant.now().toString()
                    syncStateDao.upsert(
                        SyncStateEntity(
                            syncKey = KEY_ADMINISTRATIVE_REGIONS,
                            pullCursor = newVersion,
                            lastSuccessfulSyncAt = now,
                        ),
                    )
                    Log.d(TAG, "SyncAdministrativeRegionsUseCase: updated sync_state with version=$newVersion")
                } else {
                    Log.d(TAG, "SyncAdministrativeRegionsUseCase: upToDate=true or regions is null/empty. Local version $localVersion is up-to-date")
                    val now = Instant.now().toString()
                    syncStateDao.upsert(
                        SyncStateEntity(
                            syncKey = KEY_ADMINISTRATIVE_REGIONS,
                            pullCursor = localVersion ?: newVersion,
                            lastSuccessfulSyncAt = now,
                        ),
                    )
                }

                AppResult.Success(Unit)
            }
        }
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
