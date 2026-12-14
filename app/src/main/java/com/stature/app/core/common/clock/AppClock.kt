package com.stature.app.core.common.clock

import java.time.Instant

/**
 * Abstraksi sumber waktu saat ini.
 *
 * Digunakan agar kode yang bergantung pada waktu dapat diuji secara deterministik
 * dengan mengganti implementasi ini, konsisten dengan pola [com.stature.app.core.common.dispatcher.CoroutineDispatchers].
 *
 * Implementasi produksi: [SystemAppClock].
 */
interface AppClock {
    fun now(): Instant
}
