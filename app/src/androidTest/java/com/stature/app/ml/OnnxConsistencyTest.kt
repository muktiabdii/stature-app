package com.stature.app.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.FloatBuffer
import kotlin.math.abs
import android.util.Log

/**
 * Instrumented consistency test: membandingkan label dan probabilitas
 * ONNX Runtime Android dengan referensi Python XGBoost pada test_set
 * (7.885 sampel).
 *
 * Acceptance criteria (model-contract.md / manifest.json):
 *   - Label agreement             = 100 %
 *   - Max probability difference  ≤ 1e-5
 *   - Mean probability difference ≤ 1e-6
 *   - Probability sum deviation   ≤ 1e-5
 *
 * Test ini mengakses ONNX Runtime secara langsung (bukan melalui
 * StuntingClassifier) agar dapat membaca probabilitas tanpa mengubah
 * kontrak domain. Probabilitas tidak dipakai di production flow.
 *
 * Data assets:
 *   androidTest/assets/consistency/test_set_input.csv
 *   androidTest/assets/consistency/test_set_reference.csv
 *
 * SHA256 input     : 9750aace0e2a9cd2132a06e7f2643eb349a6140b4ee5cf297853ea47c0ef7723
 * SHA256 reference : 5b13494b1cd2189ffeb652702875985136672f907b06819f975c1b74922b0d70
 */
@RunWith(AndroidJUnit4::class)
class OnnxConsistencyTest {

    private lateinit var env: OrtEnvironment
    private lateinit var session: OrtSession

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val modelBytes = context.assets.open("xgboost_stunting.onnx").use { it.readBytes() }
        env = OrtEnvironment.getEnvironment()
        session = env.createSession(modelBytes)
    }

    @After
    fun tearDown() {
        session.close()
    }

    // ── Data classes ─────────────────────────────────────────────────────────

    private data class InputRow(
        val ageMonths: Float,
        val gender: Float,
        val heightCm: Float,
    )

    private data class ReferenceRow(
        val label: Int,
        val probs: FloatArray,
    )

    // ── CSV parsers ───────────────────────────────────────────────────────────

    private fun loadInputRows(assetPath: String): List<InputRow> {
        // instrumentation context (APK test) — bukan targetContext (APK produksi)
        val context = InstrumentationRegistry.getInstrumentation().context
        return context.assets.open(assetPath).bufferedReader().useLines { lines ->
            lines.drop(1) // header: umur_bulan,jenis_kelamin,tinggi_cm
                .map { line ->
                    val cols = line.split(',')
                    InputRow(
                        ageMonths = cols[0].trim().toFloat(),
                        gender    = cols[1].trim().toFloat(),
                        heightCm  = cols[2].trim().toFloat(),
                    )
                }
                .toList()
        }
    }

    private fun loadReferenceRows(assetPath: String): List<ReferenceRow> {
        // instrumentation context (APK test) — bukan targetContext (APK produksi)
        val context = InstrumentationRegistry.getInstrumentation().context
        return context.assets.open(assetPath).bufferedReader().useLines { lines ->
            lines.drop(1) // header: xgb_label,xgb_prob_0,xgb_prob_1,xgb_prob_2,xgb_prob_3
                .map { line ->
                    val cols = line.split(',')
                    ReferenceRow(
                        label = cols[0].trim().toInt(),
                        probs = floatArrayOf(
                            cols[1].trim().toFloat(),
                            cols[2].trim().toFloat(),
                            cols[3].trim().toFloat(),
                            cols[4].trim().toFloat(),
                        )
                    )
                }
                .toList()
        }
    }

    // ── Inference helper ──────────────────────────────────────────────────────

    private data class InferenceOutput(val label: Int, val probs: FloatArray)

    private fun runInference(row: InputRow): InferenceOutput {
        val buffer = FloatBuffer.wrap(
            floatArrayOf(row.ageMonths, row.gender, row.heightCm)
        )
        val tensor = OnnxTensor.createTensor(env, buffer, longArrayOf(1, 3))

        return tensor.use { t ->
            session.run(mapOf("float_input" to t)).use { result ->
                val label = (result.get("label").get().value as LongArray)[0].toInt()

                @Suppress("UNCHECKED_CAST")
                val probsRaw = result.get("probabilities").get().value

                // probabilities output: float shape [1, 4] → Array<FloatArray>
                val probs = when (probsRaw) {
                    is Array<*> -> (probsRaw as Array<FloatArray>)[0]
                    is FloatArray -> probsRaw
                    else -> error("Tipe probabilities tidak dikenali: ${probsRaw?.javaClass}")
                }

                InferenceOutput(label = label, probs = probs)
            }
        }
    }

    // ── Main test ─────────────────────────────────────────────────────────────

    @Test
    fun testSetConsistency() {
        val inputs    = loadInputRows("consistency/test_set_input.csv")
        val reference = loadReferenceRows("consistency/test_set_reference.csv")

        assertEquals(
            "Jumlah baris input dan referensi harus sama",
            reference.size, inputs.size
        )
        assertEquals("test_set harus memiliki 7.885 sampel", 7885, inputs.size)

        var labelMismatch = 0
        val mismatchDetails = mutableListOf<String>()

        var maxProbDiff  = 0.0
        var sumProbDiff  = 0.0
        var maxSumDev    = 0.0
        var totalProbComparisons = 0

        for (i in inputs.indices) {
            val output = runInference(inputs[i])
            val ref    = reference[i]

            // Label agreement
            if (output.label != ref.label) {
                labelMismatch++
                if (mismatchDetails.size < 20) {
                    mismatchDetails.add(
                        "[$i] input=(${inputs[i].ageMonths},${inputs[i].gender},${inputs[i].heightCm})" +
                        " android=${output.label} python=${ref.label}"
                    )
                }
            }

            // Probability difference (per class)
            for (c in 0..3) {
                val diff = abs(output.probs[c] - ref.probs[c]).toDouble()
                if (diff > maxProbDiff) maxProbDiff = diff
                sumProbDiff += diff
                totalProbComparisons++
            }

            // Probability sum deviation
            val sumDev = abs(output.probs.map { it.toDouble() }.sum() - 1.0)
            if (sumDev > maxSumDev) maxSumDev = sumDev
        }

        val meanProbDiff = sumProbDiff / totalProbComparisons

        // ── Ringkasan ─────────────────────────────────────────────────────────
        val agreementPct = (inputs.size - labelMismatch).toDouble() / inputs.size * 100.0
        val summary = buildString {
            appendLine("=== ONNX Consistency Test — test_set ===")
            appendLine("Sampel        : ${inputs.size}")
            appendLine("Label match   : ${inputs.size - labelMismatch} / ${inputs.size} (%.4f%%)".format(agreementPct))
            appendLine("Label mismatch: $labelMismatch")
            appendLine("Max prob diff : %.2e".format(maxProbDiff))
            appendLine("Mean prob diff: %.2e".format(meanProbDiff))
            appendLine("Max sum dev   : %.2e".format(maxSumDev))
            if (mismatchDetails.isNotEmpty()) {
                appendLine("--- Mismatch (maks 20 pertama) ---")
                mismatchDetails.forEach { appendLine(it) }
            }
        }
        println(summary)
        Log.i("OnnxConsistency", summary)

        // ── Assertions ────────────────────────────────────────────────────────
        assertEquals(
            "Label agreement harus 100%.\n$summary",
            0, labelMismatch
        )
        assertTrue(
            "Max probability difference harus ≤ 1e-5, aktual: ${"%.2e".format(maxProbDiff)}\n$summary",
            maxProbDiff <= 1e-5
        )
        assertTrue(
            "Mean probability difference harus ≤ 1e-6, aktual: ${"%.2e".format(meanProbDiff)}\n$summary",
            meanProbDiff <= 1e-6
        )
        assertTrue(
            "Probability sum deviation harus ≤ 1e-5, aktual: ${"%.2e".format(maxSumDev)}\n$summary",
            maxSumDev <= 1e-5
        )
    }
}
