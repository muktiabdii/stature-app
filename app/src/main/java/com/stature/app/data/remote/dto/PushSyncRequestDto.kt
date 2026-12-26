package com.stature.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Payload permintaan POST /api/v1/sync/push.
 *
 * Mengikuti api-contract.md §POST /sync/push.
 * Maksimum 50 profil anak dan 100 skrining per permintaan.
 */
@Serializable
data class PushSyncRequestDto(
    @SerialName("children") val children: List<PushChildDto> = emptyList(),
    @SerialName("screenings") val screenings: List<PushScreeningDto> = emptyList(),
)

@Serializable
data class PushChildDto(
    @SerialName("child_id") val childId: String,
    @SerialName("change_id") val changeId: String,
    @SerialName("name") val name: String,
    @SerialName("date_of_birth") val dateOfBirth: String,
    @SerialName("gender") val gender: String,
    @SerialName("address") val address: String,
    @SerialName("base_version") val baseVersion: Long? = null,
)

@Serializable
data class PushScreeningDto(
    @SerialName("screening_id") val screeningId: String,
    @SerialName("child_id") val childId: String,
    @SerialName("age_months") val ageMonths: Int,
    @SerialName("gender") val gender: String,
    @SerialName("height_cm") val heightCm: Double,
    @SerialName("classification") val classification: String,
    @SerialName("screened_at") val screenedAt: String,
    @SerialName("location_source") val locationSource: String,
    @SerialName("location") val location: PushLocationDto? = null,
    @SerialName("manual_region_code") val manualRegionCode: String? = null,
)

@Serializable
data class PushLocationDto(
    @SerialName("latitude") val latitude: Double,
    @SerialName("longitude") val longitude: Double,
)
