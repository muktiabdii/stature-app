package com.stature.app.data.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtSession
import android.content.Context
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.inference.InferenceError
import com.stature.app.domain.inference.InferenceInput
import com.stature.app.domain.inference.InferenceResult
import com.stature.app.domain.inference.StuntingClassifier
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementasi [StuntingClassifier] menggunakan ONNX Runtime Android.
 *
 * Model: xgboost_stunting.onnx (assets)
 * Input tensor: float32 [1, 3] — urutan: ageMonths, gender, heightCm
 * Output: label int64 [1], probabilities float [1, 4]
 *
 * Hanya output `label` yang digunakan; `probabilities` ditutup dan dibuang
 * sesuai model-contract.md.
 *
 * Satu [OrtSession] dibuat satu kali dan dipakai ulang seumur hidup instance.
 * Tensor input dan result output ditutup setiap kali inferensi selesai.
 * Inferensi dijalankan di [CoroutineDispatchers.default] (CPU-bound).
 */
@Singleton
class OnnxStuntingClassifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dispatchers: CoroutineDispatchers,
) : StuntingClassifier {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()

    private val session: OrtSession by lazy {
        val modelBytes = context.assets.open(MODEL_FILE_NAME).use { it.readBytes() }
        env.createSession(modelBytes)
    }

    override suspend fun classify(
        input: InferenceInput,
    ): AppResult<InferenceResult, InferenceError> = withContext(dispatchers.default) {
        val validationError = validateInput(input)
        if (validationError != null) {
            return@withContext AppResult.Failure(validationError)
        }

        try {
            val floatBuffer = FloatBuffer.wrap(
                floatArrayOf(
                    input.ageMonths.toFloat(),
                    input.gender.toModelFloat(),
                    input.heightCm,
                )
            )
            val inputTensor = OnnxTensor.createTensor(env, floatBuffer, INPUT_SHAPE)

            val result = inputTensor.use { tensor ->
                session.run(mapOf(INPUT_NAME to tensor))
            }

            result.use { ortResult ->
                val labelValue = ortResult.get(OUTPUT_LABEL_NAME)
                    .orElseThrow { OrtException("Output '$OUTPUT_LABEL_NAME' tidak ditemukan dalam hasil inferensi.") }

                // getValue() untuk int64 shape [1] mengembalikan LongArray
                val labelArray = labelValue.value as? LongArray
                    ?: return@withContext AppResult.Failure(
                        InferenceError.RuntimeFailure(
                            IllegalStateException("Tipe output label tidak sesuai: ${labelValue.value?.javaClass}")
                        )
                    )

                val labelInt = labelArray[0].toInt()
                val status = NutritionalStatus.entries.find { it.modelLabel == labelInt }
                    ?: return@withContext AppResult.Failure(
                        InferenceError.RuntimeFailure(
                            IllegalStateException("Label model di luar rentang 0–3: $labelInt")
                        )
                    )

                AppResult.Success(InferenceResult(status = status))
            }
        } catch (e: OrtException) {
            AppResult.Failure(InferenceError.RuntimeFailure(e))
        }
    }

    private fun validateInput(input: InferenceInput): InferenceError.InvalidInput? {
        if (input.ageMonths < AGE_MIN || input.ageMonths > AGE_MAX) {
            return InferenceError.InvalidInput(
                "Umur harus antara $AGE_MIN–$AGE_MAX bulan, diterima: ${input.ageMonths}"
            )
        }
        if (!input.heightCm.isFinite() || input.heightCm <= 0f) {
            return InferenceError.InvalidInput(
                "Tinggi badan harus berupa nilai finite dan lebih dari 0 cm, diterima: ${input.heightCm}"
            )
        }
        return null
    }

    private fun Gender.toModelFloat(): Float = when (this) {
        Gender.MALE -> 0f
        Gender.FEMALE -> 1f
    }

    private companion object {
        const val MODEL_FILE_NAME = "xgboost_stunting.onnx"
        const val INPUT_NAME = "float_input"
        const val OUTPUT_LABEL_NAME = "label"
        val INPUT_SHAPE = longArrayOf(1, 3)
        const val AGE_MIN = 0
        const val AGE_MAX = 60
    }
}
