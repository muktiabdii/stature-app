package com.stature.app.domain.repository

import com.stature.app.domain.model.LocalUser
import kotlinx.coroutines.flow.Flow

/**
 * Repository untuk akses data pengguna lokal (LocalUser).
 *
 * Menyediakan abstraksi akses data dengan domain model sebagai tipe data.
 * Implementasi menggunakan DAO dan mapper di data layer.
 *
 * Hanya satu pengguna (Nakes) aktif per perangkat pada satu waktu.
 * Token dan expires_at disimpan di penyimpanan aman (Android Keystore),
 * bukan di Room.
 */
interface LocalUserRepository {

    /**
     * Simpan atau perbarui data pengguna lokal setelah login berhasil.
     *
     * Mengisi:
     * - user_id = ID dari respons login
     * - work_region_code = kode VILLAGE dari respons login
     * - last_login_at = sekarang
     * - name = nama Nakes dari respons login (opsional)
     * - email = email Nakes dari respons login (opsional)
     */
    suspend fun upsertLocalUser(
        userId: String,
        workRegionCode: String,
        lastLoginAt: String,
        name: String? = null,
        email: String? = null,
    )

    /**
     * Ambil data pengguna lokal yang aktif, atau null jika belum ada atau data tidak konsisten (> 1 baris).
     */
    suspend fun getLocalUser(): LocalUser?

    /**
     * Ambil seluruh baris `local_user` untuk validasi konsistensi singleton tanpa memilih secara arbitrer.
     */
    suspend fun getAllLocalUsers(): List<LocalUser>

    /**
     * Observasi reaktif data pengguna lokal. Emit null jika belum ada.
     */
    fun observeLocalUser(): Flow<LocalUser?>

    /**
     * Perbarui last_login_at untuk pengguna aktif.
     * Dipanggil setiap kali login berhasil.
     */
    suspend fun updateLastLoginAt(lastLoginAt: String)

    /**
     * Hapus data pengguna lokal (logout).
     *
     * Catatan: Data profil dan skrining tetap tersimpan, hanya pengguna
     * yang dihapus (docs/domain-rules.md §1).
     */
    suspend fun deleteLocalUser()

    /**
     * Ambil work_region_code pengguna aktif, atau null jika belum ada.
     * Convenience function untuk operasi assignment region pada profil/skrining.
     */
    suspend fun getWorkRegionCode(): String?

    /**
     * Cek apakah pengguna sudah login (ada data local_user).
     */
    suspend fun isLoggedIn(): Boolean
}

