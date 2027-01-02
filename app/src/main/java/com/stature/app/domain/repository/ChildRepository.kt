package com.stature.app.domain.repository

import com.stature.app.domain.model.Child
import com.stature.app.domain.model.PendingServerChange
import kotlinx.coroutines.flow.Flow

/**
 * Hasil eksplisit operasi penyimpanan snapshot konflik.
 */
enum class SaveConflictResult {
    SUCCESS,
    REJECTED,
    CHILD_NOT_FOUND,
}

/**
 * Hasil eksplisit dari operasi penyelesaian konflik OCC.
 */
sealed class ResolveConflictResult {
    /** Penyelesaian konflik berhasil dieksekusi. */
    object Success : ResolveConflictResult()

    /** Profil anak lokal tidak ditemukan di database. */
    object ChildNotFound : ResolveConflictResult()

    /** Profil anak lokal sedang tidak berstatus CONFLICT. */
    object NotInConflict : ResolveConflictResult()

    /** Snapshot server tidak ditemukan di pending_server_changes. */
    object SnapshotNotFound : ResolveConflictResult()

    /** Snapshot server tidak valid (serverVersion null atau <= 0). */
    data class InvalidSnapshot(val reason: String) : ResolveConflictResult()

    /** Sesi tidak valid atau masa tenggang offline sudah berakhir. */
    object UserNotAuthenticated : ResolveConflictResult()
}

/**
 * Repository untuk akses data profil anak (Child).
 *
 * Menyediakan abstraksi akses data dengan domain model sebagai tipe data.
 * Implementasi menggunakan DAO dan mapper di data layer.
 *
 * Operasi atomik yang mengubah profil dan sinkronisasi (create, edit)
 * dilakukan di repository dan harus meninggalkan sync_status = PENDING
 * serta pending_change_id baru (docs/domain-rules.md §2).
 */
interface ChildRepository {

    /**
     * Buat profil anak baru dengan sync_status = PENDING.
     *
     * Operasi atomik yang mengisi:
     * - childId (UUID)
     * - sync_status = PENDING
     * - pending_change_id = UUID baru
     * - created_at = sekarang
     * - updated_at = sekarang
     * - created_by_user_id = ID pengguna aktif
     * - assigned_region_code = dari work_region_code pengguna aktif
     * - server_version = 0L
     *
     * Caller menyediakan: name, dateOfBirth, gender, address.
     */
    suspend fun createChild(
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        createdByUserId: String,
        assignedRegionCode: String,
    )

    /**
     * Edit profil anak yang sudah ada.
     *
     * Operasi atomik yang memperbarui data profil dan sekaligus:
     * - updated_at = sekarang
     * - updated_by_user_id = ID pengguna aktif
     * - sync_status = PENDING
     * - pending_change_id = UUID baru
     * - server_version dipertahankan sesuai nilai sebelumnya (termasuk null)
     *
     * Hanya field: name, dateOfBirth, gender, address yang dapat diedit.
     * record_status ditentukan server.
     *
     * Jika profil tidak ditemukan: throw exception.
     */
    suspend fun editChild(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        updatedByUserId: String,
    )

    /**
     * Ambil profil berdasarkan ID, atau null jika tidak ditemukan.
     */
    suspend fun getChildById(childId: String): Child?

    /**
     * Observasi reaktif satu profil. Emit null jika profil tidak ditemukan.
     */
    fun observeChildById(childId: String): Flow<Child?>

    /**
     * Observasi reaktif semua profil ACTIVE, diurutkan nama.
     */
    fun observeActiveChildren(): Flow<List<Child>>

    /**
     * Observasi reaktif semua profil (ACTIVE dan INACTIVE), diurutkan nama.
     */
    fun observeAllChildren(): Flow<List<Child>>

    /**
     * Ambil semua profil yang menunggu sinkronisasi (PENDING).
     * Dibatasi jumlahnya untuk batch push (default 50).
     */
    suspend fun getPendingSyncChildren(limit: Int = 50): List<Child>

    /**
     * Ambil semua profil yang sedang SYNCING.
     * Digunakan saat startup untuk reset status tertinggal (docs/domain-rules.md §6).
     */
    suspend fun getSyncingChildren(): List<Child>

    /**
     * Tandai profil sebagai sudah tersinkronisasi.
     *
     * Mengatur:
     * - sync_status = SYNCED
     * - synced_at = timestamp
     * - server_version = versi positif dari server (wajib > 0)
     * - pending_change_id = NULL
     * - last_sync_error = NULL
     */
    suspend fun markChildSynced(
        childId: String,
        syncedAt: String,
        serverVersion: Long,
    )

    /**
     * Tandai profil sebagai konflik (CONFLICT).
     *
     * Mengatur:
     * - sync_status = CONFLICT
     * - last_sync_error = error code
     * - data profil lokal & pending_change_id dipertahankan
     */
    suspend fun markChildConflict(childId: String, errorCode: String)

    /**
     * Simpan snapshot konflik server dan ubah status profil anak menjadi CONFLICT
     * secara atomik dalam satu transaksi Room.
     *
     * Mengembalikan [SaveConflictResult] secara eksplisit:
     * - SUCCESS: Snapshot valid dan berhasil disimpan, profil anak diubah menjadi CONFLICT.
     * - REJECTED: Snapshot ditolak (serverVersion null/<=0 atau lebih tua dari snapshot eksisting).
     * - CHILD_NOT_FOUND: Profil anak lokal tidak ditemukan di database.
     */
    suspend fun saveConflictSnapshotAndMarkConflict(
        snapshot: PendingServerChange,
        errorCode: String,
    ): SaveConflictResult

    /**
     * Selesaikan konflik OCC dengan menerapkan data snapshot dari server (Opsi A).
     *
     * Mengatur:
     * - Data profil lokal diperbarui dengan data server.
     * - sync_status = SYNCED
     * - server_version = snapshot.serverVersion
     * - pending_change_id = NULL
     * - last_sync_error = NULL
     * - Snapshot di pending_server_changes dihapus.
     */
    suspend fun resolveConflictUseServerData(childId: String): ResolveConflictResult

    /**
     * Selesaikan konflik OCC dengan mempertahankan data editan lokal Nakes (Opsi B).
     *
     * Mengatur:
     * - Data profil editan lokal Nakes dipertahankan.
     * - server_version = snapshot.serverVersion (base_version baru untuk push berikutnya)
     * - pending_change_id = UUID baru
     * - sync_status = PENDING
     * - last_sync_error = NULL
     * - Snapshot di pending_server_changes dihapus.
     */
    suspend fun resolveConflictReapplyLocalData(childId: String): ResolveConflictResult

    /**
     * Tandai profil sebagai gagal sinkronisasi.
     *
     * Mengatur:
     * - sync_status = FAILED
     * - last_sync_error = error code
     * - sync_attempt_count += 1
     *
     * Jika attempt >= 5: tetap FAILED, jangan retry otomatis.
     */
    suspend fun markChildSyncFailed(childId: String, errorCode: String)

    /**
     * Reset semua profil SYNCING ke PENDING.
     * Dipanggil saat aplikasi atau sync worker dimulai ulang.
     */
    suspend fun resetStuckSyncingChildren()

    /**
     * Reset profil FAILED untuk retry manual.
     * Set sync_status = PENDING, sync_attempt_count = 0.
     * Hanya untuk profil yang status-nya FAILED.
     */
    suspend fun resetFailedChildForRetry(childId: String)

    /**
     * Perbarui record_status dari server setelah profil lokal menjadi SYNCED.
     *
     * Hanya field record_status yang diupdate;
     * field lain di PendingServerChange tidak diterapkan (docs/domain-rules.md §8).
     */
    suspend fun updateChildRecordStatus(childId: String, recordStatus: String)

    /**
     * Jumlah total profil yang tersimpan.
     */
    suspend fun countChildren(): Int

    /**
     * Ubah status sekumpulan profil dari PENDING menjadi SYNCING secara atomik.
     */
    suspend fun markBatchSyncingChildren(childIds: List<String>)

    /**
     * Kembalikan status sekumpulan profil dari SYNCING menjadi PENDING (tanpa menambah sync_attempt_count).
     */
    suspend fun revertSyncingChildrenToPending(childIds: List<String>)

    /**
     * Tangani kegagalan sementara pada satu profil (jaringan, 5xx, SERVER_ERROR).
     */
    suspend fun handleChildTemporaryFailure(childId: String)

    // ── Conditional operation-identity mutations (Checkpoint 7.2B.1 / OF-16) ────

    suspend fun claimChildForSync(childId: String, expectedChangeId: String): Boolean = false

    suspend fun markChildSyncedIfMatching(
        childId: String,
        expectedChangeId: String,
        syncedAt: String,
        serverVersion: Long,
    ): Boolean = false

    suspend fun markChildSyncFailedIfMatching(
        childId: String,
        expectedChangeId: String,
        errorCode: String,
    ): Boolean = false

    suspend fun saveConflictSnapshotForSyncingChild(
        snapshot: PendingServerChange,
        expectedChangeId: String,
        errorCode: String,
    ): SaveConflictResult = SaveConflictResult.REJECTED

    suspend fun revertSyncingChildToPendingIfMatching(
        childId: String,
        expectedChangeId: String,
    ): Boolean = false

    suspend fun handleChildTemporaryFailureIfMatching(
        childId: String,
        expectedChangeId: String,
    ): Boolean = false
}

