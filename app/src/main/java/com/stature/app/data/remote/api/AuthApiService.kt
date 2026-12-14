package com.stature.app.data.remote.api

import com.stature.app.data.remote.dto.LoginRequestDto
import com.stature.app.data.remote.dto.LoginResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Retrofit service untuk endpoint autentikasi.
 *
 * Mengembalikan [Response] agar [NetworkErrorMapper] dapat membaca status code
 * dan error body sebelum mengonversinya ke [NetworkError].
 */
interface AuthApiService {

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequestDto): Response<LoginResponseDto>
}
