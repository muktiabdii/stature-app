package com.stature.app.domain.model

/**
 * Jenis kelamin anak.
 *
 * Nilai numerik untuk inferensi ONNX didefinisikan di model-contract.md:
 * MALE = 0, FEMALE = 1. Konversi dilakukan di data/ml layer, bukan di sini.
 */
enum class Gender {
    MALE,
    FEMALE,
}
