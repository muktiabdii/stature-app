package com.stature.app.data.mapper

import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.domain.model.AdministrativeRegion

/**
 * Mapper antara AdministrativeRegionEntity (Room) dan AdministrativeRegion (domain).
 *
 * regionLevel dikonversi dari enum ke String karena domain tidak perlu enum terpisah.
 */

fun AdministrativeRegionEntity.toDomain(): AdministrativeRegion = AdministrativeRegion(
    regionCode = regionCode,
    regionName = regionName,
    regionLevel = regionLevel.name,
    parentCode = parentCode,
)

fun AdministrativeRegion.toEntity(): AdministrativeRegionEntity = AdministrativeRegionEntity(
    regionCode = regionCode,
    regionName = regionName,
    regionLevel = com.stature.app.data.local.entity.RegionLevel.valueOf(regionLevel),
    parentCode = parentCode,
)
