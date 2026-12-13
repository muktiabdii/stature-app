package com.stature.app.core.common.dispatcher

import kotlinx.coroutines.CoroutineDispatcher

/**
 * Kumpulan dispatcher yang dapat diinjeksi untuk operasi asynchronous.
 *
 * Digunakan agar dispatcher dapat diganti saat pengujian tanpa bergantung
 * pada Dispatchers.* secara langsung di kelas yang bergantung padanya.
 */
data class CoroutineDispatchers(
    val main: CoroutineDispatcher,
    val io: CoroutineDispatcher,
    val default: CoroutineDispatcher,
)
