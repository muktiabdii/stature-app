package com.stature.app.data.mapper

import com.stature.app.data.local.entity.ChildEntity
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.LocationSource
import com.stature.app.data.local.entity.PendingServerChangeEntity
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.local.entity.ScreeningEntity
import com.stature.app.data.local.entity.SyncStatus
import com.stature.app.data.remote.dto.PullChildDto
import com.stature.app.data.remote.dto.PushChildDto
import com.stature.app.data.remote.dto.PushLocationDto
import com.stature.app.data.remote.dto.PushScreeningDto
import com.stature.app.domain.model.PendingServerChange

/**
 * Mapper untuk pengubahan data antara Room Entities lokal dan DTO remote sinkronisasi.
 *
 * Tidak melakukan operasi database atau conflict handling.
 */

/**
 * Konversi [ChildEntity] lokal ke DTO request push.
 */
fun ChildEntity.toPushDto(): PushChildDto = PushChildDto(
    childId = childId,
    changeId = pendingChangeId ?: childId,
    name = name,
    dateOfBirth = dateOfBirth,
    gender = gender.name,
    address = address,
    baseVersion = serverVersion,
)

/**
 * Konversi [ScreeningEntity] lokal ke DTO request push.
 *
 * Menangani format lokasi per aturan domain:
 * - GPS: Mengirim [PushLocationDto] (latitude & longitude), `manual_region_code` = null.
 * - MANUAL: Mengirim `manual_region_code`, `location` = null.
 */
fun ScreeningEntity.toPushDto(): PushScreeningDto = PushScreeningDto(
    screeningId = screeningId,
    childId = childId,
    ageMonths = ageMonths,
    gender = gender.name,
    heightCm = heightCm,
    classification = classification.name,
    screenedAt = screenedAt,
    locationSource = locationSource.name,
    location = if ((locationSource == LocationSource.GPS) && (latitude != null) && (longitude != null)) {
        PushLocationDto(latitude = latitude, longitude = longitude)
    } else null,
    manualRegionCode = if (locationSource == LocationSource.MANUAL) {
        manualRegionCode
    } else null,
)

/**
 * Konversi [PullChildDto] hasil pull server ke [PendingServerChangeEntity].
 *
 * Digunakan ketika data profil lokal sedang dalam status PENDING, SYNCING, atau FAILED.
 */
fun PullChildDto.toPendingServerChangeEntity(receivedAt: String): PendingServerChangeEntity = PendingServerChangeEntity(
    childId = childId,
    name = name,
    dateOfBirth = dateOfBirth,
    gender = GenderEntity.valueOf(gender),
    address = address,
    recordStatus = RecordStatus.valueOf(recordStatus),
    serverUpdatedAt = updatedAt,
    receivedAt = receivedAt,
    serverVersion = serverVersion,
)

/**
 * Konversi [PullChildDto] hasil pull/push conflict server ke domain model [PendingServerChange].
 */
fun PullChildDto.toPendingServerChangeDomain(receivedAt: String): PendingServerChange = PendingServerChange(
    childId = childId,
    name = name,
    dateOfBirth = dateOfBirth,
    gender = com.stature.app.domain.model.Gender.valueOf(gender),
    address = address,
    recordStatus = recordStatus,
    serverUpdatedAt = updatedAt,
    receivedAt = receivedAt,
    serverVersion = serverVersion,
)

/**
 * Konversi [PullChildDto] hasil pull server langsung ke [ChildEntity] lokal.
 *
 * Digunakan ketika data profil lokal belum ada atau sudah berstatus SYNCED.
 */
fun PullChildDto.toChildEntity(workRegionCode: String, receivedAt: String): ChildEntity = ChildEntity(
    childId = childId,
    name = name,
    dateOfBirth = dateOfBirth,
    gender = GenderEntity.valueOf(gender),
    address = address,
    assignedRegionCode = workRegionCode,
    recordStatus = RecordStatus.valueOf(recordStatus),
    createdByUserId = null,
    updatedByUserId = null,
    createdAt = updatedAt,
    updatedAt = updatedAt,
    syncStatus = SyncStatus.SYNCED,
    syncAttemptCount = 0,
    lastSyncError = null,
    syncedAt = receivedAt,
    pendingChangeId = null,
    serverVersion = serverVersion,
)
