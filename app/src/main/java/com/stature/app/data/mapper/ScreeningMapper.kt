package com.stature.app.data.mapper

import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.ScreeningEntity
import com.stature.app.data.local.entity.ScreeningWithChildEntity
import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus
import com.stature.app.domain.model.Screening

/**
 * Mapper antara ScreeningEntity (Room) dan Screening (domain).
 *
 * Gender dan Classification dikonversi eksplisit via enum values, bukan ordinal.
 */

fun ScreeningWithChildEntity.toDomain(): ActiveScreeningItem = ActiveScreeningItem(
    screening = screening.toDomain(),
    childName = childName,
)

fun ScreeningEntity.toDomain(): Screening = Screening(
    screeningId = screeningId,
    childId = childId,
    createdByUserId = createdByUserId,
    ageMonths = ageMonths,
    gender = gender.toDomain(),
    heightCm = heightCm,
    classification = classification.toDomain(),
    screenedAt = screenedAt,
    locationSource = locationSource.name,
    latitude = latitude,
    longitude = longitude,
    manualRegionCode = manualRegionCode,
    createdAt = createdAt,
    syncStatus = syncStatus.name,
    syncAttemptCount = syncAttemptCount,
    lastSyncError = lastSyncError,
    syncedAt = syncedAt,
)

fun Screening.toEntity(): ScreeningEntity = ScreeningEntity(
    screeningId = screeningId,
    childId = childId,
    createdByUserId = createdByUserId,
    ageMonths = ageMonths,
    gender = gender.toEntity(),
    heightCm = heightCm,
    classification = classification.toEntity(),
    screenedAt = screenedAt,
    locationSource = com.stature.app.data.local.entity.LocationSource.valueOf(locationSource),
    latitude = latitude,
    longitude = longitude,
    manualRegionCode = manualRegionCode,
    createdAt = createdAt,
    syncStatus = com.stature.app.data.local.entity.SyncStatus.valueOf(syncStatus),
    syncAttemptCount = syncAttemptCount,
    lastSyncError = lastSyncError,
    syncedAt = syncedAt,
)

private fun GenderEntity.toDomain(): Gender = when (this) {
    GenderEntity.MALE -> Gender.MALE
    GenderEntity.FEMALE -> Gender.FEMALE
}

private fun Gender.toEntity(): GenderEntity = when (this) {
    Gender.MALE -> GenderEntity.MALE
    Gender.FEMALE -> GenderEntity.FEMALE
}

private fun com.stature.app.data.local.entity.Classification.toDomain(): NutritionalStatus = when (this) {
    com.stature.app.data.local.entity.Classification.SEVERELY_STUNTED -> NutritionalStatus.SEVERELY_STUNTED
    com.stature.app.data.local.entity.Classification.STUNTED -> NutritionalStatus.STUNTED
    com.stature.app.data.local.entity.Classification.NORMAL -> NutritionalStatus.NORMAL
    com.stature.app.data.local.entity.Classification.TALL -> NutritionalStatus.TALL
}

private fun NutritionalStatus.toEntity(): com.stature.app.data.local.entity.Classification = when (this) {
    NutritionalStatus.SEVERELY_STUNTED -> com.stature.app.data.local.entity.Classification.SEVERELY_STUNTED
    NutritionalStatus.STUNTED -> com.stature.app.data.local.entity.Classification.STUNTED
    NutritionalStatus.NORMAL -> com.stature.app.data.local.entity.Classification.NORMAL
    NutritionalStatus.TALL -> com.stature.app.data.local.entity.Classification.TALL
}
