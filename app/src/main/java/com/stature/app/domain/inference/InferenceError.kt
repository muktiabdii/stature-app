package com.stature.app.domain.inference

/**
 * Kegagalan yang dapat diantisipasi selama inferensi stunting.
 *
 * - [InvalidInput] : input tidak memenuhi rentang yang ditetapkan kontrak model
 *   sebelum inferensi dijalankan.
 * - [RuntimeFailure] : inferensi gagal saat dieksekusi (misalnya sesi ONNX
 *   tidak tersedia atau model rusak).
 *
 * Kegagalan di luar dua kasus ini (misalnya OOM) tetap dilempar sebagai
 * exception dan tidak direpresentasikan di sini.
 */
sealed class InferenceError {
    data class InvalidInput(val message: String) : InferenceError()
    data class RuntimeFailure(val cause: Throwable) : InferenceError()
}
