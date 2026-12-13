package com.stature.app.data.local.database

import androidx.room.TypeConverter
import com.stature.app.data.local.entity.Classification
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.LocationSource
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.local.entity.RegionLevel
import com.stature.app.data.local.entity.SyncStatus

/**
 * TypeConverter untuk semua enum yang digunakan dalam entity Room.
 *
 * Enum disimpan sebagai TEXT (nama enum), konsisten dengan konvensi
 * docs/data-model.md. Ini membuat nilai di database mudah dibaca
 * dan aman terhadap perubahan urutan ordinal.
 *
 * Jika nilai string tidak dikenali saat membaca dari database,
 * IllegalArgumentException dilempar agar masalah skema terdeteksi lebih awal.
 */
class RoomTypeConverters {

    // SyncStatus

    @TypeConverter
    fun syncStatusToString(value: SyncStatus): String = value.name

    @TypeConverter
    fun stringToSyncStatus(value: String): SyncStatus = SyncStatus.valueOf(value)

    // RecordStatus

    @TypeConverter
    fun recordStatusToString(value: RecordStatus): String = value.name

    @TypeConverter
    fun stringToRecordStatus(value: String): RecordStatus = RecordStatus.valueOf(value)

    // GenderEntity

    @TypeConverter
    fun genderEntityToString(value: GenderEntity): String = value.name

    @TypeConverter
    fun stringToGenderEntity(value: String): GenderEntity = GenderEntity.valueOf(value)

    // LocationSource

    @TypeConverter
    fun locationSourceToString(value: LocationSource): String = value.name

    @TypeConverter
    fun stringToLocationSource(value: String): LocationSource = LocationSource.valueOf(value)

    // Classification

    @TypeConverter
    fun classificationToString(value: Classification): String = value.name

    @TypeConverter
    fun stringToClassification(value: String): Classification = Classification.valueOf(value)

    // RegionLevel

    @TypeConverter
    fun regionLevelToString(value: RegionLevel): String = value.name

    @TypeConverter
    fun stringToRegionLevel(value: String): RegionLevel = RegionLevel.valueOf(value)
}
