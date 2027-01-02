package com.stature.app.domain.usecase

import com.stature.app.domain.model.AdministrativeRegion
import com.stature.app.domain.model.SessionSnapshot
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.SessionRepository
import javax.inject.Inject

/**
 * Memeriksa apakah record wilayah administratif merupakan data master valid
 * (bukan baris placeholder atau nama kosong) untuk [workRegionCode] pengguna aktif.
 */
internal fun AdministrativeRegion.isValidForWorkRegion(workRegionCode: String): Boolean {
    val trimmedName = regionName.trim()
    return trimmedName.isNotEmpty() &&
        trimmedName != workRegionCode.trim() &&
        trimmedName != regionCode.trim()
}

/**
 * Mencari record wilayah master valid untuk [workRegionCode] (sumber tunggal validitas wilayah
 * yang digunakan bersama oleh `CheckOperationalSyncPrerequisiteUseCase`,
 * `SyncAdministrativeRegionsUseCase`, dan `RegionSetupViewModel` — OF22).
 */
internal suspend fun findValidAdministrativeRegion(
    workRegionCode: String,
    exact: AdministrativeRegion?,
    allRegions: suspend () -> List<AdministrativeRegion>,
): AdministrativeRegion? {
    val normalizedTarget = workRegionCode.trim()
    if (normalizedTarget.isEmpty()) return null
    if (exact != null && exact.isValidForWorkRegion(normalizedTarget)) {
        return exact
    }
    val cleanCode = normalizedTarget.replace(".", "")
    return allRegions().firstOrNull { region ->
        region.regionCode.trim().replace(".", "") == cleanCode &&
            region.isValidForWorkRegion(normalizedTarget)
    }
}

/**
 * Hasil pemeriksaan prasyarat sinkronisasi operasional (`push`/`pull` data anak & skrining).
 */
sealed class OperationalSyncPrerequisiteResult {
    data class Ready(val userId: String, val workRegionCode: String) : OperationalSyncPrerequisiteResult()
    data object SessionNotActive : OperationalSyncPrerequisiteResult()
    data object PrivacyConsentRequired : OperationalSyncPrerequisiteResult()
    data object RegionSetupRequired : OperationalSyncPrerequisiteResult()
    data object WorkRegionMismatch : OperationalSyncPrerequisiteResult()
}

/**
 * Sumber tunggal pemeriksaan kesiapan sinkronisasi operasional (OF-08, OF-10, OF-12, Section G).
 *
 * Membedakan secara tegas:
 * - Status sesi (`Active` wajib untuk akses API operasional)
 * - Privacy consent per akun (`userId`)
 * - Kesiapan wilayah kerja spesifik pengguna (bukan sekadar `regionCount > 1`)
 * - Ketidaksesuaian wilayah kerja pada akun yang sama (fail-closed)
 */
class CheckOperationalSyncPrerequisiteUseCase @Inject constructor(
    private val checkSessionUseCase: CheckSessionUseCase,
    private val getPrivacyConsentUseCase: GetPrivacyConsentUseCase,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val sessionRepository: SessionRepository,
) {
    suspend operator fun invoke(): OperationalSyncPrerequisiteResult {
        val status = checkSessionUseCase()
        val user = (status as? SessionStatus.Active)?.user
            ?: return OperationalSyncPrerequisiteResult.SessionNotActive

        if (!getPrivacyConsentUseCase(user.userId)) {
            return OperationalSyncPrerequisiteResult.PrivacyConsentRequired
        }

        if (!isRegionReadyForUser(user.workRegionCode)) {
            return OperationalSyncPrerequisiteResult.RegionSetupRequired
        }

        if (sessionRepository.readSessionSnapshot().hasWorkRegionMismatch) {
            return OperationalSyncPrerequisiteResult.WorkRegionMismatch
        }

        return OperationalSyncPrerequisiteResult.Ready(
            userId = user.userId,
            workRegionCode = user.workRegionCode,
        )
    }

    /**
     * Mengembalikan snapshot atomik metadata sesi saat ini (untuk validasi completion onboarding).
     */
    fun readSessionSnapshot(): SessionSnapshot =
        sessionRepository.readSessionSnapshot()

    /**
     * Memeriksa apakah terdapat flag `work_region_mismatch` aktif pada metadata sesi.
     */
    fun hasWorkRegionMismatch(): Boolean =
        sessionRepository.readSessionSnapshot().hasWorkRegionMismatch

    /**
     * Memeriksa apakah master data wilayah administratif benar-benar tersedia dan valid
     * untuk [workRegionCode] pengguna aktif (bukan sekadar baris placeholder login atau
     * keberadaan wilayah akun lain).
     */
    suspend fun isRegionReadyForUser(workRegionCode: String): Boolean {
        if (workRegionCode.isBlank()) return false
        val exact = administrativeRegionRepository.getRegionByCode(workRegionCode)
        return findValidAdministrativeRegion(
            workRegionCode = workRegionCode,
            exact = exact,
            allRegions = { administrativeRegionRepository.getAllRegions() },
        ) != null
    }
}
