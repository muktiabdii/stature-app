package com.stature.app.domain.usecase

import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.inference.InferenceInput
import com.stature.app.domain.inference.StuntingClassifier
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.Screening
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.sync.SyncTrigger
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import javax.inject.Inject

/**
 * Use case utama untuk mengorkestrasi alur skrining stunting.
 *
 * Alur:
 * 1. Memeriksa keberadaan pengguna lokal yang terautentikasi.
 * 2. Mengambil profil anak dan memvalidasi status [Child.recordStatus] == "ACTIVE".
 * 3. Menghitung usia anak (bulan) dari [Child.dateOfBirth] dan waktu saat ini via [AppClock].
 * 4. Memvalidasi rentang usia (0–60 bulan) dan tinggi badan (> 0 cm).
 * 5. Memeriksa peringatan tinggi badan di luar rentang data pelatihan (40–128 cm).
 * 6. Memvalidasi input lokasi (GPS vs MANUAL). Wilayah manual wajib tingkat VILLAGE dan sesuai wilayah kerja Nakes.
 * 7. Menjalankan [StuntingClassifier] untuk menentukan klasifikasi status gizi.
 * 8. Menyimpan hasil skrining ke [ScreeningRepository] (syncStatus = PENDING).
 * 9. Mengembalikan [Screening] setelah penyimpanan berhasil.
 */
class PerformScreeningUseCase @Inject constructor(
    private val childRepository: ChildRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val screeningRepository: ScreeningRepository,
    private val stuntingClassifier: StuntingClassifier,
    private val syncTrigger: SyncTrigger,
    private val clock: AppClock,
) {

    suspend operator fun invoke(
        childId: String,
        heightCm: Float,
        locationInput: ScreeningLocationInput,
        confirmedHeightWarning: Boolean = false,
        customAgeMonths: Int? = null,
    ): AppResult<Screening, PerformScreeningError> {
        val nowInstant = clock.now()

        // 1. Validasi sesi pengguna (hanya Active dan OfflineGracePeriod yang diizinkan)
        val localUser = when (val sessionStatus = checkSessionUseCase()) {
            is SessionStatus.Active -> sessionStatus.user
            is SessionStatus.OfflineGracePeriod -> sessionStatus.user
            is SessionStatus.Expired,
            is SessionStatus.Unauthenticated,
            -> return AppResult.Failure(PerformScreeningError.UserNotAuthenticated)
        }

        // 2. Cek profil anak dan validasi status ACTIVE
        val child = childRepository.getChildById(childId)
            ?: return AppResult.Failure(PerformScreeningError.ChildNotFound)

        if (child.recordStatus != RECORD_STATUS_ACTIVE) {
            return AppResult.Failure(PerformScreeningError.ChildInactive)
        }

        // 3. Hitung age_months berdasarkan tanggal lahir dan AppClock (atau gunakan customAgeMonths dari form jika diisi)
        val todayDate = nowInstant.atZone(ZoneId.systemDefault()).toLocalDate()
        val dobDate = try {
            LocalDate.parse(child.dateOfBirth.trim())
        } catch (_: Exception) {
            return AppResult.Failure(
                PerformScreeningError.InvalidAge("Tanggal lahir pada profil anak tidak valid."),
            )
        }

        if (dobDate.isAfter(todayDate)) {
            return AppResult.Failure(
                PerformScreeningError.InvalidAge("Tanggal lahir anak tidak boleh berada di masa depan."),
            )
        }

        val computedAgeMonths = (Period.between(dobDate, todayDate).years * 12) + Period.between(dobDate, todayDate).months
        val ageMonths = customAgeMonths ?: computedAgeMonths

        // 4. Validasi rentang usia 0–60 bulan
        if ((ageMonths !in MIN_AGE_MONTHS..MAX_AGE_MONTHS)) {
            return AppResult.Failure(
                PerformScreeningError.InvalidAge(
                    "Usia anak ($ageMonths bulan) berada di luar rentang valid skrining (0–60 bulan).",
                ),
            )
        }

        // 5. Validasi tinggi badan
        if (!heightCm.isFinite() || heightCm <= 0f) {
            return AppResult.Failure(
                PerformScreeningError.InvalidHeight("Tinggi badan harus berupa angka lebih besar dari 0 cm."),
            )
        }

        // 6. Peringatan tinggi badan di luar rentang data pelatihan (40–128 cm)
        if ((heightCm !in MIN_TRAINING_HEIGHT_CM..MAX_TRAINING_HEIGHT_CM) && !confirmedHeightWarning) {
            return AppResult.Failure(
                PerformScreeningError.HeightWarningRequired(
                    heightCm = heightCm,
                    message = "Tinggi badan berada di luar rentang umum pengukuran (40–128 cm). Pastikan pengukuran sudah benar sebelum melanjutkan.",
                ),
            )
        }

        // 7. Validasi lokasi (GPS vs MANUAL)
        val (locationSource, latitude, longitude, manualRegionCode) = when (locationInput) {
            is ScreeningLocationInput.Gps -> {
                if (locationInput.latitude !in -90.0..90.0 || locationInput.longitude !in -180.0..180.0) {
                    return AppResult.Failure(
                        PerformScreeningError.InvalidLocation(
                            "Lokasi GPS tidak valid. Coba ambil ulang lokasi atau pilih Wilayah Manual.",
                        ),
                    )
                }
                LocationData(
                    source = LOCATION_SOURCE_GPS,
                    latitude = locationInput.latitude,
                    longitude = locationInput.longitude,
                    manualRegionCode = null,
                )
            }
            is ScreeningLocationInput.Manual -> {
                val regionCode = locationInput.regionCode.trim()
                if (regionCode.isBlank()) {
                    return AppResult.Failure(
                        PerformScreeningError.InvalidLocation("Wilayah manual belum dipilih."),
                    )
                }
                if (regionCode != localUser.workRegionCode) {
                    return AppResult.Failure(
                        PerformScreeningError.InvalidLocation(
                            "Wilayah manual tidak sesuai dengan wilayah kerja Anda.",
                        ),
                    )
                }
                val region = administrativeRegionRepository.getRegionByCode(regionCode)
                    ?: return AppResult.Failure(
                        PerformScreeningError.InvalidLocation("Data wilayah kerja belum ditemukan di perangkat."),
                    )

                if (region.regionLevel != REGION_LEVEL_VILLAGE) {
                    return AppResult.Failure(
                        PerformScreeningError.InvalidLocation("Lokasi manual harus berupa desa atau kelurahan wilayah kerja Anda."),
                    )
                }
                LocationData(
                    source = LOCATION_SOURCE_MANUAL,
                    latitude = null,
                    longitude = null,
                    manualRegionCode = regionCode,
                )
            }
        }

        // 8. Jalankan StuntingClassifier
        val inferenceInput = InferenceInput(
            ageMonths = ageMonths,
            gender = child.gender,
            heightCm = heightCm,
        )

        val inferenceValue = when (val classifierResult = stuntingClassifier.classify(inferenceInput)) {
            is AppResult.Success -> classifierResult.value
            is AppResult.Failure -> {
                return AppResult.Failure(
                    PerformScreeningError.InferenceFailed(
                        when (val err = classifierResult.error) {
                            is com.stature.app.domain.inference.InferenceError.InvalidInput -> IllegalArgumentException(err.message)
                            is com.stature.app.domain.inference.InferenceError.RuntimeFailure -> err.cause
                        },
                    ),
                )
            }
        }

        // 8b. Validasi ulang sesi tepat sebelum penyimpanan apabila sesi berakhir selama inferensi
        val verifiedUser = when (val recheckedSession = checkSessionUseCase()) {
            is SessionStatus.Active -> recheckedSession.user
            is SessionStatus.OfflineGracePeriod -> recheckedSession.user
            is SessionStatus.Expired,
            is SessionStatus.Unauthenticated,
            -> return AppResult.Failure(PerformScreeningError.UserNotAuthenticated)
        }
        if (verifiedUser.userId != localUser.userId) {
            return AppResult.Failure(PerformScreeningError.UserNotAuthenticated)
        }

        // 9. Simpan hasil skrining ke ScreeningRepository
        val screenedAt = nowInstant.toString()
        val createdScreening = try {
            screeningRepository.createScreening(
                childId = child.childId,
                createdByUserId = verifiedUser.userId,
                ageMonths = ageMonths,
                gender = child.gender.name,
                heightCm = heightCm.toDouble(),
                classification = inferenceValue.status.name,
                screenedAt = screenedAt,
                locationSource = locationSource,
                latitude = latitude,
                longitude = longitude,
                manualRegionCode = manualRegionCode,
            )
        } catch (e: Exception) {
            return AppResult.Failure(PerformScreeningError.SaveFailed(e))
        }

        // Trigger one-time sync di background setelah penyimpanan lokal berhasil
        syncTrigger.triggerOneTimeSync()

        return AppResult.Success(createdScreening)
    }

    private data class LocationData(
        val source: String,
        val latitude: Double?,
        val longitude: Double?,
        val manualRegionCode: String?,
    )

    private companion object {
        const val RECORD_STATUS_ACTIVE = "ACTIVE"
        const val LOCATION_SOURCE_GPS = "GPS"
        const val LOCATION_SOURCE_MANUAL = "MANUAL"
        const val REGION_LEVEL_VILLAGE = "VILLAGE"

        const val MIN_AGE_MONTHS = 0
        const val MAX_AGE_MONTHS = 60

        const val MIN_TRAINING_HEIGHT_CM = 40.0f
        const val MAX_TRAINING_HEIGHT_CM = 128.0f
    }
}
