package com.stature.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.stature.app.data.local.entity.ChildEntity
import com.stature.app.data.local.entity.SyncStatus
import kotlinx.coroutines.flow.Flow

/**
 * DAO untuk tabel children.
 *
 * Profil tidak memiliki hapus fisik; gunakan record_status = INACTIVE.
 * Kolom sinkronisasi (sync_status, sync_attempt_count, last_sync_error,
 * synced_at, pending_change_id) diperbarui secara terpisah dari data profil
 * untuk meminimalkan konflik dan menjaga atomisitas per operasi.
 *
 * Setiap operasi tulis yang mengubah data profil wajib dilakukan dalam satu
 * transaksi yang juga memperbarui sync_status = PENDING dan pending_change_id baru
 * (docs/domain-rules.md §2). Transaksi tersebut berada di repository layer,
 * bukan di DAO ini.
 */
@Dao
interface ChildDao {

    /**
     * Sisipkan profil baru.
     * ABORT digunakan agar duplicate child_id gagal secara eksplisit.
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(child: ChildEntity)

    /**
     * Sisipkan atau perbarui profil — digunakan saat menerapkan data dari server (pull).
     *
     * Menggunakan @Upsert (Room 2.5+) yang menyelesaikan konflik primary key melalui
     * UPDATE, bukan DELETE + INSERT. Ini mencegah ON DELETE RESTRICT pada tabel anak
     * (screenings, pending_server_changes) terpicu secara tidak sengaja ketika baris
     * yang sama sudah ada.
     *
     * Caller wajib memastikan hanya profil dengan sync_status SYNCED yang dapat ditimpa
     * (docs/domain-rules.md §8).
     */
    @Upsert
    suspend fun upsert(child: ChildEntity)

    /**
     * Perbarui seluruh baris profil. Mengembalikan jumlah baris yang terpengaruh (harus 1).
     */
    @Update
    suspend fun update(child: ChildEntity): Int

    /**
     * Baca profil, terapkan perubahan data profil dan kolom sinkronisasi,
     * lalu simpan — semua dalam satu transaksi Room.
     *
     * Digunakan oleh editChild() di repository untuk memenuhi aturan
     * "dalam satu transaksi" (docs/domain-rules.md §2).
     *
     * Hanya field yang diizinkan diedit yang diubah:
     *   name, date_of_birth, gender, address,
     *   updated_by_user_id, updated_at, sync_status, pending_change_id.
     * Semua field lain (record_status, created_at, assigned_region_code, dll.)
     * diambil dari baris yang sudah ada dan tidak disentuh.
     *
     * Mengembalikan true jika profil ditemukan dan diperbarui, false jika tidak ditemukan.
     */
    @Transaction
    suspend fun updateChildWithSync(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: com.stature.app.data.local.entity.GenderEntity,
        address: String,
        updatedByUserId: String,
        updatedAt: String,
        pendingChangeId: String,
    ): Boolean {
        val existing = getById(childId) ?: return false
        val updated = existing.copy(
            name = name,
            dateOfBirth = dateOfBirth,
            gender = gender,
            address = address,
            updatedByUserId = updatedByUserId,
            updatedAt = updatedAt,
            syncStatus = SyncStatus.PENDING,
            pendingChangeId = pendingChangeId,
        )
        update(updated)
        return true
    }

    /** Ambil profil berdasarkan ID, atau null jika tidak ditemukan. */
    @Query("SELECT * FROM children WHERE child_id = :childId")
    suspend fun getById(childId: String): ChildEntity?

    /** Observasi reaktif satu profil. Emit null jika profil tidak ditemukan. */
    @Query("SELECT * FROM children WHERE child_id = :childId")
    fun observeById(childId: String): Flow<ChildEntity?>

    /**
     * Observasi reaktif semua profil ACTIVE, diurutkan berdasarkan nama.
     * Digunakan di layar daftar anak.
     */
    @Query(
        """
        SELECT * FROM children
        WHERE record_status = 'ACTIVE'
        ORDER BY name ASC
        """
    )
    fun observeActiveChildren(): Flow<List<ChildEntity>>

    /**
     * Observasi reaktif semua profil (ACTIVE dan INACTIVE), diurutkan berdasarkan nama.
     */
    @Query(
        """
        SELECT * FROM children
        ORDER BY name ASC
        """
    )
    fun observeAllChildren(): Flow<List<ChildEntity>>

    /**
     * Ambil semua profil yang menunggu sinkronisasi (PENDING), dibatasi jumlahnya
     * untuk memenuhi batas batch push (maks 50 per permintaan, docs/api-contract.md).
     */
    @Query(
        """
        SELECT * FROM children
        WHERE sync_status = 'PENDING'
        ORDER BY updated_at ASC
        LIMIT :limit
        """
    )
    suspend fun getPendingSync(limit: Int = 50): List<ChildEntity>

    /**
     * Ambil semua profil yang sedang dalam status SYNCING.
     * Digunakan saat startup untuk mereset status yang tertinggal ke PENDING
     * (docs/domain-rules.md §6).
     */
    @Query("SELECT * FROM children WHERE sync_status = 'SYNCING'")
    suspend fun getSyncing(): List<ChildEntity>

    // --- Pembaruan kolom sinkronisasi (targeted updates) ---

    /** Perbarui status sinkronisasi, server_version, dan waktu tersinkronisasi. */
    @Query(
        """
        UPDATE children
        SET sync_status = :syncStatus, synced_at = :syncedAt,
            server_version = :serverVersion,
            last_sync_error = NULL, pending_change_id = NULL
        WHERE child_id = :childId
        """
    )
    suspend fun markSynced(
        childId: String,
        syncStatus: SyncStatus,
        syncedAt: String,
        serverVersion: Long,
    )

    /**
     * Tandai profil sebagai SYNCED hanya jika masih berstatus SYNCING dengan
     * `pending_change_id` yang sama dengan perubahan yang dikirim (OF-16).
     * Mengembalikan jumlah baris yang berubah (0 = stale/no-op).
     */
    @Query(
        """
        UPDATE children
        SET sync_status = :syncStatus, synced_at = :syncedAt,
            server_version = :serverVersion,
            last_sync_error = NULL, pending_change_id = NULL
        WHERE child_id = :childId
          AND sync_status = 'SYNCING'
          AND pending_change_id = :expectedChangeId
        """
    )
    suspend fun markSyncedIfMatching(
        childId: String,
        expectedChangeId: String,
        syncStatus: SyncStatus,
        syncedAt: String,
        serverVersion: Long,
    ): Int

    /**
     * Tandai profil sebagai konflik (CONFLICT).
     * Data lokal dan pending_change_id tetap dipertahankan.
     */
    @Query(
        """
        UPDATE children
        SET sync_status = 'CONFLICT', last_sync_error = :errorCode
        WHERE child_id = :childId
        """
    )
    suspend fun markChildConflict(childId: String, errorCode: String)

    /**
     * Tandai profil sebagai konflik hanya jika masih berstatus SYNCING dengan
     * `pending_change_id` yang sama (OF-16). Mengembalikan jumlah baris berubah.
     */
    @Query(
        """
        UPDATE children
        SET sync_status = 'CONFLICT', last_sync_error = :errorCode
        WHERE child_id = :childId
          AND sync_status = 'SYNCING'
          AND pending_change_id = :expectedChangeId
        """
    )
    suspend fun markChildConflictIfMatching(
        childId: String,
        expectedChangeId: String,
        errorCode: String,
    ): Int

    /**
     * Tandai profil sebagai gagal sinkronisasi.
     * sync_attempt_count bertambah satu dan error code disimpan.
     */
    @Query(
        """
        UPDATE children
        SET sync_status = :syncStatus, last_sync_error = :errorCode,
            sync_attempt_count = sync_attempt_count + 1
        WHERE child_id = :childId
        """
    )
    suspend fun markSyncFailed(childId: String, syncStatus: SyncStatus, errorCode: String)

    /**
     * Tandai profil sebagai gagal sinkronisasi hanya jika masih berstatus SYNCING dengan
     * `pending_change_id` yang sama (OF-16). Mengembalikan jumlah baris berubah.
     */
    @Query(
        """
        UPDATE children
        SET sync_status = :syncStatus, last_sync_error = :errorCode,
            sync_attempt_count = sync_attempt_count + 1
        WHERE child_id = :childId
          AND sync_status = 'SYNCING'
          AND pending_change_id = :expectedChangeId
        """
    )
    suspend fun markSyncFailedIfMatching(
        childId: String,
        expectedChangeId: String,
        syncStatus: SyncStatus,
        errorCode: String,
    ): Int

    /**
     * Reset semua profil SYNCING ke PENDING.
     * Dipanggil saat aplikasi atau SyncWorker dimulai ulang
     * (docs/domain-rules.md §6).
     */
    @Query(
        """
        UPDATE children
        SET sync_status = 'PENDING'
        WHERE sync_status = 'SYNCING'
        """
    )
    suspend fun resetStuckSyncing()

    /**
     * Perbarui sync_attempt_count dan sync_status ke PENDING setelah reset manual.
     * Digunakan saat Nakes meminta sinkronisasi ulang data yang FAILED karena
     * retry habis (docs/domain-rules.md §6).
     */
    @Query(
        """
        UPDATE children
        SET sync_status = 'PENDING', sync_attempt_count = 0, last_sync_error = NULL
        WHERE child_id = :childId AND sync_status = 'FAILED'
        """
    )
    suspend fun resetFailedForRetry(childId: String)

    /**
     * Perbarui record_status dari data pull server setelah profil lokal menjadi SYNCED.
     * Hanya record_status yang diperbarui; kolom lain tidak disentuh
     * (docs/domain-rules.md §8).
     */
    @Query(
        """
        UPDATE children
        SET record_status = :recordStatus
        WHERE child_id = :childId
        """
    )
    suspend fun updateRecordStatus(childId: String, recordStatus: String)

    /**
     * Perbarui pending_change_id setelah profil diedit.
     * Dipanggil dalam satu transaksi bersama update data profil di repository.
     */
    @Query(
        """
        UPDATE children
        SET pending_change_id = :pendingChangeId, sync_status = 'PENDING',
            updated_at = :updatedAt, updated_by_user_id = :updatedByUserId
        WHERE child_id = :childId
        """
    )
    suspend fun markPendingChange(
        childId: String,
        pendingChangeId: String,
        updatedAt: String,
        updatedByUserId: String,
    )

    /** Jumlah total profil yang tersimpan. */
    @Query("SELECT COUNT(*) FROM children")
    suspend fun count(): Int

    /** Jumlah profil yang belum berstatus SYNCED (PENDING, SYNCING, FAILED, CONFLICT). */
    @Query("SELECT COUNT(*) FROM children WHERE sync_status != 'SYNCED'")
    suspend fun countUnsynced(): Int

    /**
     * Menghapus seluruh profil anak saat controlled local cache cleanup (Checkpoint 7.2C).
     * Wajib dipanggil SETELAH `screenings` dan `pending_server_changes` dihapus dan
     * hanya setelah verifikasi tidak ada data unsynced/konflik.
     */
    @Query("DELETE FROM children")
    suspend fun deleteAll(): Int

    /**
     * Ubah status sekumpulan profil dari PENDING menjadi SYNCING secara atomik.
     * Hanya profil yang masih berstatus PENDING yang diperbarui.
     */
    @Query(
        """
        UPDATE children
        SET sync_status = 'SYNCING'
        WHERE child_id IN (:childIds) AND sync_status = 'PENDING'
        """
    )
    suspend fun markBatchSyncing(childIds: List<String>)

    /**
     * Klaim satu profil menjadi SYNCING hanya jika masih PENDING dengan `pending_change_id`
     * yang diharapkan. Mengembalikan jumlah baris berubah (0 = sudah diubah/diklaim).
     */
    @Query(
        """
        UPDATE children
        SET sync_status = 'SYNCING'
        WHERE child_id = :childId
          AND sync_status = 'PENDING'
          AND pending_change_id = :expectedChangeId
        """
    )
    suspend fun markSyncingIfMatching(childId: String, expectedChangeId: String): Int

    /**
     * Kembalikan status sekumpulan profil dari SYNCING menjadi PENDING
     * (tanpa menambah sync_attempt_count). Digunakan untuk penanganan error 401/403.
     */
    @Query(
        """
        UPDATE children
        SET sync_status = 'PENDING'
        WHERE child_id IN (:childIds) AND sync_status = 'SYNCING'
        """
    )
    suspend fun revertSyncingToPending(childIds: List<String>)

    /**
     * Kembalikan satu profil dari SYNCING ke PENDING hanya jika masih memiliki
     * `pending_change_id` yang sama (OF-16). Tidak mengubah `sync_attempt_count`.
     */
    @Query(
        """
        UPDATE children
        SET sync_status = 'PENDING'
        WHERE child_id = :childId
          AND sync_status = 'SYNCING'
          AND pending_change_id = :expectedChangeId
        """
    )
    suspend fun revertSyncingToPendingIfMatching(childId: String, expectedChangeId: String): Int

    /**
     * Tangani kegagalan sementara pada satu profil (jaringan, 5xx, SERVER_ERROR).
     *
     * Menambah sync_attempt_count + 1. Jika attempt_count baru >= 5, set status ke FAILED
     * dengan last_sync_error = 'RETRY_EXHAUSTED'. Jika < 5, kembalikan status ke PENDING.
     */
    @Query(
        """
        UPDATE children
        SET
            sync_attempt_count = sync_attempt_count + 1,
            sync_status = CASE WHEN (sync_attempt_count + 1) >= 5 THEN 'FAILED' ELSE 'PENDING' END,
            last_sync_error = CASE WHEN (sync_attempt_count + 1) >= 5 THEN 'RETRY_EXHAUSTED' ELSE last_sync_error END
        WHERE child_id = :childId
        """
    )
    suspend fun handleTemporaryFailure(childId: String)

    /**
     * Tangani kegagalan sementara hanya jika masih berstatus SYNCING dengan
     * `pending_change_id` yang sama (OF-16). Mengembalikan jumlah baris berubah.
     */
    @Query(
        """
        UPDATE children
        SET
            sync_attempt_count = sync_attempt_count + 1,
            sync_status = CASE WHEN (sync_attempt_count + 1) >= 5 THEN 'FAILED' ELSE 'PENDING' END,
            last_sync_error = CASE WHEN (sync_attempt_count + 1) >= 5 THEN 'RETRY_EXHAUSTED' ELSE last_sync_error END
        WHERE child_id = :childId
          AND sync_status = 'SYNCING'
          AND pending_change_id = :expectedChangeId
        """
    )
    suspend fun handleTemporaryFailureIfMatching(childId: String, expectedChangeId: String): Int
}
