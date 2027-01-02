package com.stature.app.domain.repository

import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.Screening
import kotlinx.coroutines.flow.Flow

/**
 * Repository untuk akses data skrining (Screening).
 *
 * Menyediakan abstraksi akses data dengan domain model sebagai tipe data.
 * Implementasi menggunakan DAO dan mapper di data layer.
 *
 * Skrining bersifat immutable setelah dibuat. Hanya kolom sinkronisasi
 * yang dapat diupdate (docs/domain-rules.md §3).
 */
interface ScreeningRepository {

    /**
     * Buat skrining baru dengan sync_status = PENDING.
     *
     * Operasi atomik yang mengisi:
     * - screening_id (UUID)
     * - sync_status = PENDING
     * - created_at = sekarang
     *
     * Caller menyediakan: childId, createdByUserId, ageMonths, gender (snapshot),
     * heightCm, classification, screenedAt, locationSource, latitude/longitude
     * atau manualRegionCode.
     *
     * Validasi kombinasi location_source dilakukan di use case sebelum repository.
     */
    suspend fun createScreening(
        childId: String,
        createdByUserId: String,
        ageMonths: Int,
        gender: String,
        heightCm: Double,
        classification: String,
        screenedAt: String,
        locationSource: String,
        latitude: Double?,
        longitude: Double?,
        manualRegionCode: String?,
    ): Screening

    /**
     * Ambil skrining berdasarkan ID, atau null jika tidak ditemukan.
     */
    suspend fun getScreeningById(screeningId: String): Screening?

    /**
     * Observasi reaktif semua skrining untuk satu profil anak,
     * diurutkan berdasarkan screenedAt (terbaru pertama).
     */
    fun observeScreeningsByChildId(childId: String): Flow<List<Screening>>

    /**
     * Observasi reaktif semua skrining untuk semua anak ACTIVE.
     * Diurutkan berdasarkan screenedAt (terbaru pertama).
     */
    fun observeAllActiveScreenings(): Flow<List<ActiveScreeningItem>>

    /**
     * Ambil semua skrining yang menunggu sinkronisasi (PENDING).
     * Dibatasi jumlahnya untuk batch push (default 100).
     */
    suspend fun getPendingSyncScreenings(limit: Int = 100): List<Screening>

    /**
     * Ambil semua skrining yang sedang SYNCING.
     * Digunakan saat startup untuk reset status tertinggal (docs/domain-rules.md §6).
     */
    suspend fun getSyncingScreenings(): List<Screening>

    /**
     * Tandai skrining sebagai sudah tersinkronisasi.
     *
     * Mengatur:
     * - sync_status = SYNCED
     * - synced_at = timestamp
     * - last_sync_error = NULL
     */
    suspend fun markScreeningSynced(screeningId: String, syncedAt: String)

    /**
     * Tandai skrining sebagai gagal sinkronisasi.
     *
     * Mengatur:
     * - sync_status = FAILED
     * - last_sync_error = error code
     * - sync_attempt_count += 1
     *
     * Jika attempt >= 5: tetap FAILED, jangan retry otomatis.
     * Skrining yang ditolak server permanen tidak bisa diperbaiki.
     */
    suspend fun markScreeningSyncFailed(screeningId: String, errorCode: String)

    /**
     * Reset semua skrining SYNCING ke PENDING.
     * Dipanggil saat aplikasi atau sync worker dimulai ulang.
     */
    suspend fun resetStuckSyncingScreenings()

    /**
     * Reset skrining FAILED untuk retry manual.
     * Set sync_status = PENDING, sync_attempt_count = 0.
     * Hanya untuk skrining yang status-nya FAILED.
     *
     * Catatan: Skrining ditolak karena logic app atau ditolak server permanen
     * tidak bisa diperbaiki. Hanya skrining gagal jaringan yang bisa di-retry.
     */
    suspend fun resetFailedScreeningForRetry(screeningId: String)

    /**
     * Jumlah total skrining yang tersimpan.
     */
    suspend fun countScreenings(): Int

    /**
     * Jumlah skrining untuk satu profil anak.
     */
    suspend fun countScreeningsByChildId(childId: String): Int

    /**
     * Ubah status sekumpulan skrining dari PENDING menjadi SYNCING secara atomik.
     */
    suspend fun markBatchSyncingScreenings(screeningIds: List<String>)

    /**
     * Kembalikan status sekumpulan skrining dari SYNCING menjadi PENDING (tanpa menambah sync_attempt_count).
     */
    suspend fun revertSyncingScreeningsToPending(screeningIds: List<String>)

    /**
     * Tangani kegagalan sementara pada satu skrining (jaringan, 5xx, SERVER_ERROR).
     */
    suspend fun handleScreeningTemporaryFailure(screeningId: String)

    // ── Conditional operation-identity mutations (Checkpoint 7.2B.1 / OF-16) ────

    suspend fun claimScreeningForSync(screeningId: String): Boolean = false

    suspend fun markScreeningSyncedIfSyncing(screeningId: String, syncedAt: String): Boolean = false

    suspend fun markScreeningSyncFailedIfSyncing(screeningId: String, errorCode: String): Boolean = false

    suspend fun revertSyncingScreeningToPendingIfSyncing(screeningId: String): Boolean = false

    suspend fun handleScreeningTemporaryFailureIfSyncing(screeningId: String): Boolean = false
}

