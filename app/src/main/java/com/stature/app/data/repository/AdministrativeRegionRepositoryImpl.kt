package com.stature.app.data.repository

import com.stature.app.data.local.dao.AdministrativeRegionDao
import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.RegionLevel
import com.stature.app.data.mapper.toDomain
import com.stature.app.domain.model.AdministrativeRegion
import com.stature.app.domain.repository.AdministrativeRegionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Implementasi [AdministrativeRegionRepository] menggunakan DAO dan mapper.
 *
 * Repository menyediakan abstraksi akses data wilayah dengan domain model.
 * Data wilayah ditarik dari server dan disimpan sebagai referensi readonly.
 */
internal class AdministrativeRegionRepositoryImpl(
    private val regionDao: AdministrativeRegionDao,
) : AdministrativeRegionRepository {

    override suspend fun upsertRegion(
        regionCode: String,
        regionName: String,
        regionLevel: String,
        parentCode: String?,
    ) {
        val entity = AdministrativeRegionEntity(
            regionCode = regionCode,
            regionName = regionName,
            regionLevel = RegionLevel.valueOf(regionLevel),
            parentCode = parentCode,
        )
        regionDao.upsert(entity)
    }

    override suspend fun upsertRegions(regions: List<AdministrativeRegion>) {
        val entities = regions.map { region ->
            AdministrativeRegionEntity(
                regionCode = region.regionCode,
                regionName = region.regionName,
                regionLevel = RegionLevel.valueOf(region.regionLevel),
                parentCode = region.parentCode,
            )
        }
        regionDao.upsertAll(entities)
    }

    override suspend fun getRegionByCode(regionCode: String): AdministrativeRegion? {
        return regionDao.getByCode(regionCode)?.toDomain()
    }

    override suspend fun getRegionsByLevel(regionLevel: String): List<AdministrativeRegion> {
        return regionDao.getByLevel(RegionLevel.valueOf(regionLevel)).map { it.toDomain() }
    }

    override suspend fun getChildRegions(parentCode: String): List<AdministrativeRegion> {
        return regionDao.getChildren(parentCode).map { it.toDomain() }
    }

    override fun observeRegionsByLevel(regionLevel: String): Flow<List<AdministrativeRegion>> {
        return regionDao.observeByLevel(RegionLevel.valueOf(regionLevel)).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeChildRegions(parentCode: String): Flow<List<AdministrativeRegion>> {
        return regionDao.observeVillagesUnder(parentCode).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getAllRegions(): List<AdministrativeRegion> {
        return regionDao.getAll().map { it.toDomain() }
    }

    override suspend fun countRegions(): Int {
        return regionDao.count()
    }

    override suspend fun countRegionsByLevel(regionLevel: String): Int {
        return regionDao.getByLevel(RegionLevel.valueOf(regionLevel)).size
    }

    override suspend fun resolveRegionHierarchy(villageCode: String): String {
        if (villageCode.isBlank()) return ""
        val village = getRegionByCode(villageCode) ?: return villageCode
        val district = village.parentCode?.let { getRegionByCode(it) }
        val regency = district?.parentCode?.let { getRegionByCode(it) }

        val villageName = if (village.regionName.startsWith("Kel") || village.regionName.startsWith("Desa")) {
            village.regionName
        } else {
            "Kel. ${village.regionName}"
        }
        val districtName = if (district?.regionName?.startsWith("Kec") == true) {
            district.regionName
        } else if (district != null) {
            "Kec. ${district.regionName}"
        } else null
        val regencyName = regency?.regionName

        val parts = listOfNotNull(villageName, districtName, regencyName)
        return if (parts.isNotEmpty()) parts.joinToString(", ") else villageCode
    }
}

