package com.stature.app.data.mapper

import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.PendingServerChangeEntity
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.PendingServerChange

/**
 * Mapper antara PendingServerChangeEntity (Room) dan PendingServerChange (domain).
 *
 * Gender dikonversi eksplisit via enum values, bukan ordinal.
 * record_status disimpan sebagai String di domain.
 */

fun PendingServerChangeEntity.toDomain(): PendingServerChange = PendingServerChange(
    childId = childId,
    name = name,
    dateOfBirth = dateOfBirth,
    gender = gender.toDomain(),
    address = address,
    recordStatus = recordStatus.name,
    serverUpdatedAt = serverUpdatedAt,
    receivedAt = receivedAt,
    serverVersion = serverVersion,
)

fun PendingServerChange.toEntity(): PendingServerChangeEntity = PendingServerChangeEntity(
    childId = childId,
    name = name,
    dateOfBirth = dateOfBirth,
    gender = gender.toEntity(),
    address = address,
    recordStatus = com.stature.app.data.local.entity.RecordStatus.valueOf(recordStatus),
    serverUpdatedAt = serverUpdatedAt,
    receivedAt = receivedAt,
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
