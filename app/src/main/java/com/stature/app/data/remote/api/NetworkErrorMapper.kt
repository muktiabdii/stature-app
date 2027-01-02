package com.stature.app.data.remote.api

import com.stature.app.core.common.result.AppResult
import com.stature.app.data.remote.dto.ApiErrorDto
import com.stature.app.data.remote.interceptor.SessionInvalidatedException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Mengonversi exception dan HTTP error response menjadi [NetworkError].
 *
 * Tujuannya agar kode panggil tidak perlu tahu detail OkHttp/Retrofit,
 * dan repository hanya berinteraksi dengan [AppResult] dan [NetworkError].
 */
object NetworkErrorMapper {

    private val lenientJson = Json { ignoreUnknownKeys = true }

    /**
     * Membungkus pemanggilan suspend Retrofit. Mengembalikan [AppResult.Success]
     * jika HTTP 2xx, atau [AppResult.Failure] dengan [NetworkError] untuk semua
     * kondisi gagal yang dapat diantisipasi.
     *
     * Response body tidak akan dikonsumsi lebih dari satu kali karena Retrofit
     * sudah membacanya ke dalam objek sukses sebelum fungsi ini dipanggil.
     */
    suspend fun <T> safeCall(call: suspend () -> Response<T>): AppResult<T, NetworkError> {
        return try {
            val response = call()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    AppResult.Success(body)
                } else {
                    // 2xx tanpa body — tidak diantisipasi untuk endpoint yang dipakai
                    AppResult.Failure(
                        NetworkError.Unknown(IllegalStateException("Response body null pada HTTP ${response.code()}"))
                    )
                }
            } else {
                AppResult.Failure(toNetworkError(response))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SessionInvalidatedException) {
            AppResult.Failure(NetworkError.Unauthorized(e.message ?: "Session invalidated"))
        } catch (e: SocketTimeoutException) {
            AppResult.Failure(NetworkError.Timeout)
        } catch (e: UnknownHostException) {
            AppResult.Failure(NetworkError.NoConnectivity)
        } catch (e: IOException) {
            // IOException lain dari OkHttp (misalnya koneksi terputus)
            AppResult.Failure(NetworkError.NoConnectivity)
        } catch (e: Exception) {
            AppResult.Failure(NetworkError.Unknown(e))
        }
    }

    private fun <T> toNetworkError(response: Response<T>): NetworkError {
        val code = response.code()
        val errorMessage = parseErrorMessage(response) ?: "HTTP $code"
        return when (code) {
            401 -> NetworkError.Unauthorized(errorMessage)
            403 -> NetworkError.Forbidden(errorMessage)
            in 400..499 -> NetworkError.ClientError(code, errorMessage)
            in 500..599 -> NetworkError.ServerError(code, errorMessage)
            else -> NetworkError.Unknown(IllegalStateException("HTTP $code: $errorMessage"))
        }
    }

    private fun <T> parseErrorMessage(response: Response<T>): String? {
        return try {
            val errorBody = response.errorBody()?.string() ?: return null
            lenientJson.decodeFromString<ApiErrorDto>(errorBody).message
        } catch (_: Exception) {
            null
        }
    }
}
