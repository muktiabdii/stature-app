package com.stature.app.domain.usecase

/**
 * Representasi kegagalan yang dapat terjadi saat menjalankan [PerformScreeningUseCase].
 */
sealed class PerformScreeningError {
    /** Pengguna lokal (Nakes) belum terautentikasi. */
    object UserNotAuthenticated : PerformScreeningError()

    /** Profil anak berdasarkan childId tidak ditemukan di database lokal. */
    object ChildNotFound : PerformScreeningError()

    /** Profil anak berstatus INACTIVE dan tidak dapat digunakan untuk skrining baru. */
    object ChildInactive : PerformScreeningError()

    /** Tanggal lahir tidak valid atau usia anak di luar rentang 0–60 bulan. */
    data class InvalidAge(val message: String) : PerformScreeningError()

    /** Tinggi badan <= 0 cm atau non-finite. */
    data class InvalidHeight(val message: String) : PerformScreeningError()

    /**
     * Peringatan non-blokir jika tinggi badan di luar rentang data pelatihan (40–128 cm).
     * Presentation layer dapat mengonfirmasi ke pengguna lalu memanggil ulang
     * dengan confirmedHeightWarning = true.
     */
    data class HeightWarningRequired(
        val heightCm: Float,
        val message: String,
    ) : PerformScreeningError()

    /** Koordinat GPS tidak valid atau wilayah manual tidak sesuai/bukan VILLAGE. */
    data class InvalidLocation(val message: String) : PerformScreeningError()

    /** Kegagalan saat menjalankan model ONNX. */
    data class InferenceFailed(val cause: Throwable) : PerformScreeningError()

    /** Kegagalan saat menyimpan hasil skrining ke Room. */
    data class SaveFailed(val cause: Throwable) : PerformScreeningError()
}
