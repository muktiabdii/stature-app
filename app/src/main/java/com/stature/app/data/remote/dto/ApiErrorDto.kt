package com.stature.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Body error standar dari server: `{ "message": "...", "statusCode": 401 }`.
 * Digunakan oleh [com.stature.app.data.remote.api.NetworkErrorMapper]
 * untuk mengekstrak pesan dari respons HTTP error.
 */
@Serializable
data class ApiErrorDto(
    @SerialName("message") val message: String,
    @SerialName("statusCode") val statusCode: Int,
)
