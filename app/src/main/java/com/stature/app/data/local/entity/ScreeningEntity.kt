package com.stature.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Hasil skrining stunting yang tersimpan secara lokal.
 *
 * FK:
 *   child_id         → children.child_id              (ON DELETE RESTRICT).
 *   manual_region_code → administrative_regions.region_code (ON DELETE RESTRICT).
 *
 * Skrining bersifat immutable setelah tersimpan; satu-satunya kolom yang boleh
 * diperbarui adalah kolom sinkronisasi (sync_status, sync_attempt_count,
 * last_sync_error, synced_at).
 *
 * gender disimpan sebagai snapshot saat skrining dilakukan, terpisah dari
 * data profil anak yang dapat berubah.
 *
 * Riwayat skrining tidak ditarik dari server (pull); hanya push yang dilakukan.
 * docs/domain-rules.md §8.
 *
 * Skema: docs/data-model.md §screenings.
 */
@Entity(
    tableName = "screenings",
    foreignKeys = [
        ForeignKey(
            entity = ChildEntity::class,
            parentColumns = ["child_id"],
            childColumns = ["child_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AdministrativeRegionEntity::class,
            parentColumns = ["region_code"],
            childColumns = ["manual_region_code"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["child_id"]),
        Index(value = ["screened_at"]),
        Index(value = ["sync_status"]),
        Index(value = ["manual_region_code"]),
    ],
)
data class ScreeningEntity(

    @PrimaryKey
    @ColumnInfo(name = "screening_id")
    val screeningId: String,

    @ColumnInfo(name = "child_id")
    val childId: String,

    /** ID pengguna yang melakukan skrining; logical reference, bukan FK. */
    @ColumnInfo(name = "created_by_user_id")
    val createdByUserId: String,

    /** Usia dalam bulan saat skrining; 0–60; diinput Nakes, tidak dihitung ulang. */
    @ColumnInfo(name = "age_months")
    val ageMonths: Int,

    /** Snapshot jenis kelamin saat skrining dilakukan. Disimpan sebagai TEXT. */
    @ColumnInfo(name = "gender")
    val gender: GenderEntity,

    /** Tinggi badan dalam sentimeter; > 0. */
    @ColumnInfo(name = "height_cm")
    val heightCm: Double,

    /** Hasil klasifikasi model ONNX; disimpan sebagai TEXT. */
    @ColumnInfo(name = "classification")
    val classification: Classification,

    /** Waktu skrining dilakukan. Format ISO 8601 UTC. */
    @ColumnInfo(name = "screened_at")
    val screenedAt: String,

    /** Disimpan sebagai TEXT; nilai: GPS, MANUAL. */
    @ColumnInfo(name = "location_source")
    val locationSource: LocationSource,

    /** Wajib diisi jika location_source = GPS; null jika MANUAL. */
    @ColumnInfo(name = "latitude")
    val latitude: Double?,

    /** Wajib diisi jika location_source = GPS; null jika MANUAL. */
    @ColumnInfo(name = "longitude")
    val longitude: Double?,

    /**
     * Wajib diisi jika location_source = MANUAL; null jika GPS.
     * Hanya wilayah tingkat VILLAGE di bawah wilayah kerja Nakes.
     */
    @ColumnInfo(name = "manual_region_code")
    val manualRegionCode: String?,

    /** Format ISO 8601 UTC. */
    @ColumnInfo(name = "created_at")
    val createdAt: String,

    /** Disimpan sebagai TEXT; nilai: PENDING, SYNCING, SYNCED, FAILED. */
    @ColumnInfo(name = "sync_status")
    val syncStatus: SyncStatus,

    /** Jumlah percobaan sinkronisasi otomatis; maks 5 sebelum jadi FAILED. */
    @ColumnInfo(name = "sync_attempt_count", defaultValue = "0")
    val syncAttemptCount: Int = 0,

    /**
     * Kode error terakhir dari server atau nilai sentinel lokal.
     * Simpan kode, bukan pesan: error_code server, "CONFLICT", atau "RETRY_EXHAUSTED".
     * Null jika belum pernah gagal.
     */
    @ColumnInfo(name = "last_sync_error")
    val lastSyncError: String?,

    /** Format ISO 8601 UTC; diisi saat status menjadi SYNCED. */
    @ColumnInfo(name = "synced_at")
    val syncedAt: String?,
)
