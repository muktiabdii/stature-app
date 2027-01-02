package com.stature.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.stature.app.data.local.entity.ScreeningEntity
import com.stature.app.data.local.entity.ScreeningWithChildEntity
import com.stature.app.data.local.entity.SyncStatus
import kotlinx.coroutines.flow.Flow

/**
 * DAO untuk tabel screenings.
 *
 * Skrining bersifat immutable setelah tersimpan. Satu-satunya operasi tulis
 * yang diizinkan setelah insert adalah pembaruan kolom sinkronisasi:
 * sync_status, sync_attempt_count, last_sync_error, dan synced_at.
 *
 * Riwayat skrining tidak ditarik dari server; hanya push yang dilakukan
 * (docs/domain-rules.md §8).
 */
@Dao
interface ScreeningDao {

    /**
     * Sisipkan skrining baru.
     * ABORT digunakan agar duplicate screening_id gagal secara eksplisit —
     * screening_id adalah UUID yang dibuat di perangkat dan bersifat permanen.
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(screening: ScreeningEntity)

    /** Ambil skrining berdasarkan ID, atau null jika tidak ditemukan. */
    @Query("SELECT * FROM screenings WHERE screening_id = :screeningId")
    suspend fun getById(screeningId: String): ScreeningEntity?

    /**
     * Observasi reaktif semua skrining milik satu anak, diurutkan dari terbaru.
     * Digunakan di layar riwayat skrining.
     */
    @Query(
        """
        SELECT * FROM screenings
        WHERE child_id = :childId
        ORDER BY screened_at DESC
        """
    )
    fun observeByChildId(childId: String): Flow<List<ScreeningEntity>>

    /**
     * Ambil skrining terbaru milik satu anak.
     * Digunakan untuk menampilkan status terakhir di layar detail profil.
     */
    @Query(
        """
        SELECT * FROM screenings
        WHERE child_id = :childId
        ORDER BY screened_at DESC
        LIMIT 1
        """
    )
    suspend fun getLatestByChildId(childId: String): ScreeningEntity?

    /**
     * Ambil semua skrining yang menunggu sinkronisasi (PENDING), dibatasi jumlahnya
     * untuk memenuhi batas batch push (maks 100 per permintaan, docs/api-contract.md).
     */
    @Query(
        """
        SELECT * FROM screenings
        WHERE sync_status = 'PENDING'
        ORDER BY created_at ASC
        LIMIT :limit
        """
    )
    suspend fun getPendingSync(limit: Int = 100): List<ScreeningEntity>

    /**
     * Ambil semua skrining yang sedang dalam status SYNCING.
     * Digunakan saat startup untuk mereset status yang tertinggal ke PENDING
     * (docs/domain-rules.md §6).
     */
    @Query("SELECT * FROM screenings WHERE sync_status = 'SYNCING'")
    suspend fun getSyncing(): List<ScreeningEntity>

    // --- Pembaruan kolom sinkronisasi (targeted updates) ---

    /** Tandai skrining sebagai berhasil disinkronisasi. */
    @Query(
        """
        UPDATE screenings
        SET sync_status = :syncStatus, synced_at = :syncedAt, last_sync_error = NULL
        WHERE screening_id = :screeningId
        """
    )
    suspend fun markSynced(screeningId: String, syncStatus: SyncStatus, syncedAt: String)

    /**
     * Tandai skrining sebagai SYNCED hanya jika masih berstatus SYNCING (OF-16).
     * Mengembalikan jumlah baris berubah (0 = stale/no-op).
     */
    @Query(
        """
        UPDATE screenings
        SET sync_status = :syncStatus, synced_at = :syncedAt, last_sync_error = NULL
        WHERE screening_id = :screeningId AND sync_status = 'SYNCING'
        """
    )
    suspend fun markSyncedIfSyncing(screeningId: String, syncStatus: SyncStatus, syncedAt: String): Int

    /**
     * Tandai skrining sebagai gagal sinkronisasi.
     * sync_attempt_count bertambah satu dan error code disimpan.
     */
    @Query(
        """
        UPDATE screenings
        SET sync_status = :syncStatus, last_sync_error = :errorCode,
            sync_attempt_count = sync_attempt_count + 1
        WHERE screening_id = :screeningId
        """
    )
    suspend fun markSyncFailed(screeningId: String, syncStatus: SyncStatus, errorCode: String)

    /**
     * Tandai skrining sebagai gagal hanya jika masih berstatus SYNCING (OF-16).
     */
    @Query(
        """
        UPDATE screenings
        SET sync_status = :syncStatus, last_sync_error = :errorCode,
            sync_attempt_count = sync_attempt_count + 1
        WHERE screening_id = :screeningId AND sync_status = 'SYNCING'
        """
    )
    suspend fun markSyncFailedIfSyncing(screeningId: String, syncStatus: SyncStatus, errorCode: String): Int

    /**
     * Reset semua skrining SYNCING ke PENDING.
     * Dipanggil saat aplikasi atau SyncWorker dimulai ulang
     * (docs/domain-rules.md §6).
     */
    @Query(
        """
        UPDATE screenings
        SET sync_status = 'PENDING'
        WHERE sync_status = 'SYNCING'
        """
    )
    suspend fun resetStuckSyncing()

    /**
     * Reset semua skrining FAILED untuk retry manual.
     * Set sync_status = PENDING, sync_attempt_count = 0.
     * Hanya untuk skrining yang status-nya FAILED.
     */
    @Query(
        """
        UPDATE screenings
        SET sync_status = 'PENDING', sync_attempt_count = 0, last_sync_error = NULL
        WHERE screening_id = :screeningId AND sync_status = 'FAILED'
        """
    )
    suspend fun resetFailedForRetry(screeningId: String)

    /** Jumlah total skrining yang tersimpan. */
    @Query("SELECT COUNT(*) FROM screenings")
    suspend fun count(): Int

    /** Jumlah skrining yang belum berstatus SYNCED (PENDING, SYNCING, FAILED). */
    @Query("SELECT COUNT(*) FROM screenings WHERE sync_status != 'SYNCED'")
    suspend fun countUnsynced(): Int

    /**
     * Menghapus seluruh riwayat skrining lokal saat controlled local cache cleanup
     * (Checkpoint 7.2C). Wajib dipanggil SEBELUM `children` dihapus (FK RESTRICT).
     */
    @Query("DELETE FROM screenings")
    suspend fun deleteAll(): Int

    /** Jumlah total skrining yang tersimpan untuk satu anak. */
    @Query("SELECT COUNT(*) FROM screenings WHERE child_id = :childId")
    suspend fun countByChildId(childId: String): Int

    /**
     * Observasi reaktif semua skrining untuk semua anak (ACTIVE maupun INACTIVE).
     * Query ini menggabungkan children dengan screenings miliknya untuk mengambil nama anak.
     * Diurutkan berdasarkan screened_at (terbaru pertama).
     */
    @Query(
        """
        SELECT s.*, c.name AS child_name FROM screenings s
        INNER JOIN children c ON s.child_id = c.child_id
        ORDER BY s.screened_at DESC
        """
    )
    fun observeAllActiveScreenings(): Flow<List<ScreeningWithChildEntity>>

    /**
     * Ubah status sekumpulan skrining dari PENDING menjadi SYNCING secara atomik.
     * Hanya skrining yang masih berstatus PENDING yang diperbarui.
     */
    @Query(
        """
        UPDATE screenings
        SET sync_status = 'SYNCING'
        WHERE screening_id IN (:screeningIds) AND sync_status = 'PENDING'
        """
    )
    suspend fun markBatchSyncing(screeningIds: List<String>)

    /**
     * Klaim satu skrining menjadi SYNCING hanya jika masih PENDING (OF-16).
     */
    @Query(
        """
        UPDATE screenings
        SET sync_status = 'SYNCING'
        WHERE screening_id = :screeningId AND sync_status = 'PENDING'
        """
    )
    suspend fun markSyncingIfPending(screeningId: String): Int

    /**
     * Kembalikan status sekumpulan skrining dari SYNCING menjadi PENDING
     * (tanpa menambah sync_attempt_count). Digunakan untuk penanganan error 401/403.
     */
    @Query(
        """
        UPDATE screenings
        SET sync_status = 'PENDING'
        WHERE screening_id IN (:screeningIds) AND sync_status = 'SYNCING'
        """
    )
    suspend fun revertSyncingToPending(screeningIds: List<String>)

    /**
     * Kembalikan satu skrining dari SYNCING ke PENDING (tanpa menambah sync_attempt_count).
     */
    @Query(
        """
        UPDATE screenings
        SET sync_status = 'PENDING'
        WHERE screening_id = :screeningId AND sync_status = 'SYNCING'
        """
    )
    suspend fun revertSyncingToPendingIfSyncing(screeningId: String): Int

    /**
     * Tangani kegagalan sementara pada satu skrining (jaringan, 5xx, SERVER_ERROR).
     *
     * Menambah sync_attempt_count + 1. Jika attempt_count baru >= 5, set status ke FAILED
     * dengan last_sync_error = 'RETRY_EXHAUSTED'. Jika < 5, kembalikan status ke PENDING.
     */
    @Query(
        """
        UPDATE screenings
        SET
            sync_attempt_count = sync_attempt_count + 1,
            sync_status = CASE WHEN (sync_attempt_count + 1) >= 5 THEN 'FAILED' ELSE 'PENDING' END,
            last_sync_error = CASE WHEN (sync_attempt_count + 1) >= 5 THEN 'RETRY_EXHAUSTED' ELSE last_sync_error END
        WHERE screening_id = :screeningId
        """
    )
    suspend fun handleTemporaryFailure(screeningId: String)

    /**
     * Tangani kegagalan sementara pada satu skrining hanya jika masih berstatus SYNCING (OF-16).
     */
    @Query(
        """
        UPDATE screenings
        SET
            sync_attempt_count = sync_attempt_count + 1,
            sync_status = CASE WHEN (sync_attempt_count + 1) >= 5 THEN 'FAILED' ELSE 'PENDING' END,
            last_sync_error = CASE WHEN (sync_attempt_count + 1) >= 5 THEN 'RETRY_EXHAUSTED' ELSE last_sync_error END
        WHERE screening_id = :screeningId AND sync_status = 'SYNCING'
        """
    )
    suspend fun handleTemporaryFailureIfSyncing(screeningId: String): Int
}
