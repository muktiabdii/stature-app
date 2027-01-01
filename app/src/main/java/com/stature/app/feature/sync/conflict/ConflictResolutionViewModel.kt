package com.stature.app.feature.sync.conflict

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.PendingServerChange
import com.stature.app.domain.model.SessionStatus
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.PendingServerChangeRepository
import com.stature.app.domain.repository.ResolveConflictResult
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.ResolveChildConflictUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val SYNC_STATUS_CONFLICT = "CONFLICT"

/**
 * ViewModel untuk layar penyelesaian konflik OCC profil anak (Tahap 5.9).
 *
 * Mengobservasi data lokal dan snapshot server secara reaktif melalui repository existing,
 * serta mengeksekusi resolusi secara atomik melalui [ResolveChildConflictUseCase].
 * Tidak memicu push langsung ke server; WorkManager/SyncManager akan memproses antrean berikutnya.
 */
@HiltViewModel
class ConflictResolutionViewModel @Inject constructor(
    private val childRepository: ChildRepository,
    private val pendingServerChangeRepository: PendingServerChangeRepository,
    private val resolveChildConflictUseCase: ResolveChildConflictUseCase,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val dispatchers: CoroutineDispatchers,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val childIdArg: String = savedStateHandle.get<String>("childId").orEmpty()

    private val _uiState = MutableStateFlow(ConflictResolutionUiState())
    val uiState: StateFlow<ConflictResolutionUiState> = _uiState.asStateFlow()

    init {
        refreshSessionStatus()
        if (childIdArg.isBlank()) {
            _uiState.value = ConflictResolutionUiState(
                contentState = ConflictContentState.Error(ConflictResolutionError.ChildNotFound),
            )
        } else {
            observeConflictData()
        }
    }

    /**
     * Memperbarui status sesi pengguna saat layar dibuka atau kembali aktif.
     * Hanya `Expired` dan `Unauthenticated` yang memblokir aksi resolusi lokal.
     */
    fun refreshSessionStatus() {
        viewModelScope.launch(dispatchers.io) {
            val status = checkSessionUseCase()
            val isBlocked = status is SessionStatus.Expired || status is SessionStatus.Unauthenticated
            val isUnauthenticated = status is SessionStatus.Unauthenticated
            _uiState.update { current ->
                current.copy(
                    isSessionBlocked = isBlocked,
                    isSessionUnauthenticated = isUnauthenticated,
                    pendingConfirmation = if (isBlocked) null else current.pendingConfirmation,
                )
            }
        }
    }

    /**
     * Meminta dialog konfirmasi sebelum menjalankan opsi resolusi yang dipilih.
     */
    fun onOptionSelected(option: ConflictResolutionOption) {
        val current = _uiState.value
        if (current.contentState !is ConflictContentState.Ready) return
        if (current.isResolving || current.resolvedOption != null || current.isSessionBlocked) return

        _uiState.update {
            it.copy(
                pendingConfirmation = option,
                resolutionError = null,
            )
        }
    }

    /**
     * Membatalkan dialog konfirmasi tanpa mengubah data atau status konflik.
     */
    fun onDismissConfirmation() {
        if (_uiState.value.isResolving) return
        _uiState.update { it.copy(pendingConfirmation = null) }
    }

    /**
     * Menjalankan opsi resolusi setelah konfirmasi eksplisit dari pengguna.
     */
    fun onConfirmResolution() {
        val current = _uiState.value
        val option = current.pendingConfirmation ?: return
        if (current.contentState !is ConflictContentState.Ready) return
        if (current.isResolving || current.resolvedOption != null || current.isSessionBlocked) return

        _uiState.update {
            it.copy(
                pendingConfirmation = null,
                resolvingOption = option,
                resolutionError = null,
            )
        }

        viewModelScope.launch {
            val result = try {
                withContext(dispatchers.io) {
                    when (option) {
                        ConflictResolutionOption.USE_SERVER ->
                            resolveChildConflictUseCase.resolveUseServerData(childIdArg)
                        ConflictResolutionOption.KEEP_LOCAL ->
                            resolveChildConflictUseCase.resolveReapplyLocalData(childIdArg)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                handleUnexpectedResolutionError(e)
                return@launch
            }

            handleResolutionResult(option = option, result = result)
        }
    }

    /**
     * Menandai event navigasi sukses telah dikonsumsi oleh UI.
     */
    fun onResolutionSuccessConsumed() {
        _uiState.update { it.copy(resolvedOption = null) }
    }

    private fun observeConflictData() {
        viewModelScope.launch {
            combine(
                childRepository.observeChildById(childIdArg),
                pendingServerChangeRepository.observePendingChangeByChildId(childIdArg),
            ) { child, snapshot ->
                evaluateContentState(child = child, snapshot = snapshot)
            }
                .flowOn(dispatchers.io)
                .catch { e ->
                    _uiState.update { current ->
                        if (current.isResolving || current.resolvedOption != null) {
                            current
                        } else {
                            current.copy(
                                contentState = ConflictContentState.Error(
                                    ConflictResolutionError.UnexpectedError(e.localizedMessage),
                                ),
                                pendingConfirmation = null,
                            )
                        }
                    }
                }
                .collect { nextContentState ->
                    _uiState.update { current ->
                        // Jangan menampilkan kilasan error NotInConflict saat transaksi resolusi sedang berjalan
                        // atau baru saja selesai dan sedang menunggu navigasi kembali.
                        if (current.isResolving || current.resolvedOption != null) {
                            current
                        } else {
                            val clearDialog = nextContentState !is ConflictContentState.Ready
                            current.copy(
                                contentState = nextContentState,
                                pendingConfirmation = if (clearDialog) null else current.pendingConfirmation,
                            )
                        }
                    }
                }
        }
    }

    private fun evaluateContentState(
        child: Child?,
        snapshot: PendingServerChange?,
    ): ConflictContentState {
        if (child == null) {
            return ConflictContentState.Error(ConflictResolutionError.ChildNotFound)
        }
        if (!child.syncStatus.equals(SYNC_STATUS_CONFLICT, ignoreCase = true)) {
            return ConflictContentState.Error(ConflictResolutionError.NotInConflict)
        }
        if (snapshot == null) {
            return ConflictContentState.Error(ConflictResolutionError.SnapshotNotFound)
        }
        if (snapshot.childId != child.childId) {
            return ConflictContentState.Error(
                ConflictResolutionError.InvalidSnapshot("Snapshot childId tidak cocok dengan profil lokal."),
            )
        }
        val serverVersion = snapshot.serverVersion
        if (serverVersion == null || serverVersion <= 0L) {
            return ConflictContentState.Error(
                ConflictResolutionError.InvalidSnapshot("Versi server snapshot tidak valid."),
            )
        }
        return ConflictContentState.Ready(
            data = ConflictData(
                localChild = child,
                serverSnapshot = snapshot,
            ),
        )
    }

    private fun handleResolutionResult(
        option: ConflictResolutionOption,
        result: ResolveConflictResult,
    ) {
        when (result) {
            ResolveConflictResult.Success -> {
                _uiState.update {
                    it.copy(
                        resolvingOption = null,
                        resolutionError = null,
                        resolvedOption = option,
                    )
                }
            }

            ResolveConflictResult.ChildNotFound -> {
                applyResolutionError(ConflictResolutionError.ChildNotFound, replaceContent = true)
            }

            ResolveConflictResult.NotInConflict -> {
                applyResolutionError(ConflictResolutionError.NotInConflict, replaceContent = true)
            }

            ResolveConflictResult.SnapshotNotFound -> {
                applyResolutionError(ConflictResolutionError.SnapshotNotFound, replaceContent = true)
            }

            is ResolveConflictResult.InvalidSnapshot -> {
                applyResolutionError(
                    ConflictResolutionError.InvalidSnapshot(result.reason),
                    replaceContent = true,
                )
            }

            ResolveConflictResult.UserNotAuthenticated -> {
                _uiState.update { current ->
                    current.copy(
                        isSessionBlocked = true,
                        resolvingOption = null,
                        pendingConfirmation = null,
                        resolutionError = ConflictResolutionError.SessionInvalid,
                    )
                }
            }
        }
    }

    private fun handleUnexpectedResolutionError(error: Exception) {
        applyResolutionError(
            error = ConflictResolutionError.UnexpectedError(error.localizedMessage),
            replaceContent = false,
        )
    }

    private fun applyResolutionError(
        error: ConflictResolutionError,
        replaceContent: Boolean,
    ) {
        _uiState.update { current ->
            current.copy(
                contentState = if (replaceContent) {
                    ConflictContentState.Error(error)
                } else {
                    current.contentState
                },
                resolvingOption = null,
                pendingConfirmation = null,
                resolutionError = error,
            )
        }
    }
}
