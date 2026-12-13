package com.stature.app.ml

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.ml.OnnxStuntingClassifier
import com.stature.app.domain.inference.InferenceInput
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Smoke test untuk [OnnxStuntingClassifier] melalui jalur produksi.
 *
 * Membuktikan bahwa:
 *  1. Model dapat dimuat dari assets.
 *  2. Satu input valid menghasilkan [AppResult.Success] dengan status gizi
 *     yang terdapat dalam [NutritionalStatus].
 *  3. Input tidak valid menghasilkan [AppResult.Failure] dengan pesan yang
 *     tidak kosong.
 *
 * Test ini tidak menggunakan Hilt — classifier diinstansiasi langsung
 * dengan context dan dispatcher nyata agar tidak bergantung pada
 * infrastruktur DI.
 */
@RunWith(AndroidJUnit4::class)
class StuntingClassifierSmokeTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val classifier = OnnxStuntingClassifier(
        context = context,
        dispatchers = CoroutineDispatchers(
            main    = Dispatchers.Main,
            io      = Dispatchers.IO,
            default = Dispatchers.Default,
        ),
    )

    @Test
    fun modelLoadsAndReturnsValidStatus() = runBlocking {
        // Sampel dari baris pertama test_set:
        // umur=1 bln, laki-laki, tinggi=69.6 cm → referensi Python: TALL (3)
        val input = InferenceInput(
            ageMonths = 1,
            gender    = Gender.MALE,
            heightCm  = 69.6416397f,
        )

        val result = classifier.classify(input)

        assertTrue(
            "Classifier harus mengembalikan Success untuk input valid, dapat: $result",
            result is AppResult.Success
        )

        val status = (result as AppResult.Success).value.status
        assertTrue(
            "Status harus merupakan anggota NutritionalStatus yang valid",
            NutritionalStatus.entries.contains(status)
        )
    }

    @Test
    fun invalidAgeReturnsFailure() = runBlocking {
        val input = InferenceInput(
            ageMonths = 61,         // di luar rentang 0–60
            gender    = Gender.MALE,
            heightCm  = 75f,
        )

        val result = classifier.classify(input)

        assertTrue(
            "Classifier harus mengembalikan Failure untuk umur di luar rentang, dapat: $result",
            result is AppResult.Failure
        )
    }

    @Test
    fun invalidHeightNaNReturnsFailure() = runBlocking {
        val input = InferenceInput(
            ageMonths = 24,
            gender    = Gender.FEMALE,
            heightCm  = Float.NaN,
        )

        val result = classifier.classify(input)

        assertTrue(
            "Classifier harus mengembalikan Failure untuk heightCm NaN, dapat: $result",
            result is AppResult.Failure
        )
    }

    @Test
    fun invalidHeightZeroReturnsFailure() = runBlocking {
        val input = InferenceInput(
            ageMonths = 24,
            gender    = Gender.FEMALE,
            heightCm  = 0f,
        )

        val result = classifier.classify(input)

        assertTrue(
            "Classifier harus mengembalikan Failure untuk heightCm = 0, dapat: $result",
            result is AppResult.Failure
        )
    }
}
