package com.stature.app.core.common.util

import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/** Durasi loading minimum default untuk feedback visual animasi pada presentation layer. */
const val DEFAULT_MIN_LOADING_DURATION_MS: Long = 1_000L

/** Sumber waktu monotonik (ms) berbasis `System.nanoTime()` yang kebal perubahan jam perangkat. */
fun defaultMonotonicMillis(): Long = TimeUnit.NANOSECONDS.toMillis(System.nanoTime())

/**
 * Menunggu sisa waktu agar total durasi loading mencapai [minimumDurationMillis].
 *
 * - Tidak menambahkan delay tetap: hanya menunggu `minimumDurationMillis - elapsed`.
 * - Jika proses aktual sudah >= [minimumDurationMillis], tidak ada delay tambahan.
 * - Menggunakan coroutine [delay] yang aman terhadap cancellation.
 */
suspend fun awaitMinimumLoadingDuration(
    startedAtMillis: Long,
    minimumDurationMillis: Long = DEFAULT_MIN_LOADING_DURATION_MS,
    nowMillis: () -> Long = ::defaultMonotonicMillis,
) {
    val elapsedMillis = (nowMillis() - startedAtMillis).coerceAtLeast(0L)
    val remainingMillis = minimumDurationMillis - elapsedMillis
    if (remainingMillis > 0L) {
        delay(remainingMillis)
    }
}
