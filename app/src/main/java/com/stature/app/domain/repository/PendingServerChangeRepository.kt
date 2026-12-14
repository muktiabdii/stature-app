package com.stature.app.domain.repository

import com.stature.app.domain.model.PendingServerChange
import kotlinx.coroutines.flow.Flow

/**
 * Repository untuk akses data perubahan profil menunggu dari server (PendingServerChange).
 *
 * Menyediakan abstraksi akses data dengan domain model sebagai tipe data.
 * Implementasi menggunakan DAO dan mapper di data layer.
 *
 * PendingServerChange mewakili perubahan profil yang diterima dari server
 * tetapi belum dapat diterapkan karena profil lokal masih PENDING, SYNCING,
 * atau FAILED (docs/domain-rules.md §8).
 *
 * Satu baris per child_id; selalu merupakan versi terbaru dari server.
 */
interface PendingServerChangeRepository {

    /**
     * Simpan atau perbarui perubahan profil menunggu dari server.
     *
     * Digunakan saat pull data dari server dan profil lokal belum SYNCED.
     * Jika sudah ada baris untuk child_id ini, timpa dengan data terbaru.
     */
    suspend fun upsertPendingChange(
        childId: String,
        name: String,
        dateOfBirth: String,
        gender: String,
        address: String,
        recordStatus: String,
        serverUpdatedAt: String,
        receivedAt: String,
    )

    /**
     * Ambil perubahan menunggu untuk satu profil, atau null jika tidak ada.
     */
    suspend fun getPendingChangeByChildId(childId: String): PendingServerChange?

    /**
     * Observasi reaktif perubahan menunggu untuk satu profil.
     * Emit null jika tidak ada.
     */
    fun observePendingChangeByChildId(childId: String): Flow<PendingServerChange?>

    /**
     * Ambil semua perubahan menunggu yang tersimpan.
     * Diurutkan berdasarkan receivedAt (terbaru pertama).
     */
    suspend fun getAllPendingChanges(): List<PendingServerChange>

    /**
     * Observasi reaktif semua perubahan menunggu.
     * Diurutkan berdasarkan receivedAt (terbaru pertama).
     */
    fun observeAllPendingChanges(): Flow<List<PendingServerChange>>

    /**
     * Hapus perubahan menunggu untuk satu profil.
     *
     * Dipanggil setelah profil lokal menjadi SYNCED dan hanya record_status
     * yang diambil dari baris ini kemudian diterapkan ke profil lokal
     * (docs/domain-rules.md §8).
     */
    suspend fun deletePendingChangeByChildId(childId: String)

    /**
     * Hapus semua perubahan menunggu (untuk debugging/reset).
     */
    suspend fun deleteAllPendingChanges()

    /**
     * Jumlah total perubahan menunggu yang tersimpan.
     */
    suspend fun countPendingChanges(): Int
}

