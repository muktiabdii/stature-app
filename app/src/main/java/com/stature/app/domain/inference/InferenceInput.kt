package com.stature.app.domain.inference

import com.stature.app.domain.model.Gender

/**
 * Input untuk inferensi stunting.
 *
 * Urutan fitur dan rentang valid mengikuti model-contract.md:
 *   [0] ageMonths  : 0–60
 *   [1] gender     : MALE = 0, FEMALE = 1 (konversi di data/ml layer)
 *   [2] heightCm   : > 0
 *
 * Validasi rentang dilakukan oleh [com.stature.app.domain.inference.StuntingClassifier]
 * sebelum inferensi dijalankan.
 */
data class InferenceInput(
    val ageMonths: Int,
    val gender: Gender,
    val heightCm: Float,
)
