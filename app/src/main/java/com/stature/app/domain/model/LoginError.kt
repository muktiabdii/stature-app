package com.stature.app.domain.model

import com.stature.app.data.remote.api.NetworkError

/**
 * Error yang dapat terjadi saat proses login.
 *
 * Memisahkan kondisi bisnis spesifik login dari [NetworkError] generik,
 * sehingga ViewModel dapat menampilkan pesan yang tepat tanpa bergantung
 * langsung pada tipe jaringan.
 */
sealed class LoginError {

    /** Kredensial salah (HTTP 401 dari endpoint login). */
    data object InvalidCredentials : LoginError()

    /**
     * Akun tidak aktif atau tidak memiliki akses (HTTP 403),
     * atau akun ADMIN yang mencoba masuk ke aplikasi Nakes.
     */
    data object AccountNotAllowed : LoginError()

    /** Tidak ada koneksi jaringan atau host tidak dapat dijangkau. */
    data object NoConnectivity : LoginError()

    /** Koneksi timeout. */
    data object Timeout : LoginError()

    /** Gangguan di sisi server (5xx). */
    data class ServerError(val statusCode: Int) : LoginError()

    /**
     * Error yang tidak terklasifikasi, termasuk kegagalan menyimpan token
     * ke secure storage setelah login berhasil di sisi jaringan.
     */
    data class Unknown(val cause: Throwable? = null) : LoginError()
}

/**
 * Mengonversi [NetworkError] ke [LoginError] dengan konteks login.
 *
 * HTTP 401 pada endpoint login selalu berarti kredensial salah, bukan
 * token kedaluwarsa (tidak ada token saat login).
 */
fun NetworkError.toLoginError(): LoginError = when (this) {
    is NetworkError.Unauthorized -> LoginError.InvalidCredentials
    is NetworkError.Forbidden -> LoginError.AccountNotAllowed
    is NetworkError.NoConnectivity -> LoginError.NoConnectivity
    is NetworkError.Timeout -> LoginError.Timeout
    is NetworkError.ServerError -> LoginError.ServerError(statusCode)
    is NetworkError.ClientError -> LoginError.Unknown()
    is NetworkError.Unknown -> LoginError.Unknown(cause)
}
