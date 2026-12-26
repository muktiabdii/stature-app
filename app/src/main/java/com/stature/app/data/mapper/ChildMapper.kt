package com.stature.app.data.mapper

import com.stature.app.data.local.entity.ChildEntity
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.Gender

/**
 * Mapper antara ChildEntity (Room) dan Child (domain).
 *
 * Konversi enum Gender dilakukan eksplisit via name, bukan ordinal.
 */

fun ChildEntity.toDomain(): Child = Child(
    childId = childId,
    name = name,
    dateOfBirth = dateOfBirth,
    gender = gender.toDomain(),
    address = address,
    assignedRegionCode = assignedRegionCode,
    recordStatus = recordStatus.name,
    createdByUserId = createdByUserId,
    updatedByUserId = updatedByUserId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus.name,
    syncAttemptCount = syncAttemptCount,
    lastSyncError = lastSyncError,
    syncedAt = syncedAt,
    pendingChangeId = pendingChangeId,
    serverVersion = serverVersion,
)

fun Child.toEntity(): ChildEntity = ChildEntity(
    childId = childId,
    name = name,
    dateOfBirth = dateOfBirth,
    gender = gender.toEntity(),
    address = address,
    assignedRegionCode = assignedRegionCode,
    recordStatus = com.stature.app.data.local.entity.RecordStatus.valueOf(recordStatus),
    createdByUserId = createdByUserId,
    updatedByUserId = updatedByUserId,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = com.stature.app.data.local.entity.SyncStatus.valueOf(syncStatus),
    syncAttemptCount = syncAttemptCount,
    lastSyncError = lastSyncError,
    syncedAt = syncedAt,
    pendingChangeId = pendingChangeId,
    serverVersion = serverVersion,
)

private fun GenderEntity.toDomain(): Gender = when (this) {
    GenderEntity.MALE -> Gender.MALE
    GenderEntity.FEMALE -> Gender.FEMALE
}

private fun Gender.toEntity(): GenderEntity = when (this) {
    Gender.MALE -> GenderEntity.MALE
    Gender.FEMALE -> GenderEntity.FEMALE
}
