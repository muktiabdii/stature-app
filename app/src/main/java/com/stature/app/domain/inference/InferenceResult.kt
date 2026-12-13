package com.stature.app.domain.inference

import com.stature.app.domain.model.NutritionalStatus

/**
 * Hasil inferensi stunting.
 *
 * Hanya label klasifikasi yang disimpan sesuai model-contract.md.
 * Probabilitas tidak disertakan karena tidak disimpan, tidak dikirim,
 * dan tidak ditampilkan.
 */
data class InferenceResult(
    val status: NutritionalStatus,
)
