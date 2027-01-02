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
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.session.SessionCommitGate
import com.stature.app.domain.sync.SyncTrigger
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import javax.inject.Inject

/**
 * Use case utama untuk mengorkestrasi alur skrining stunting.
 *
 * Inferensi ONNX dijalankan di luar [SessionCommitGate]. Validasi ulang akhir
 * (status sesi, `sessionGeneration`, `userId`, tidak ada transisi maupun `work_region_mismatch`)
 * dan penulisan hasil skrining ke Room dijalankan atomik di dalam [SessionCommitGate]
 * (Checkpoint 7.2C.1 / OF-21).
 */
class PerformScreeningUseCase @Inject constructor(
    private val childRepository: ChildRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val sessionRepository: SessionRepository,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val screeningRepository: ScreeningRepository,
    private val stuntingClassifier: StuntingClassifier,
    private val syncTrigger: SyncTrigger,
    private val clock: AppClock,
    private val commitGate: SessionCommitGate,
) {

    suspend operator fun invoke(
        childId: String,
        heightCm: Float,
        locationInput: ScreeningLocationInput,
        confirmedHeightWarning: Boolean = false,
        customAgeMonths: Int? = null,
    ): AppResult<Screening, PerformScreeningError> {
        val nowInstant = clock.now()

        // 1. Tangkap generasi awal & validasi sesi (hanya Active dan OfflineGracePeriod, tanpa mismatch)
        val initialSnapshot = sessionRepository.readSessionSnapshot()
        if (initialSnapshot.isTransitionInProgress ||
            initialSnapshot.hasCorruptedCredentials ||
            initialSnapshot.hasWorkRegionMismatch
        ) {
            return AppResult.Failure(PerformScreeningError.UserNotAuthenticated)
        }

        val localUser = when (val sessionStatus = checkSessionUseCase()) {
            is SessionStatus.Active -> sessionStatus.user
            is SessionStatus.OfflineGracePeriod -> sessionStatus.user
            is SessionStatus.Expired,
            is SessionStatus.Unauthenticated,
            -> return AppResult.Failure(PerformScreeningError.UserNotAuthenticated)
        }
        if (initialSnapshot.userId != localUser.userId) {
            return AppResult.Failure(PerformScreeningError.UserNotAuthenticated)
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

        // 8. Jalankan StuntingClassifier DI LUAR SessionCommitGate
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

        // 8b & 9. Validasi ulang sesi terikat generasi + simpan skrining di dalam SessionCommitGate
        val screenedAt = nowInstant.toString()
        val commitOutcome = commitGate.withLock {
            val currentSnapshot = sessionRepository.readSessionSnapshot()
            if (currentSnapshot.isTransitionInProgress ||
                currentSnapshot.hasCorruptedCredentials ||
                currentSnapshot.hasWorkRegionMismatch ||
                currentSnapshot.generation != initialSnapshot.generation
            ) {
                return@withLock CommitOutcome.Unauthorized
            }

            val recheckedSession = checkSessionUseCase()
            val verifiedUser = when (recheckedSession) {
                is SessionStatus.Active -> recheckedSession.user
                is SessionStatus.OfflineGracePeriod -> recheckedSession.user
                is SessionStatus.Expired,
                is SessionStatus.Unauthenticated,
                -> return@withLock CommitOutcome.Unauthorized
            }
            if (currentSnapshot.userId != verifiedUser.userId || verifiedUser.userId != localUser.userId) {
                return@withLock CommitOutcome.Unauthorized
            }

            try {
                val created = screeningRepository.createScreening(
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
                CommitOutcome.Saved(created, recheckedSession)
            } catch (e: Exception) {
                CommitOutcome.SaveFailed(e)
            }
        }

        return when (commitOutcome) {
            is CommitOutcome.Unauthorized -> AppResult.Failure(PerformScreeningError.UserNotAuthenticated)
            is CommitOutcome.SaveFailed -> AppResult.Failure(PerformScreeningError.SaveFailed(commitOutcome.cause))
            is CommitOutcome.Saved -> {
                // Trigger one-time sync DI LUAR gate hanya jika sesi Active, tanpa mismatch, generasi sama (OF-09 & OF-21)
                val postSnapshot = sessionRepository.readSessionSnapshot()
                if (commitOutcome.sessionStatus is SessionStatus.Active &&
                    !postSnapshot.isTransitionInProgress &&
                    !postSnapshot.hasWorkRegionMismatch &&
                    postSnapshot.generation == initialSnapshot.generation
                ) {
                    syncTrigger.triggerOneTimeSync()
                }
                AppResult.Success(commitOutcome.screening)
            }
        }
    }

    private sealed class CommitOutcome {
        data object Unauthorized : CommitOutcome()
        data class SaveFailed(val cause: Exception) : CommitOutcome()
        data class Saved(
            val screening: Screening,
            val sessionStatus: SessionStatus,
        ) : CommitOutcome()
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
