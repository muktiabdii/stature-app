package com.stature.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.stature.app.data.local.entity.LocalUserEntity

/**
 * DAO untuk tabel local_user.
 *
 * Hanya satu baris yang diharapkan aktif pada satu waktu (satu Nakes per perangkat).
 * Token dan expires_at tidak disimpan di sini; keduanya dikelola di penyimpanan aman.
 */
@Dao
interface LocalUserDao {

    /**
     * Simpan atau perbarui data pengguna setelah login berhasil.
     * REPLACE digunakan agar idempoten jika pengguna login ulang dengan akun yang sama.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: LocalUserEntity)

    /** Ambil data pengguna yang aktif, atau null jika belum pernah login. */
    @Query("SELECT * FROM local_user LIMIT 1")
    suspend fun getActiveUser(): LocalUserEntity?

    /**
     * Perbarui waktu login terakhir.
     * Dipanggil setiap login berhasil tanpa harus mengganti seluruh baris.
     */
    @Query("UPDATE local_user SET last_login_at = :lastLoginAt WHERE user_id = :userId")
    suspend fun updateLastLoginAt(userId: String, lastLoginAt: String)

    /**
     * Hapus semua data pengguna lokal.
     * Dipanggil hanya saat pengguna secara eksplisit melakukan logout total
     * dan data lokal perlu dibersihkan.
     * Jangan panggil ini semata-mata karena sesi/token kedaluwarsa
     * (docs/domain-rules.md §1: data lokal tidak dihapus saat sesi berakhir).
     */
    @Query("DELETE FROM local_user")
    suspend fun deleteAll()
}
