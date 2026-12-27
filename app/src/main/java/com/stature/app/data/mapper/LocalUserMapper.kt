package com.stature.app.data.mapper

import com.stature.app.data.local.entity.LocalUserEntity
import com.stature.app.domain.model.LocalUser

/**
 * Mapper antara LocalUserEntity (Room) dan LocalUser (domain).
 *
 * Tidak ada konversi enum atau kompleksitas — mapping langsung field-to-field.
 */

fun LocalUserEntity.toDomain(): LocalUser = LocalUser(
    userId = userId,
    workRegionCode = workRegionCode,
    lastLoginAt = lastLoginAt,
    name = name,
    email = email,
)

fun LocalUser.toEntity(): LocalUserEntity = LocalUserEntity(
    userId = userId,
    workRegionCode = workRegionCode,
    lastLoginAt = lastLoginAt,
    name = name,
    email = email,
)
