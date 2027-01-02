package com.stature.app.feature.auth

import androidx.annotation.StringRes
import com.stature.app.domain.model.SessionStatus

/**
 * State UI untuk layar login.
 *
 * Menggunakan satu data class dengan field terpisah agar nilai form (email,
 * password) tetap ada selama request berlangsung dan tidak perlu disimpan
 * ulang oleh UI saat state berubah.
 */
data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val isSwitchingAccount: Boolean = false,
    val isChangingWorkRegion: Boolean = false,
    val sessionCheckResult: SessionStatus? = null,
    val loginError: LoginErrorMessage? = null,
    val accountSwitchBlockedUnsyncedCount: Int = 0,
    val accountSwitchBlockedHasUnresolvedConflict: Boolean = false,
    val pendingAccountSwitchConfirmationId: String? = null,
    val pendingWorkRegionChangeConfirmationId: String? = null,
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

    /** Pemulihan keluar akun belum selesai sehingga login baru ditolak sementara. */
    SESSION_RECOVERY_PENDING,

    /** Perangkat masih menyimpan data akun lain; login berbeda diblokir sementara (7.2C). */
    ACCOUNT_SWITCH_BLOCKED,

    /** Wilayah kerja akun berubah tetapi masih ada data/konflik belum selesai (7.2C.1 / OF-19). */
    WORK_REGION_CHANGE_BLOCKED,

    /** Data lokal tidak dapat diverifikasi kepemilikannya; login diblokir (fail-closed). */
    UNVERIFIED_LEGACY_DATA,

    /** Error tidak dikenal — coba lagi. */
    UNKNOWN,
}
