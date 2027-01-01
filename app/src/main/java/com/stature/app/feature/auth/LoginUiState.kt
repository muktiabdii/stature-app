package com.stature.app.feature.auth

import androidx.annotation.StringRes
import com.stature.app.domain.model.SessionStatus

/**
 * State UI untuk layar login.
 *
 * Menggunakan satu data class dengan field terpisah agar nilai form (email,
 * password) tetap ada selama request berlangsung dan tidak perlu disimpan
 * ulang oleh UI saat state berubah.
 *
 * [sessionCheckResult] diisi setelah [LoginViewModel.checkSession] selesai.
 * null berarti pemeriksaan belum dijalankan. UI menggunakan nilai ini untuk
 * memutuskan apakah perlu menampilkan form login atau melanjutkan ke layar
 * berikutnya.
 *
 * [isLoading] mencakup dua operasi: pemeriksaan sesi dan proses login.
 *
 * [loginError] berisi pesan error yang siap ditampilkan ke pengguna, atau
 * null jika tidak ada error aktif. Error dibersihkan saat pengguna memperbarui
 * input.
 */
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val sessionCheckResult: SessionStatus? = null,
    val loginError: LoginErrorMessage? = null,
    @param:StringRes val emailErrorRes: Int? = null,
    @param:StringRes val passwordErrorRes: Int? = null,
    val loginSuccess: Boolean = false,
)

/**
 * Pesan error login yang aman ditampilkan ke pengguna.
 *
 * Tidak mengekspos detail internal server atau stack trace.
 * Setiap nilai memetakan ke string resource di UI layer.
 */
enum class LoginErrorMessage {
    /** Email atau password salah. */
    INVALID_CREDENTIALS,

    /** Akun tidak memiliki akses ke aplikasi ini (bukan Nakes, atau akun nonaktif). */
    ACCOUNT_NOT_ALLOWED,

    /** Tidak ada koneksi internet. */
    NO_CONNECTIVITY,

    /** Koneksi terlalu lambat atau tidak merespons. */
    TIMEOUT,

    /** Terjadi gangguan di server, coba lagi nanti. */
    SERVER_ERROR,

    /** Error tidak dikenal — coba lagi. */
    UNKNOWN,
}
