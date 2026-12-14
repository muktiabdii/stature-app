package com.stature.app.domain.model

/**
 * Hasil skrining stunting di domain layer.
 *
 * Skrining bersifat immutable setelah tersimpan (docs/domain-rules.md §3).
 * Field sinkronisasi dimasukkan karena push skrining adalah bagian domain logic (docs/domain-rules.md §7).
 *
 * gender disimpan sebagai snapshot saat skrining dilakukan (docs/domain-rules.md §3).
 * classification adalah snapshot hasil model ONNX.
 *
 * Kombinasi location_source + (latitude/longitude) atau manual_region_code
 * harus valid per domain rules §5 — validasi dilakukan di use case, bukan di domain model.
 */
data class Screening(
    val screeningId: String,
    val childId: String,
    val createdByUserId: String,
    val ageMonths: Int,
    val gender: Gender,
    val heightCm: Double,
    val classification: NutritionalStatus,
    val screenedAt: String,
    val locationSource: String, // "GPS" atau "MANUAL"
    val latitude: Double?,
    val longitude: Double?,
    val manualRegionCode: String?,
    val createdAt: String,
    val syncStatus: String, // "PENDING", "SYNCING", "SYNCED", "FAILED"
    val syncAttemptCount: Int,
    val lastSyncError: String?,
    val syncedAt: String?,
)
