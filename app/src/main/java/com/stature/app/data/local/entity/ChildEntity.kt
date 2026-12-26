package com.stature.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Profil anak yang tersimpan secara lokal.
 *
 * FK:
 *   assigned_region_code → administrative_regions.region_code (ON DELETE RESTRICT).
 *
 * created_by_user_id dan updated_by_user_id adalah logical reference ke pengguna;
 * bukan FK ke local_user agar profil tetap dapat dibaca meski pengguna berganti.
 *
 * created_by_user_id nullable karena profil yang masuk via pull tidak menyertakan
 * nilai ini di respons server (docs/data-model.md §Celah 2). Profil yang dibuat
 * secara lokal tetap mengisi nilai ini dengan ID pengguna yang sedang login.
 *
 * updated_by_user_id nullable sesuai skema; diisi saat profil diedit.
 *
 * record_status ditentukan server; aplikasi tidak pernah mengubahnya sendiri
 * (docs/domain-rules.md §2).
 *
 * Tidak ada hapus fisik; gunakan record_status = INACTIVE.
 *
 * Skema: docs/data-model.md §children.
 */
@Entity(
    tableName = "children",
    foreignKeys = [
        ForeignKey(
            entity = AdministrativeRegionEntity::class,
            parentColumns = ["region_code"],
            childColumns = ["assigned_region_code"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["sync_status"]),
        Index(value = ["assigned_region_code"]),
    ],
)
data class ChildEntity(

    @PrimaryKey
    @ColumnInfo(name = "child_id")
    val childId: String,

    @ColumnInfo(name = "name")
    val name: String,

    /** Format YYYY-MM-DD. */
    @ColumnInfo(name = "date_of_birth")
    val dateOfBirth: String,

    /** Disimpan sebagai TEXT; nilai: MALE, FEMALE. */
    @ColumnInfo(name = "gender")
    val gender: GenderEntity,

    @ColumnInfo(name = "address")
    val address: String,

    /**
     * Kode wilayah kerja Nakes, diisi dari local_user.work_region_code
     * saat profil dibuat atau diterima via pull.
     * docs/data-model.md §Celah 1.
     */
    @ColumnInfo(name = "assigned_region_code")
    val assignedRegionCode: String,

    /** Disimpan sebagai TEXT; nilai: ACTIVE, INACTIVE. */
    @ColumnInfo(name = "record_status")
    val recordStatus: RecordStatus,

    /**
     * ID pengguna yang membuat profil ini secara lokal.
     * Null untuk profil yang masuk via pull (server tidak mengirimkan nilai ini).
     * Jangan isi dengan dummy value atau ID pengguna aktif saat ini.
     */
    @ColumnInfo(name = "created_by_user_id")
    val createdByUserId: String?,

    /**
     * ID pengguna yang terakhir mengedit profil ini.
     * Null sebelum ada edit pertama.
     */
    @ColumnInfo(name = "updated_by_user_id")
    val updatedByUserId: String?,

    /** Format ISO 8601 UTC. */
    @ColumnInfo(name = "created_at")
    val createdAt: String,

    /** Format ISO 8601 UTC; diperbarui setiap ada perubahan lokal. */
    @ColumnInfo(name = "updated_at")
    val updatedAt: String,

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

    /**
     * UUID perubahan lokal yang sedang menunggu konfirmasi server.
     * Dibuat baru setiap kali profil dibuat atau diedit.
     * Dikosongkan setelah server mengonfirmasi dengan change_id yang cocok.
     * Digunakan untuk mencocokkan respons push agar respons lama diabaikan.
     * docs/domain-rules.md §7.
     */
    @ColumnInfo(name = "pending_change_id")
    val pendingChangeId: String?,

    /**
     * Versi profil dari server untuk Optimistic Concurrency Control (OCC).
     * - 0L = profil baru lokal (belum pernah tersinkronisasi ke server).
     * - Positif Long (>= 1L) = versi server yang diketahui.
     * - Null = versi server belum diketahui, terutama profil lama hasil migrasi.
     */
    @ColumnInfo(name = "server_version", defaultValue = "NULL")
    val serverVersion: Long? = null,
)
