package com.stature.app.core.common.result

/**
 * Tipe hasil umum untuk operasi yang dapat gagal dengan error yang diketahui.
 *
 * Digunakan di seluruh domain dan data layer sebagai pengganti exception
 * untuk kegagalan yang dapat diantisipasi. Exception tetap dilempar untuk
 * kondisi yang tidak terduga.
 */
sealed class AppResult<out V, out E> {
    data class Success<out V>(val value: V) : AppResult<V, Nothing>()
    data class Failure<out E>(val error: E) : AppResult<Nothing, E>()
}
