package com.stature.app.data.remote.api

/**
 * Kategori error jaringan yang dapat diantisipasi.
 *
 * Digunakan sebagai tipe error `E` pada [com.stature.app.core.common.result.AppResult.Failure]
 * untuk operasi yang menggunakan remote API.
 *
 * Kategori ini mengikuti tabel penanganan error di api-contract.md §Konvensi.
 */
sealed class NetworkError {

    /** HTTP 401 — token tidak ada/kedaluwarsa; pada login berarti kredensial salah. */
    data class Unauthorized(val message: String) : NetworkError()

    /** HTTP 403 — akun nonaktif atau tidak berwenang mengakses resource. */
    data class Forbidden(val message: String) : NetworkError()

    /** HTTP 4xx selain 401 dan 403, misalnya 400 Bad Request. */
    data class ClientError(val statusCode: Int, val message: String) : NetworkError()

    /** HTTP 5xx — gangguan di sisi server. */
    data class ServerError(val statusCode: Int, val message: String) : NetworkError()

    /** Koneksi timeout (connect timeout atau read timeout). */
    data object Timeout : NetworkError()

    /** Tidak ada koneksi jaringan atau host tidak dapat dijangkau. */
    data object NoConnectivity : NetworkError()

    /** Error jaringan lain yang tidak terklasifikasi. */
    data class Unknown(val cause: Throwable) : NetworkError()
}
