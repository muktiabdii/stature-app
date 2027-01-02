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
     * Mengonfirmasi pergantian akun secara eksplisit untuk [confirmationId] yang valid di memori.
     *
     * Memvalidasi ulang `session_generation`, ownership, status transisi, dan keberadaan data
     * unsynced/konflik tepat sebelum menjalankan controlled local cache cleanup atomik dan
     * mengaktifkan sesi akun baru.
     */
    suspend fun confirmAccountSwitch(confirmationId: String): AppResult<AuthResult, LoginError>

    /**
     * Membatalkan konteks konfirmasi pergantian akun in-memory tanpa mengubah data,
     * ownership, maupun metadata lama.
     */
    fun cancelAccountSwitch(confirmationId: String)

    /**
     * Mengonfirmasi perubahan wilayah kerja pada akun yang sama setelah validasi ulang
     * ownership, generasi, wilayah tujuan, dan ketiadaan data unsynced/konflik.
     */
    suspend fun confirmWorkRegionChange(confirmationId: String): AppResult<AuthResult, LoginError>

    /**
     * Membatalkan konteks konfirmasi perubahan wilayah kerja in-memory tanpa mengubah
     * data lokal maupun metadata lama.
     */
    fun cancelWorkRegionChange(confirmationId: String)

    /**
     * Memulai invalidasi sesi lokal secara durable dan menghapus kredensial sesi
     * (marker transisi, pembatalan background sync, `local_user`, token, dan `expires_at`).
     *
     * Kontrak urutan & keamanan (Checkpoint 7.2B / 7.2B.1):
     * 1. Menserialisasi seluruh transisi melalui `transitionMutex` dan `SessionCommitBarrier`.
     * 2. Mengamankan durable data ownership (`data_owner_state`, `last_data_owner_user_id`)
     *    sebelum `local_user` dihapus.
     * 3. Menandai `LOGOUT_IN_PROGRESS` dan menaikkan `session_generation` secara sinkron.
     * 4. Membatalkan seluruh background sync (di luar `SessionCommitBarrier`) sebelum menghapus `local_user`.
     * 5. Menghapus baris `local_user` dari Room.
     * 6. Menghapus token, `expires_at`, dan `session_user_id` secara sinkron (tanpa menghapus ownership).
     * 7. Mengembalikan marker transisi ke `IDLE` secara sinkron.
     *
     * Bersifat idempoten dan tetap berjalan saat offline. Jika langkah gagal atau dibatalkan,
     * marker `LOGOUT_IN_PROGRESS` tetap persisten sehingga sesi fail-closed sampai pemulihan selesai.
     *
     * Data profil anak, riwayat skrining, antrean sinkronisasi, snapshot konflik, dan
     * data wilayah administratif tetap tersimpan (docs/domain-rules.md §1).
     */
    suspend fun logout()

    /**
     * Memulihkan transisi login/logout yang belum selesai atau kredensial korup dari sesi sebelumnya.
     *
     * Mengembalikan `true` jika pemulihan dijalankan, atau `false` jika tidak ada pemulihan tertunda.
     */
    suspend fun recoverPendingLogoutIfNeeded(): Boolean
}
