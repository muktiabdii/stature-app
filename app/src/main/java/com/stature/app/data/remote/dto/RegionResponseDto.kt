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
    @SerialName("data") val data: RegionDataDto = RegionDataDto(),
    @SerialName("message") val message: String = "",
    @SerialName("statusCode") val statusCode: Int = 200,
)

@Serializable
data class RegionDataDto(
    @SerialName("upToDate") val upToDate: Boolean = false,
    @SerialName("version") val version: String? = null,
    /**
     * List wilayah administratif.
     * Null jika upToDate == true (versi lokal pada parameter permintaan sudah sesuai dengan backend).
     */
    @SerialName("regions") val regions: List<RegionDto>? = null,
)

@Serializable
data class RegionDto(
    @SerialName("id") val id: String? = null,
    @SerialName("regionCode") private val _regionCode: String? = null,
    @SerialName("region_code") private val _regionCodeSnake: String? = null,
    @SerialName("regionName") private val _regionName: String? = null,
    @SerialName("region_name") private val _regionNameSnake: String? = null,
    @SerialName("regionLevel") private val _regionLevel: String? = null,
    @SerialName("region_level") private val _regionLevelSnake: String? = null,
    @SerialName("parentId") private val _parentId: String? = null,
    @SerialName("parent_id") private val _parentIdSnake: String? = null,
    @SerialName("parentCode") private val _parentCode: String? = null,
    @SerialName("parent_code") private val _parentCodeSnake: String? = null,
) {
    val regionCode: String get() = _regionCode ?: _regionCodeSnake ?: ""
    val regionName: String get() = _regionName ?: _regionNameSnake ?: ""
    val regionLevel: String get() = _regionLevel ?: _regionLevelSnake ?: ""
    val parentId: String? get() = _parentId ?: _parentIdSnake ?: _parentCode ?: _parentCodeSnake
}
