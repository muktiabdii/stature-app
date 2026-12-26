package com.stature.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Respons sukses POST /api/v1/sync/push.
 *
 * Catatan penting (api-contract.md §POST /sync/push):
 * Respons ini TIDAK dibungkus `data`; menggunakan root object `results`.
 */
@Serializable
data class PushSyncResponseDto(
    @SerialName("results") val results: PushResultsDto,
)

@Serializable
data class PushResultsDto(
    @SerialName("children") val children: List<PushChildResultDto> = emptyList(),
    @SerialName("screenings") val screenings: List<PushScreeningResultDto> = emptyList(),
)

@Serializable
data class PushChildResultDto(
    @SerialName("entity_id") val entityId: String? = null,
    @SerialName("change_id") val changeId: String? = null,
    @SerialName("receipt_status") val receiptStatus: String,
    @SerialName("processing_status") val processingStatus: String? = null,
    @SerialName("error_code") val errorCode: String? = null,
    @SerialName("error_message") val errorMessage: String? = null,
    @SerialName("server_version") val serverVersion: Long? = null,
    @SerialName("server_record") val serverRecord: PullChildDto? = null,
)

@Serializable
data class PushScreeningResultDto(
    @SerialName("entity_id") val entityId: String? = null,
    @SerialName("receipt_status") val receiptStatus: String,
    @SerialName("processing_status") val processingStatus: String? = null,
    @SerialName("error_code") val errorCode: String? = null,
    @SerialName("error_message") val errorMessage: String? = null,
)
