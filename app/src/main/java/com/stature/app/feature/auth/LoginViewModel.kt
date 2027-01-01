package com.stature.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.R
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.LoginUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel untuk layar login.
 *
 * Mengelola state form, loading, error, dan hasil pemeriksaan sesi.
 * Tidak menyimpan password secara persisten dan tidak mencatatnya ke log.
 *
 * Alur utama:
 * 1. UI memanggil [checkSession] saat layar pertama kali tampil.
 *    - Jika sesi aktif atau grace period → [LoginUiState.sessionCheckResult] diisi,
 *      UI dapat menavigasi tanpa menampilkan form.
 *    - Jika tidak ada sesi → form login ditampilkan.
 * 2. Pengguna mengisi email dan password via [onEmailChange] / [onPasswordChange].
 * 3. UI memanggil [login]; ViewModel memvalidasi input, menjalankan [LoginUseCase],
 *    lalu memperbarui state.
 *
 * [login] tidak dapat dijalankan ulang selama request sebelumnya masih berjalan
 * ([LoginUiState.isLoading] = true).
 */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val loginUseCase: LoginUseCase,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val syncScheduler: com.stature.app.data.sync.SyncScheduler,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    // ── Input handlers ────────────────────────────────────────────────────────

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, loginError = null, emailErrorRes = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, loginError = null, passwordErrorRes = null) }
    }

    // ── Session check ─────────────────────────────────────────────────────────

    /**
     * Memeriksa status sesi yang ada. Dipanggil oleh UI saat layar pertama kali
     * muncul untuk menentukan apakah form login perlu ditampilkan.
     *
     * Tidak dijalankan ulang jika pemeriksaan sudah selesai atau sedang loading.
     */
    fun checkSession() {
        if (_uiState.value.sessionCheckResult != null || _uiState.value.isLoading) return

        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoading = true) }
            val status = checkSessionUseCase()
            _uiState.update { it.copy(isLoading = false, sessionCheckResult = status) }
        }
    }

    // ── Login ─────────────────────────────────────────────────────────────────

    /**
     * Menjalankan proses login. Tidak melakukan apapun jika request sebelumnya
     * masih berlangsung.
     *
     * Validasi input dilakukan sebelum request dikirim:
     * - Email tidak boleh kosong dan harus mengandung '@'.
     * - Password tidak boleh kosong.
     *
     * Password tidak pernah dicatat ke log dalam kondisi apapun.
     */
    fun login() {
        if (_uiState.value.isLoading) return

        val state = _uiState.value
        val emailErrorRes = when {
            state.email.isBlank() -> R.string.login_error_email_required
            !state.email.contains('@') -> R.string.login_error_email_invalid
            else -> null
        }
        val passwordErrorRes = if (state.password.isBlank()) {
            R.string.login_error_password_required
        } else {
            null
        }
        if (emailErrorRes != null || passwordErrorRes != null) {
            _uiState.update {
                it.copy(
                    loginError = null,
                    emailErrorRes = emailErrorRes,
                    passwordErrorRes = passwordErrorRes,
                )
            }
            return
        }

        viewModelScope.launch(dispatchers.io) {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    loginError = null,
                    emailErrorRes = null,
                    passwordErrorRes = null,
                )
            }

            when (val result = loginUseCase(state.email, state.password)) {
                is AppResult.Success -> {
                    // Sesi Nakes aktif -> jadwalkan periodic sync & trigger one-time sync
                    syncScheduler.schedulePeriodicSync()
                    syncScheduler.triggerOneTimeSync()
                    _uiState.update { it.copy(isLoading = false, loginSuccess = true) }
                }
                is AppResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loginError = result.error.toErrorMessage(),
                        )
                    }
                }
            }
        }
    }

    /** Membersihkan loginSuccess setelah UI menangani navigasi. */
    fun onLoginSuccessConsumed() {
        _uiState.update { it.copy(loginSuccess = false) }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────
}

private fun LoginError.toErrorMessage(): LoginErrorMessage = when (this) {
    is LoginError.InvalidCredentials -> LoginErrorMessage.INVALID_CREDENTIALS
    is LoginError.AccountNotAllowed -> LoginErrorMessage.ACCOUNT_NOT_ALLOWED
    is LoginError.NoConnectivity -> LoginErrorMessage.NO_CONNECTIVITY
    is LoginError.Timeout -> LoginErrorMessage.TIMEOUT
    is LoginError.ServerError -> LoginErrorMessage.SERVER_ERROR
    is LoginError.Unknown -> LoginErrorMessage.UNKNOWN
}
