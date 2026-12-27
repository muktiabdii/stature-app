package com.stature.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Data Nakes yang tersimpan secara lokal setelah login berhasil.
 *
 * Hanya satu baris yang diharapkan aktif pada satu waktu.
 * Token dan expires_at disimpan di penyimpanan aman (Android Keystore / EncryptedSharedPreferences),
 * bukan di tabel ini.
 *
 * FK: work_region_code → administrative_regions.region_code (ON DELETE RESTRICT).
 *
 * Skema: docs/data-model.md §local_user.
 */
@Entity(
    tableName = "local_user",
    foreignKeys = [
        ForeignKey(
            entity = AdministrativeRegionEntity::class,
            parentColumns = ["region_code"],
            childColumns = ["work_region_code"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
)
data class LocalUserEntity(

    @PrimaryKey
    @ColumnInfo(name = "user_id")
    val userId: String,

    /** Kode wilayah kerja Nakes; selalu tingkat VILLAGE. */
    @ColumnInfo(name = "work_region_code", index = true)
    val workRegionCode: String,

    /** Null sebelum login pertama; diperbarui tiap login berhasil. Format ISO 8601 UTC. */
    @ColumnInfo(name = "last_login_at")
    val lastLoginAt: String?,

    /**
     * Nama Nakes dari respons login, untuk sapaan di Beranda.
     * Null untuk sesi lama (hasil migrasi) sampai Nakes login ulang.
     */
    @ColumnInfo(name = "name", defaultValue = "NULL")
    val name: String? = null,

    /**
     * Email Nakes dari respons login, untuk ditampilkan di layar Akun.
     * Null untuk sesi lama (hasil migrasi) sampai Nakes login ulang.
     */
    @ColumnInfo(name = "email", defaultValue = "NULL")
    val email: String? = null,
)
