package com.stature.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.stature.app.data.local.entity.SyncStateEntity

/**
 * DAO untuk tabel sync_state.
 *
 * Nilai sync_key yang digunakan aplikasi:
 *   SyncStateEntity.KEY_CHILDREN               = "CHILDREN"
 *   SyncStateEntity.KEY_ADMINISTRATIVE_REGIONS  = "ADMINISTRATIVE_REGIONS"
 *
 * pull_cursor bersifat opak; simpan dan kirim kembali apa adanya.
 * Cursor hanya diperbarui setelah seluruh data satu halaman berhasil diterapkan
 * (docs/domain-rules.md §8).
 */
@Dao
interface SyncStateDao {

    /**
     * Sisipkan atau perbarui state sinkronisasi.
     *
     * sync_state tidak memiliki tabel anak yang mereferensikannya, sehingga
     * DELETE+INSERT dari REPLACE tidak menimbulkan risiko FK. @Upsert dipilih
     * untuk konsistensi semantik dengan seluruh DAO lain di proyek ini.
     */
    @Upsert
    suspend fun upsert(syncState: SyncStateEntity)

    /** Ambil state sinkronisasi berdasarkan kunci, atau null jika belum ada. */
    @Query("SELECT * FROM sync_state WHERE sync_key = :syncKey")
    suspend fun getByKey(syncKey: String): SyncStateEntity?

    /**
     * Menghapus metadata sinkronisasi tertentu (misal `"CHILDREN"` saat controlled
     * cache cleanup atau tanpa menyentuh `"ADMINISTRATIVE_REGIONS"`).
     */
    @Query("DELETE FROM sync_state WHERE sync_key = :syncKey")
    suspend fun deleteByKey(syncKey: String): Int

    /**
     * Perbarui cursor dan waktu sinkronisasi terakhir yang berhasil.
     * Dipanggil setelah satu halaman pull berhasil diterapkan ke database.
     */
    @Query(
        """
        UPDATE sync_state
        SET pull_cursor = :cursor, last_successful_sync_at = :lastSuccessfulSyncAt
        WHERE sync_key = :syncKey
        """
    )
    suspend fun updateCursor(syncKey: String, cursor: String?, lastSuccessfulSyncAt: String)
}
