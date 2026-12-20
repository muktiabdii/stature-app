package com.stature.app.feature.auth

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

private const val TAG = "StatureAuthNav"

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
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    // ── Input handlers ────────────────────────────────────────────────────────

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, loginError = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, loginError = null) }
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
            Log.d(TAG, "LoginViewModel: checkSession completed, status=$status")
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
        val validationError = validate(state.email, state.password)
        if (validationError != null) {
            _uiState.update { it.copy(loginError = validationError) }
            return
        }

        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoading = true, loginError = null) }

            when (val result = loginUseCase(state.email, state.password)) {
                is AppResult.Success -> {
                    Log.d(TAG, "LoginViewModel: loginUseCase succeeded, setting loginSuccess = true")
                    _uiState.update { it.copy(isLoading = false, loginSuccess = true) }
                }
                is AppResult.Failure -> {
                    Log.d(TAG, "LoginViewModel: loginUseCase failed with error ${result.error}")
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
        Log.d(TAG, "LoginViewModel: onLoginSuccessConsumed called")
        _uiState.update { it.copy(loginSuccess = false) }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * Validasi format dasar sebelum request dikirim.
     * Mengembalikan [LoginErrorMessage] jika gagal, null jika valid.
     */
    private fun validate(email: String, password: String): LoginErrorMessage? = when {
        email.isBlank() || !email.contains('@') -> LoginErrorMessage.INVALID_CREDENTIALS
        password.isBlank() -> LoginErrorMessage.INVALID_CREDENTIALS
        else -> null
    }
}

private fun LoginError.toErrorMessage(): LoginErrorMessage = when (this) {
    is LoginError.InvalidCredentials -> LoginErrorMessage.INVALID_CREDENTIALS
    is LoginError.AccountNotAllowed -> LoginErrorMessage.ACCOUNT_NOT_ALLOWED
    is LoginError.NoConnectivity -> LoginErrorMessage.NO_CONNECTIVITY
    is LoginError.Timeout -> LoginErrorMessage.TIMEOUT
    is LoginError.ServerError -> LoginErrorMessage.SERVER_ERROR
    is LoginError.Unknown -> LoginErrorMessage.UNKNOWN
}
