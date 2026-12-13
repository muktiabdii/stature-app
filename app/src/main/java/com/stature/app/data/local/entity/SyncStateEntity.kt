package com.stature.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Status sinkronisasi per jenis data.
 *
 * Nilai sync_key yang valid:
 *   "CHILDREN"               – cursor pull profil anak dari server.
 *   "ADMINISTRATIVE_REGIONS" – versi data wilayah (bukan cursor, tapi opak string).
 *
 * pull_cursor bersifat opak; simpan apa adanya dari server dan kirim kembali
 * tanpa modifikasi pada permintaan berikutnya.
 * Untuk wilayah, nilainya adalah version string dari respons /reference/regions.
 *
 * Simpan pull_cursor HANYA setelah seluruh data satu halaman berhasil diterapkan
 * ke Room (docs/domain-rules.md §8).
 *
 * Skema: docs/data-model.md §sync_state.
 */
@Entity(tableName = "sync_state")
data class SyncStateEntity(

    /**
     * Kunci jenis data yang disinkronisasi.
     * Nilai yang sah: "CHILDREN", "ADMINISTRATIVE_REGIONS".
     */
    @PrimaryKey
    @ColumnInfo(name = "sync_key")
    val syncKey: String,

    /**
     * Cursor pull terakhir yang berhasil, atau versi wilayah.
     * Null sebelum sinkronisasi pertama berhasil.
     */
    @ColumnInfo(name = "pull_cursor")
    val pullCursor: String?,

    /** Format ISO 8601 UTC; null sebelum sinkronisasi pertama berhasil. */
    @ColumnInfo(name = "last_successful_sync_at")
    val lastSuccessfulSyncAt: String?,
)
