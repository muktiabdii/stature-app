package com.stature.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Respons sukses POST /api/v1/auth/login.
 *
 * Struktur mengikuti envelope `{ data, message, statusCode }` yang berlaku
 * untuk semua respons sukses (api-contract.md §Konvensi).
 */
@Serializable
data class LoginResponseDto(
    @SerialName("data") val data: LoginDataDto,
    @SerialName("message") val message: String,
    @SerialName("statusCode") val statusCode: Int,
)

@Serializable
data class LoginDataDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("user") val user: AuthUserDto,
)

@Serializable
data class AuthUserDto(
    @SerialName("user_id") val userId: String,
    @SerialName("name") val name: String,
    @SerialName("email") val email: String,
    @SerialName("role") val role: String,
    /**
     * Null ketika role ADMIN. Aplikasi nakes harus menolak login
     * jika nilai ini null (api-contract.md §POST /auth/login).
     */
    @SerialName("work_region_code") val workRegionCode: String?,
)
