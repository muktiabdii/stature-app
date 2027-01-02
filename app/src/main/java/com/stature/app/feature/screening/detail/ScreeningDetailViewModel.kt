package com.stature.app.feature.screening.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.R
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.ui.components.sync.SYNC_ERROR_RETRY_EXHAUSTED
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.model.canAccessApi
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.session.SessionCommitGate
import com.stature.app.domain.sync.ConnectivityObserver
import com.stature.app.domain.sync.SyncTrigger
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.GetChildDetailUseCase
import com.stature.app.domain.usecase.GetScreeningDetailUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val screeningRepository: ScreeningRepository,
    private val connectivityObserver: ConnectivityObserver,
    private val syncTrigger: SyncTrigger,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val sessionRepository: SessionRepository,
    private val commitGate: SessionCommitGate,
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val screeningIdArg: String = checkNotNull(savedStateHandle.get<String>("screeningId"))

    private val _uiState = MutableStateFlow(ScreeningDetailUiState(screeningId = screeningIdArg))
    val uiState: StateFlow<ScreeningDetailUiState> = _uiState.asStateFlow()

    init {
        refreshSessionStatus()
        observeConnectivity()
        loadScreeningDetail()
    }

    /**
     * Memperbarui evaluasi status sesi untuk mengontrol aksi retry pengiriman manual.
     */
    fun refreshSessionStatus() {
        viewModelScope.launch(dispatchers.io) {
            val snapshot = sessionRepository.readSessionSnapshot()
            if (snapshot.isTransitionInProgress ||
                snapshot.hasCorruptedCredentials ||
                snapshot.hasWorkRegionMismatch
            ) {
                applySessionStatus(SessionStatus.Unauthenticated)
            } else {
                applySessionStatus(checkSessionUseCase())
            }
        }
    }

    private fun applySessionStatus(status: SessionStatus) {
        _uiState.update {
            it.copy(
                canAccessSyncApi = status.canAccessApi,
                isSessionBlocked = status is SessionStatus.Expired || status is SessionStatus.Unauthenticated,
                isSessionUnauthenticated = status is SessionStatus.Unauthenticated,
            )
        }
    }

    private fun observeConnectivity() {
        viewModelScope.launch {
            connectivityObserver.isOnline
                .catch { /* Pertahankan status konektivitas terakhir bila stream bermasalah */ }
                .collect { online ->
                    _uiState.update { it.copy(isOnline = online) }
                }
        }
    }

    fun loadScreeningDetail() {
        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoading = true, errorMessageRes = null, hasRetryError = false) }
            try {
                val screening = getScreeningDetailUseCase(screeningIdArg)
                if (screening == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isNotFound = true,
                            errorMessageRes = null,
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
                    manualRegionCode = screening.manualRegionCode,
                )

                val lastSyncErrorToDisplay = if (screening.syncStatus.equals("FAILED", ignoreCase = true)) {
                    screening.lastSyncError
                } else {
                    null
                }

                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isNotFound = false,
                        errorMessageRes = null,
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
                        syncStatusRaw = screening.syncStatus.uppercase(),
                        lastSyncError = lastSyncErrorToDisplay,
                        syncAttemptCount = screening.syncAttemptCount,
                        isChildInactive = isChildInactive,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isNotFound = false,
                        errorMessageRes = R.string.screening_detail_load_error,
                    )
                }
            }
        }
    }

    /**
     * Menjadwalkan ulang pengiriman skrining gagal khusus untuk `RETRY_EXHAUSTED`,
     * menggunakan mekanisme `resetFailedScreeningForRetry` dan [SyncTrigger] yang sama
     * seperti layar Kirim Data (`SyncViewModel`).
     */
    fun onRetrySyncClick() {
        val current = _uiState.value
        if (!current.isOnline || current.isRetrying || !current.canAccessSyncApi) return
        if (!current.syncStatusRaw.equals("FAILED", ignoreCase = true)) return
        if (current.lastSyncError?.trim()?.uppercase() != SYNC_ERROR_RETRY_EXHAUSTED) return

        _uiState.update { it.copy(isRetrying = true, hasRetryError = false) }

        viewModelScope.launch {
            val initialSnapshot = withContext(dispatchers.io) { sessionRepository.readSessionSnapshot() }
            if (initialSnapshot.isTransitionInProgress ||
                initialSnapshot.hasCorruptedCredentials ||
                initialSnapshot.hasWorkRegionMismatch
            ) {
                applySessionStatus(SessionStatus.Unauthenticated)
                _uiState.update { it.copy(isRetrying = false) }
                return@launch
            }

            val gateResult = try {
                withContext(dispatchers.io) {
                    commitGate.withLock {
                        val currentSnapshot = sessionRepository.readSessionSnapshot()
                        if (currentSnapshot.isTransitionInProgress ||
                            currentSnapshot.hasCorruptedCredentials ||
                            currentSnapshot.hasWorkRegionMismatch ||
                            currentSnapshot.generation != initialSnapshot.generation
                        ) {
                            return@withLock RetryOutcome.SessionInvalid(SessionStatus.Unauthenticated)
                        }
                        val sessionStatus = checkSessionUseCase()
                        if (sessionStatus !is SessionStatus.Active ||
                            currentSnapshot.userId != sessionStatus.user.userId
                        ) {
                            return@withLock RetryOutcome.SessionInvalid(sessionStatus)
                        }
                        screeningRepository.resetFailedScreeningForRetry(current.screeningId)
                        RetryOutcome.ResetSucceeded
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: RuntimeException) {
                RetryOutcome.ResetFailed
            }

            when (gateResult) {
                is RetryOutcome.SessionInvalid -> {
                    applySessionStatus(gateResult.status)
                    _uiState.update { it.copy(isRetrying = false) }
                }
                is RetryOutcome.ResetFailed -> {
                    _uiState.update { it.copy(isRetrying = false, hasRetryError = true) }
                }
                is RetryOutcome.ResetSucceeded -> {
                    val postSnapshot = withContext(dispatchers.io) { sessionRepository.readSessionSnapshot() }
                    val enqueueSucceeded = if (!postSnapshot.isTransitionInProgress &&
                        !postSnapshot.hasWorkRegionMismatch &&
                        postSnapshot.generation == initialSnapshot.generation
                    ) {
                        try {
                            syncTrigger.triggerOneTimeSync()
                            true
                        } catch (_: RuntimeException) {
                            false
                        }
                    } else {
                        false
                    }

                    _uiState.update {
                        it.copy(
                            isRetrying = false,
                            syncStatusRaw = "PENDING",
                            lastSyncError = null,
                            syncAttemptCount = 0,
                            hasRetryError = !enqueueSucceeded,
                        )
                    }
                }
            }
        }
    }

    private sealed class RetryOutcome {
        data class SessionInvalid(val status: SessionStatus) : RetryOutcome()
        data object ResetFailed : RetryOutcome()
        data object ResetSucceeded : RetryOutcome()
    }

    private suspend fun resolveLocationNameText(
        locationSource: String,
        manualRegionCode: String?,
    ): String {
        return when {
            locationSource.equals("MANUAL", ignoreCase = true) && !manualRegionCode.isNullOrBlank() -> {
                val region = administrativeRegionRepository.resolveRegionHierarchy(manualRegionCode)
                "$region (Dipilih manual)"
            }
            locationSource.equals("MANUAL", ignoreCase = true) -> {
                "Dipilih manual"
            }
            else -> {
                "Lokasi GPS"
            }
        }
    }

    private fun formatScreenedAt(isoUtc: String): String {
        if (isoUtc.isBlank()) return "-"
        return try {
            val instant = Instant.parse(isoUtc)
            val zdt = instant.atZone(ZoneId.of("Asia/Jakarta"))
            val formatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", Locale.forLanguageTag("id-ID"))
            zdt.format(formatter)
        } catch (_: Exception) {
            "-"
        }
    }
}
