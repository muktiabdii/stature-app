package com.stature.app.data.local.dao

import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.ChildEntity
import com.stature.app.data.local.entity.Classification
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.LocalUserEntity
import com.stature.app.data.local.entity.LocationSource
import com.stature.app.data.local.entity.PendingServerChangeEntity
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.local.entity.RegionLevel
import com.stature.app.data.local.entity.ScreeningEntity
import com.stature.app.data.local.entity.SyncStatus

/** Pre-built entities for DAO tests. All IDs are deterministic for easy assertion. */
object DaoFixtures {

    // Region hierarchy: province → regency → district → village
    val province = AdministrativeRegionEntity(
        regionCode = "11",
        regionName = "Aceh",
        regionLevel = RegionLevel.PROVINCE,
        parentCode = null,
    )
    val regency = AdministrativeRegionEntity(
        regionCode = "11.01",
        regionName = "Kabupaten Simeulue",
        regionLevel = RegionLevel.REGENCY,
        parentCode = "11",
    )
    val district = AdministrativeRegionEntity(
        regionCode = "11.01.01",
        regionName = "Teupah Selatan",
        regionLevel = RegionLevel.DISTRICT,
        parentCode = "11.01",
    )
    val village = AdministrativeRegionEntity(
        regionCode = "11.01.01.001",
        regionName = "Latiung",
        regionLevel = RegionLevel.VILLAGE,
        parentCode = "11.01.01",
    )
    val village2 = AdministrativeRegionEntity(
        regionCode = "11.01.01.002",
        regionName = "Salur",
        regionLevel = RegionLevel.VILLAGE,
        parentCode = "11.01.01",
    )

    val localUser = LocalUserEntity(
        userId = "user-001",
        workRegionCode = "11.01.01.001",
        lastLoginAt = "2025-01-01T08:00:00Z",
    )

    fun childEntity(
        childId: String = "child-001",
        name: String = "Anak Pertama",
        syncStatus: SyncStatus = SyncStatus.PENDING,
        recordStatus: RecordStatus = RecordStatus.ACTIVE,
        pendingChangeId: String? = "pci-001",
        assignedRegionCode: String = "11.01.01.001",
    ) = ChildEntity(
        childId = childId,
        name = name,
        dateOfBirth = "2023-06-15",
        gender = GenderEntity.MALE,
        address = "Jl. Contoh No. 1",
        assignedRegionCode = assignedRegionCode,
        recordStatus = recordStatus,
        createdByUserId = "user-001",
        updatedByUserId = null,
        createdAt = "2025-01-01T09:00:00Z",
        updatedAt = "2025-01-01T09:00:00Z",
        syncStatus = syncStatus,
        syncAttemptCount = 0,
        lastSyncError = null,
        syncedAt = null,
        pendingChangeId = pendingChangeId,
    )

    fun screeningEntity(
        screeningId: String = "screen-001",
        childId: String = "child-001",
        syncStatus: SyncStatus = SyncStatus.PENDING,
        locationSource: LocationSource = LocationSource.GPS,
        manualRegionCode: String? = null,
    ) = ScreeningEntity(
        screeningId = screeningId,
        childId = childId,
        createdByUserId = "user-001",
        ageMonths = 18,
        gender = GenderEntity.MALE,
        heightCm = 75.5,
        classification = Classification.NORMAL,
        screenedAt = "2025-01-01T10:00:00Z",
        locationSource = locationSource,
        latitude = if (locationSource == LocationSource.GPS) -5.123 else null,
        longitude = if (locationSource == LocationSource.GPS) 95.456 else null,
        manualRegionCode = manualRegionCode,
        createdAt = "2025-01-01T10:00:00Z",
        syncStatus = syncStatus,
        syncAttemptCount = 0,
        lastSyncError = null,
        syncedAt = null,
    )

    fun pendingServerChange(childId: String = "child-001") = PendingServerChangeEntity(
        childId = childId,
        name = "Nama Baru Dari Server",
        dateOfBirth = "2023-06-15",
        gender = GenderEntity.FEMALE,
        address = "Jl. Server No. 2",
        recordStatus = RecordStatus.ACTIVE,
        serverUpdatedAt = "2025-01-02T08:00:00Z",
        receivedAt = "2025-01-02T09:00:00Z",
    )
}
