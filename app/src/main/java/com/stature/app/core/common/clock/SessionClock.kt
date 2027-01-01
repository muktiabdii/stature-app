package com.stature.app.core.common.clock

import javax.inject.Qualifier

/**
 * Qualifier Hilt untuk [AppClock] yang khusus dipakai evaluasi sesi (JWT expiry & grace period).
 *
 * Memisahkan jam evaluasi sesi dari [AppClock] umum untuk kejelasan arsitektur
 * dan testability deterministik tanpa memengaruhi timestamp data (`screenedAt`,
 * `createdAt`, `updatedAt`), usia anak, maupun tanggal tampilan UI.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SessionClock
