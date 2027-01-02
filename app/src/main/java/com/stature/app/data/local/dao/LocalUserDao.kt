package com.stature.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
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
     *
     * @Upsert digunakan untuk konsistensi semantik dengan DAO lain. local_user tidak
     * memiliki tabel anak yang mereferensikannya (tidak ada FK ke local_user), sehingga
     * risiko DELETE+INSERT dari REPLACE secara teknis tidak ada. @Upsert tetap dipilih
     * karena lebih ekspresif dan seragam dengan pola DAO lainnya.
     */
    @Upsert
    suspend fun upsert(user: LocalUserEntity)

    /** Ambil data pengguna yang aktif, atau null jika belum pernah login. */
    @Query("SELECT * FROM local_user LIMIT 1")
    suspend fun getActiveUser(): LocalUserEntity?

    /**
     * Ambil seluruh baris `local_user` untuk validasi singleton dan deteksi
     * anomali legacy multi-row tanpa memilih baris secara arbitrer.
     */
    @Query("SELECT * FROM local_user")
    suspend fun getAll(): List<LocalUserEntity>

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

    /**
     * Observasi reaktif data pengguna lokal. Emit null jika belum ada.
     */
    @Query("SELECT * FROM local_user LIMIT 1")
    fun observeActiveUser(): kotlinx.coroutines.flow.Flow<LocalUserEntity?>

    /**
     * Observasi reaktif seluruh baris `local_user` untuk penegakan singleton fail-closed.
     */
    @Query("SELECT * FROM local_user")
    fun observeAll(): kotlinx.coroutines.flow.Flow<List<LocalUserEntity>>
}
