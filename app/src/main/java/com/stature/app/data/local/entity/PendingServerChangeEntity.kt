package com.stature.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Perubahan profil anak dari server yang belum dapat diterapkan karena
 * data lokal sedang dalam status PENDING, SYNCING, atau FAILED.
 *
 * Satu baris per profil; selalu merupakan versi terbaru dari server.
 * Baris ini digantikan (di-upsert) jika server mengirim versi yang lebih baru
 * sebelum konflik lokal terselesaikan.
 *
 * Setelah profil lokal menjadi SYNCED, ambil HANYA record_status dari baris ini,
 * terapkan ke ChildEntity, lalu hapus baris ini.
 * Jangan terapkan kolom lainnya. (docs/domain-rules.md §8)
 *
 * FK: child_id → children.child_id (ON DELETE RESTRICT).
 * Relasi: children 1 — 0..1 pending_server_changes.
 *
 * Skema: docs/data-model.md §pending_server_changes.
 */
@Entity(
    tableName = "pending_server_changes",
    foreignKeys = [
        ForeignKey(
            entity = ChildEntity::class,
            parentColumns = ["child_id"],
            childColumns = ["child_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
)
data class PendingServerChangeEntity(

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

    /** Disimpan sebagai TEXT; nilai: ACTIVE, INACTIVE. */
    @ColumnInfo(name = "record_status")
    val recordStatus: RecordStatus,

    /** Nilai updated_at dari respons pull server. Format ISO 8601 UTC. */
    @ColumnInfo(name = "server_updated_at")
    val serverUpdatedAt: String,

    /** Waktu baris ini diterima dan disimpan di perangkat. Format ISO 8601 UTC. */
    @ColumnInfo(name = "received_at")
    val receivedAt: String,

    /**
     * Versi profil dari server untuk snapshot konflik / pull OCC.
     * - Positif Long (>= 1L) = versi server snapshot terkini.
     * - Null = versi belum diketahui dari data lama pasca-migrasi.
     */
    @ColumnInfo(name = "server_version", defaultValue = "NULL")
    val serverVersion: Long? = null,
)
