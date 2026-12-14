package com.stature.app.core.common.clock

import java.time.Instant
import javax.inject.Inject

/**
 * Implementasi [AppClock] produksi yang menggunakan [Instant.now].
 *
 * Hilt menyediakan instance ini via [com.stature.app.core.di.ClockModule].
 */
class SystemAppClock @Inject constructor() : AppClock {
    override fun now(): Instant = Instant.now()
}
