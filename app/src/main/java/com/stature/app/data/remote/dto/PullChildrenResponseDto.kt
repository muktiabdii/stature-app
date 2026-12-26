package com.stature.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Respons sukses GET /api/v1/sync/pull?cursor={cursor}.
 *
 * Mengikuti api-contract.md §GET /sync/pull.
 */
@Serializable
data class PullChildrenResponseDto(
    @SerialName("data") val data: List<PullChildDto> = emptyList(),
    @SerialName("next_cursor") val nextCursor: String? = null,
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
data class PullChildDto(
    @SerialName("child_id") val childId: String,
    @SerialName("name") val name: String,
    @SerialName("date_of_birth") val dateOfBirth: String,
    @SerialName("gender") val gender: String,
    @SerialName("address") val address: String,
    @SerialName("record_status") val recordStatus: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("server_version") val serverVersion: Long,
)
