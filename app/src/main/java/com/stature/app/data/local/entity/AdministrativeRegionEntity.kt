package com.stature.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Wilayah administratif: provinsi, kabupaten/kota, kecamatan, desa/kelurahan.
 *
 * Self-referencing FK: parent_code → region_code (ON DELETE RESTRICT).
 * Simpan induk sebelum anak agar FK tidak dilanggar saat insert batch.
 *
 * Skema: docs/data-model.md §administrative_regions.
 */
@Entity(
    tableName = "administrative_regions",
    foreignKeys = [
        ForeignKey(
            entity = AdministrativeRegionEntity::class,
            parentColumns = ["region_code"],
            childColumns = ["parent_code"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["parent_code"]),
        Index(value = ["region_level"]),
    ],
)
data class AdministrativeRegionEntity(

    @PrimaryKey
    @ColumnInfo(name = "region_code")
    val regionCode: String,

    @ColumnInfo(name = "region_name")
    val regionName: String,

    /** Disimpan sebagai TEXT; nilai: PROVINCE, REGENCY, DISTRICT, VILLAGE. */
    @ColumnInfo(name = "region_level")
    val regionLevel: RegionLevel,

    /** Null untuk provinsi (tidak memiliki induk). */
    @ColumnInfo(name = "parent_code")
    val parentCode: String?,
)
