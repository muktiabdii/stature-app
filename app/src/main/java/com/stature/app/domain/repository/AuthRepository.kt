package com.stature.app.domain.repository

import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.model.AuthResult
import com.stature.app.domain.model.LoginError

/**
 * Kontrak repository untuk operasi autentikasi.
 *
 * Domain layer mendefinisikan interface ini; implementasi ada di data layer
 * ([com.stature.app.data.repository.AuthRepositoryImpl]).
 */
interface AuthRepository {

    /**
     * Melakukan login dengan [email] dan [password].
     *
     * Jika berhasil:
     * - Token dan expires_at disimpan ke secure storage.
     * - Data pengguna (user_id, work_region_code, last_login_at) disimpan ke Room.
     * - Mengembalikan [AppResult.Success] berisi [AuthResult].
     *
     * Jika gagal, mengembalikan [AppResult.Failure] berisi [LoginError] tanpa
     * menyimpan apapun ke storage.
     *
     * Password tidak disimpan secara persisten dalam kondisi apapun.
     */
    suspend fun login(email: String, password: String): AppResult<AuthResult, LoginError>

    /**
     * Menghapus sesi lokal (token aman, `local_user`, dan background sync).
     *
     * Data profil anak dan riwayat skrining lokal tetap tersimpan (docs/domain-rules.md §1).
     */
    suspend fun logout()
}
