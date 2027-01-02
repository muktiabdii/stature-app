package com.stature.app.feature.auth.region

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.result.AppResult
import com.stature.app.core.common.util.awaitMinimumLoadingDuration
import com.stature.app.core.common.util.defaultMonotonicMillis
import com.stature.app.data.remote.api.NetworkError
import com.stature.app.domain.model.SessionAuthContext
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.usecase.SyncAdministrativeRegionsUseCase
import com.stature.app.domain.usecase.findValidAdministrativeRegion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "RegionSetupVM"
private const val REGION_SETUP_MIN_LOADING_DURATION_MS = 5_000L
private const val ESTIMATED_PROGRESS_MAX = 0.90f
private const val PROGRESS_TOTAL_STEPS = 50

/**
 * ViewModel untuk mengelola alur penyiapan data wilayah administratif (Fase 4.4.2, OF22, OF23, & OF23.1).
 *
 * Mengikat seluruh hasil unduhan dan publikasi [RegionSetupStatus.Success] pada
 * [SessionAuthContext] awal (`generation` + `userId`), melakukan validasi ulang sesi
 * setelah [awaitMinimumLoadingDuration], dan mencegah completion/navigasi stale atau ganda.
 */
@HiltViewModel
class RegionSetupViewModel @Inject constructor(
    private val syncAdministrativeRegionsUseCase: SyncAdministrativeRegionsUseCase,
    private val administrativeRegionRepository: AdministrativeRegionRepository,
    private val localUserRepository: LocalUserRepository,
    private val sessionRepository: SessionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegionSetupUiState())
    val uiState: StateFlow<RegionSetupUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null
    private var progressJob: Job? = null
    private var verifiedSessionContext: SessionAuthContext? = null
    private var isCompleting: Boolean = false
    internal var elapsedMillisProvider: () -> Long = ::defaultMonotonicMillis
    internal val isProgressJobActive: Boolean
        get() = progressJob?.isActive == true

    init {
        startRegionDownload()
    }

    fun startRegionDownload() {
        // Cegah request download ganda jika coroutine pengunduhan masih aktif
        if (downloadJob?.isActive == true) {
            return
        }

        val initialContext = captureEligibleSessionContext()
        if (initialContext == null) {
            verifiedSessionContext = null
            isCompleting = false
            _uiState.update {
                it.copy(
                    progress = 0.0f,
                    status = RegionSetupStatus.Error(kind = RegionSetupErrorKind.AUTH_ERROR),
                )
            }
            return
        }

        verifiedSessionContext = null
        isCompleting = false

        downloadJob = viewModelScope.launch {
            try {
                val startedAtMillis = elapsedMillisProvider()
                _uiState.update { it.copy(status = RegionSetupStatus.Loading, progress = 0.0f) }

                // Estimasi visual progres 0% -> 90% selama penyiapan (API tidak menyediakan progres aktual).
                progressJob?.cancel()
                progressJob = launch {
                    val stepDelay = REGION_SETUP_MIN_LOADING_DURATION_MS / PROGRESS_TOTAL_STEPS
                    val progressStep = ESTIMATED_PROGRESS_MAX / PROGRESS_TOTAL_STEPS

                    for (i in 1..PROGRESS_TOTAL_STEPS) {
                        delay(stepDelay)
                        _uiState.update { currentState ->
                            if (currentState.status is RegionSetupStatus.Loading) {
                                currentState.copy(
                                    progress = (i * progressStep).coerceAtMost(ESTIMATED_PROGRESS_MAX),
                                )
                            } else {
                                currentState
                            }
                        }
                    }
                }

                // HTTP & sync dijalankan TANPA menahan commit barrier di ViewModel
                val result = syncAdministrativeRegionsUseCase()
                val roomCount = administrativeRegionRepository.countRegions()

                when (result) {
                    is AppResult.Success -> {
                        val activeRegionName = resolveActiveRegionName()
                        if (activeRegionName != null) {
                            publishSuccessIfSessionValid(
                                expectedContext = initialContext,
                                startedAtMillis = startedAtMillis,
                                activeRegionName = activeRegionName,
                            )
                        } else {
                            emitError(RegionSetupErrorKind.REGION_MISSING)
                        }
                    }
                    is AppResult.Failure -> {
                        // Respons stale/unauthorized akibat perubahan sesi tidak boleh jatuh ke fallback Success (OF23).
                        if (result.error is NetworkError.Unauthorized || result.error is NetworkError.Forbidden) {
                            emitError(result.error.toRegionSetupErrorKind())
                            return@launch
                        }
                        val activeRegionName = resolveActiveRegionName()
                        if (roomCount > 0 && activeRegionName != null) {
                            publishSuccessIfSessionValid(
                                expectedContext = initialContext,
                                startedAtMillis = startedAtMillis,
                                activeRegionName = activeRegionName,
                            )
                        } else {
                            emitError(result.error.toRegionSetupErrorKind())
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "RegionSetupViewModel: exception in startRegionDownload()", e)
                emitError(RegionSetupErrorKind.UNKNOWN)
            } finally {
                progressJob?.cancel()
                progressJob = null
            }
        }
    }

    /**
     * Memvalidasi & mengunci satu kali completion tombol **Mulai** terhadap [SessionAuthContext]
     * yang menghasilkan [RegionSetupStatus.Success]. Mengembalikan `null` jika duplikat atau sesi berubah.
     */
    fun consumeAuthorizedCompletion(): SessionAuthContext? {
        if (isCompleting) return null
        if (_uiState.value.status !is RegionSetupStatus.Success) return null
        val context = verifiedSessionContext ?: return null
        if (!isSessionContextStillValid(context)) {
            verifiedSessionContext = null
            emitError(RegionSetupErrorKind.AUTH_ERROR)
            return null
        }
        isCompleting = true
        return context
    }

    /**
     * Mereset state completion ketika navigation/prerequisite guard menolak penyelesaian.
     */
    fun onCompletionRejected() {
        isCompleting = false
        verifiedSessionContext = null
        emitError(RegionSetupErrorKind.AUTH_ERROR)
    }

    private suspend fun publishSuccessIfSessionValid(
        expectedContext: SessionAuthContext,
        startedAtMillis: Long,
        activeRegionName: String,
    ) {
        // Loading delay selalu di luar lock/commit barrier
        awaitMinimumLoadingDuration(
            startedAtMillis = startedAtMillis,
            minimumDurationMillis = REGION_SETUP_MIN_LOADING_DURATION_MS,
            nowMillis = elapsedMillisProvider,
        )

        val localUser = localUserRepository.getLocalUser()
        if (!isSessionContextStillValid(expectedContext) ||
            (localUser != null && localUser.userId != expectedContext.userId)
        ) {
            emitError(RegionSetupErrorKind.AUTH_ERROR)
            return
        }

        progressJob?.cancel()
        verifiedSessionContext = expectedContext
        isCompleting = false
        _uiState.update {
            it.copy(
                progress = 1.0f,
                status = RegionSetupStatus.Success(activeRegionName = activeRegionName),
            )
        }
    }

    private fun emitError(kind: RegionSetupErrorKind) {
        progressJob?.cancel()
        verifiedSessionContext = null
        isCompleting = false
        _uiState.update {
            it.copy(
                progress = 0.0f,
                status = RegionSetupStatus.Error(kind = kind),
            )
        }
    }

    private fun captureEligibleSessionContext(): SessionAuthContext? {
        val snapshot = sessionRepository.readSessionSnapshot()
        if (snapshot.isTransitionInProgress ||
            snapshot.hasCorruptedCredentials ||
            snapshot.hasWorkRegionMismatch
        ) {
            return null
        }
        val userId = snapshot.userId?.takeIf { it.isNotBlank() } ?: return null
        return SessionAuthContext(generation = snapshot.generation, userId = userId)
    }

    private fun isSessionContextStillValid(expected: SessionAuthContext): Boolean {
        val snapshot = sessionRepository.readSessionSnapshot()
        return !snapshot.isTransitionInProgress &&
            !snapshot.hasCorruptedCredentials &&
            !snapshot.hasWorkRegionMismatch &&
            snapshot.generation == expected.generation &&
            snapshot.userId == expected.userId
    }

    private fun NetworkError.toRegionSetupErrorKind(): RegionSetupErrorKind = when (this) {
        is NetworkError.NoConnectivity -> RegionSetupErrorKind.NO_CONNECTIVITY
        is NetworkError.Timeout -> RegionSetupErrorKind.TIMEOUT
        is NetworkError.ServerError -> RegionSetupErrorKind.SERVER_ERROR
        is NetworkError.Unauthorized,
        is NetworkError.Forbidden,
        -> RegionSetupErrorKind.AUTH_ERROR
        is NetworkError.ClientError,
        is NetworkError.Unknown,
        -> RegionSetupErrorKind.UNKNOWN
    }

    private suspend fun resolveActiveRegionName(): String? {
        val user = localUserRepository.getLocalUser()
        val workRegionCode = user?.workRegionCode ?: return null

        val exact = administrativeRegionRepository.getRegionByCode(workRegionCode)
        val validRegion = findValidAdministrativeRegion(
            workRegionCode = workRegionCode,
            exact = exact,
            allRegions = { administrativeRegionRepository.getAllRegions() },
        ) ?: return null

        return validRegion.regionName.trim()
    }
}
