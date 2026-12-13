package com.stature.app.domain.inference

import com.stature.app.core.common.result.AppResult

/**
 * Kontrak domain untuk inferensi status gizi stunting.
 *
 * Implementasi berada di data/ml layer dan tidak boleh masuk ke domain.
 * Interface ini tidak bergantung pada ONNX Runtime maupun Android Framework.
 *
 * Kontrak:
 * - Validasi input dilakukan sebelum inferensi dijalankan.
 * - Inferensi dijalankan di luar main thread; pemanggil bertanggung jawab
 *   menggunakan dispatcher yang sesuai atau memanggil dari coroutine scope
 *   yang tepat.
 * - Mengembalikan [AppResult.Success] dengan [InferenceResult] jika berhasil.
 * - Mengembalikan [AppResult.Failure] dengan [InferenceError] untuk input
 *   tidak valid atau kegagalan runtime yang dapat diantisipasi.
 * - Input di luar rentang yang ditetapkan model-contract.md menghasilkan
 *   [InferenceError.InvalidInput], bukan exception.
 * - Tinggi di luar rentang data pelatihan (~40–128 cm) tetap diterima;
 *   peringatan non-blokir ditangani di presentation layer.
 */
interface StuntingClassifier {
    suspend fun classify(input: InferenceInput): AppResult<InferenceResult, InferenceError>
}
