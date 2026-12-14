package com.stature.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.stature.app.data.local.entity.PendingServerChangeEntity

/**
 * DAO untuk tabel pending_server_changes.
 *
 * Tabel ini menyimpan versi profil dari server yang belum dapat diterapkan
 * karena data lokal sedang PENDING, SYNCING, atau FAILED.
 *
 * Satu baris per child_id; baris lama selalu digantikan oleh versi terbaru
 * dari server (upsert). Setelah profil lokal menjadi SYNCED, hanya record_status
 * yang diambil dari sini, lalu baris dihapus (docs/domain-rules.md §8).
 */
@Dao
interface PendingServerChangeDao {

    /**
     * Simpan atau perbarui perubahan server yang tertunda.
     *
     * pending_server_changes adalah leaf node — tidak ada tabel lain yang
     * mereferensikannya sebagai parent — sehingga DELETE+INSERT dari REPLACE
     * tidak menimbulkan risiko FK. @Upsert dipilih untuk konsistensi semantik
     * dan memastikan hanya versi terbaru yang tersimpan (satu baris per profil).
     */
    @Upsert
    suspend fun upsert(change: PendingServerChangeEntity)

    /** Ambil perubahan server yang tertunda untuk satu profil, atau null jika tidak ada. */
    @Query("SELECT * FROM pending_server_changes WHERE child_id = :childId")
    suspend fun getByChildId(childId: String): PendingServerChangeEntity?

    /**
     * Hapus perubahan server yang tertunda setelah diterapkan ke profil lokal.
     * Dipanggil setelah profil lokal berhasil disinkronisasi dan record_status
     * telah diterapkan (docs/domain-rules.md §8).
     */
    @Query("DELETE FROM pending_server_changes WHERE child_id = :childId")
    suspend fun deleteByChildId(childId: String)

    /**
     * Hapus semua perubahan server yang tertunda.
     */
    @Query("DELETE FROM pending_server_changes")
    suspend fun deleteAll()

    /**
     * Ambil semua perubahan server yang tertunda.
     */
    @Query("SELECT * FROM pending_server_changes ORDER BY received_at DESC")
    suspend fun getAll(): List<PendingServerChangeEntity>

    /**
     * Observasi reaktif semua perubahan server yang tertunda.
     */
    @Query("SELECT * FROM pending_server_changes ORDER BY received_at DESC")
    fun observeAll(): kotlinx.coroutines.flow.Flow<List<PendingServerChangeEntity>>

    /**
     * Observasi reaktif perubahan server yang tertunda untuk satu profil.
     */
    @Query("SELECT * FROM pending_server_changes WHERE child_id = :childId")
    fun observeByChildId(childId: String): kotlinx.coroutines.flow.Flow<PendingServerChangeEntity?>

    /**
     * Jumlah total perubahan server yang tertunda.
     */
    @Query("SELECT COUNT(*) FROM pending_server_changes")
    suspend fun count(): Int
}
