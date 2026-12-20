package com.stature.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Respons sukses GET /api/v1/reference/regions.
 *
 * Mengikuti api-contract.md §GET /reference/regions.
 */
@Serializable
data class RegionResponseDto(
    @SerialName("data") val data: RegionDataDto,
    @SerialName("message") val message: String,
    @SerialName("statusCode") val statusCode: Int,
)

@Serializable
data class RegionDataDto(
    @SerialName("upToDate") val upToDate: Boolean = false,
    @SerialName("version") val version: String,
    /**
     * List wilayah administratif.
     * Null jika upToDate == true (versi lokal pada parameter permintaan sudah sesuai dengan backend).
     */
    @SerialName("regions") val regions: List<RegionDto>? = null,
)

@Serializable
data class RegionDto(
    @SerialName("id") val id: String? = null,
    @SerialName("regionCode") val regionCode: String,
    @SerialName("regionName") val regionName: String,
    @SerialName("regionLevel") val regionLevel: String,
    @SerialName("parentId") val parentId: String? = null,
)
