package com.stature.app.feature.screening.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetScreeningDetailUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/**
 * ViewModel untuk layar Detail Riwayat Skrining Antropometri.
 */
@HiltViewModel
class ScreeningDetailViewModel @Inject constructor(
    private val getScreeningDetailUseCase: GetScreeningDetailUseCase,
    private val getChildDetailUseCase: GetChildDetailUseCase,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val screeningIdArg: String = checkNotNull(savedStateHandle.get<String>("screeningId"))

    private val _uiState = MutableStateFlow(ScreeningDetailUiState(screeningId = screeningIdArg))
    val uiState: StateFlow<ScreeningDetailUiState> = _uiState.asStateFlow()

    init {
        loadScreeningDetail()
    }

    private fun loadScreeningDetail() {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoading = true) }

            val screening = getScreeningDetailUseCase(screeningIdArg)
            if (screening == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isNotFound = true,
                        errorMessage = "Catatan riwayat skrining tidak ditemukan.",
                    )
                }
                return@launch
            }

            val child = getChildDetailUseCase(screening.childId).firstOrNull()
            val childName = child?.name ?: "Anak"
            val isChildInactive = child?.recordStatus.equals("INACTIVE", ignoreCase = true)

            val screenedAtFormatted = formatScreenedAt(screening.screenedAt)
            val locationNameText = resolveLocationNameText(
                locationSource = screening.locationSource,
                latitude = screening.latitude,
                longitude = screening.longitude,
                manualRegionCode = screening.manualRegionCode,
            )

            val syncStatusText = when (screening.syncStatus) {
                "PENDING" -> "Menunggu dikirim"
                "SYNCING" -> "Mengirim…"
                "SYNCED" -> "Terkirim"
                "FAILED" -> "Gagal dikirim"
                else -> screening.syncStatus
            }

            val lastSyncErrorToDisplay = if (screening.syncStatus == "FAILED") {
                screening.lastSyncError
            } else {
                null
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    isNotFound = false,
                    childId = screening.childId,
                    childName = childName,
                    gender = screening.gender,
                    ageMonths = screening.ageMonths,
                    ageText = "${screening.ageMonths} bulan",
                    heightCm = screening.heightCm,
                    heightCmText = "%.1f cm".format(Locale.forLanguageTag("id-ID"), screening.heightCm),
                    classification = screening.classification,
                    screenedAtFormatted = screenedAtFormatted,
                    locationSource = screening.locationSource,
                    locationNameText = locationNameText,
                    syncStatusRaw = screening.syncStatus,
                    syncStatusText = syncStatusText,
                    lastSyncError = lastSyncErrorToDisplay,
                    syncAttemptCount = screening.syncAttemptCount,
                    isChildInactive = isChildInactive,
                )
            }
        }
    }

    private suspend fun resolveLocationNameText(
        locationSource: String,
        latitude: Double?,
        longitude: Double?,
        manualRegionCode: String?,
    ): String {
        return when (locationSource) {
            "MANUAL" -> if (!manualRegionCode.isNullOrBlank()) resolveRegion3Levels(manualRegionCode) else "Wilayah Manual"
            "GPS" -> "Lokasi otomatis"
            else -> "Wilayah Manual"
        }
    }

    private suspend fun resolveRegion3Levels(villageCode: String): String {
        val village = administrativeRegionRepository.getRegionByCode(villageCode) ?: return villageCode
        val district = village.parentCode?.let { administrativeRegionRepository.getRegionByCode(it) }
        val regency = district?.parentCode?.let { administrativeRegionRepository.getRegionByCode(it) }

        val villageName = if (village.regionName.startsWith("Kel") || village.regionName.startsWith("Desa")) {
            village.regionName
        } else {
            "Kel. ${village.regionName}"
        }
        val districtName = if (district?.regionName?.startsWith("Kec") == true) {
            district.regionName
        } else if (district != null) {
            "Kec. ${district.regionName}"
        } else null
        val regencyName = regency?.regionName

        val parts = listOfNotNull(villageName, districtName, regencyName)
        return if (parts.isNotEmpty()) parts.joinToString(", ") else villageCode
    }

    private fun formatScreenedAt(isoUtc: String): String {
        if (isoUtc.isBlank()) return ""
        return try {
            val instant = Instant.parse(isoUtc)
            val zdt = instant.atZone(ZoneId.of("Asia/Jakarta"))
            val formatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", Locale.forLanguageTag("id-ID"))
            zdt.format(formatter)
        } catch (_: Exception) {
            isoUtc
        }
    }
}
