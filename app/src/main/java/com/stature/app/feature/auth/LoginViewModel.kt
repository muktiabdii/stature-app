package com.stature.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stature.app.R
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.usecase.CheckSessionUseCase
import com.stature.app.domain.usecase.LoginUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel untuk layar login, konfirmasi pergantian akun (Checkpoint 7.2C),
 * dan konfirmasi perubahan wilayah kerja akun sama (Checkpoint 7.2C.1 / OF-19).
 *
 * Tidak menyimpan password maupun access token calon pengguna secara persisten.
 */
@HiltViewModel
class LoginViewModel @Inject constructor(
    private val loginUseCase: LoginUseCase,
    private val authRepository: AuthRepository,
    private val checkSessionUseCase: CheckSessionUseCase,
    private val dispatchers: CoroutineDispatchers,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onEmailChange(value: String) {
        _uiState.update {
            it.copy(
                email = value,
                loginError = null,
                accountSwitchBlockedUnsyncedCount = 0,
                accountSwitchBlockedHasUnresolvedConflict = false,
                emailErrorRes = null,
            )
        }
    }

    fun onPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                password = value,
                loginError = null,
                accountSwitchBlockedUnsyncedCount = 0,
                accountSwitchBlockedHasUnresolvedConflict = false,
                passwordErrorRes = null,
            )
        }
    }

    fun checkSession() {
        val state = _uiState.value
        if (state.sessionCheckResult != null || state.isLoading || state.isSwitchingAccount || state.isChangingWorkRegion) return

        viewModelScope.launch(dispatchers.io) {
            _uiState.update { it.copy(isLoading = true) }
            val status = checkSessionUseCase()
            _uiState.update { it.copy(isLoading = false, sessionCheckResult = status) }
        }
    }

    fun login() {
        val state = _uiState.value
        if (state.isLoading || state.isSwitchingAccount || state.isChangingWorkRegion) return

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
                    accountSwitchBlockedUnsyncedCount = 0,
                    accountSwitchBlockedHasUnresolvedConflict = false,
                    pendingAccountSwitchConfirmationId = null,
                    pendingWorkRegionChangeConfirmationId = null,
                    emailErrorRes = null,
                    passwordErrorRes = null,
                )
            }

            when (val result = loginUseCase(state.email, state.password)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoading = false, loginSuccess = true) }
                }
                is AppResult.Failure -> {
                    applyLoginFailure(result.error)
                }
            }
        }
    }

    fun onConfirmAccountSwitch() {
        val state = _uiState.value
        val confirmationId = state.pendingAccountSwitchConfirmationId ?: return
        if (state.isSwitchingAccount || state.isChangingWorkRegion) return

        _uiState.update { it.copy(isSwitchingAccount = true) }
        viewModelScope.launch(dispatchers.io) {
            try {
                when (val result = authRepository.confirmAccountSwitch(confirmationId)) {
                    is AppResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isSwitchingAccount = false,
                                pendingAccountSwitchConfirmationId = null,
                                loginError = null,
                                loginSuccess = true,
                            )
                        }
                    }
                    is AppResult.Failure -> {
                        applyLoginFailure(result.error)
                    }
                }
            } catch (ce: CancellationException) {
                _uiState.update {
                    it.copy(
                        isSwitchingAccount = false,
                        pendingAccountSwitchConfirmationId = null,
                    )
                }
                throw ce
            }
        }
    }

    fun onDismissAccountSwitchDialog() {
        val state = _uiState.value
        if (state.isSwitchingAccount) return
        state.pendingAccountSwitchConfirmationId?.let(authRepository::cancelAccountSwitch)
        _uiState.update { it.copy(pendingAccountSwitchConfirmationId = null) }
    }

    fun onConfirmWorkRegionChange() {
        val state = _uiState.value
        val confirmationId = state.pendingWorkRegionChangeConfirmationId ?: return
        if (state.isChangingWorkRegion || state.isSwitchingAccount) return

        _uiState.update { it.copy(isChangingWorkRegion = true) }
        viewModelScope.launch(dispatchers.io) {
            try {
                when (val result = authRepository.confirmWorkRegionChange(confirmationId)) {
                    is AppResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isChangingWorkRegion = false,
                                pendingWorkRegionChangeConfirmationId = null,
                                loginError = null,
                                loginSuccess = true,
                            )
                        }
                    }
                    is AppResult.Failure -> {
                        applyLoginFailure(result.error)
                    }
                }
            } catch (ce: CancellationException) {
                _uiState.update {
                    it.copy(
                        isChangingWorkRegion = false,
                        pendingWorkRegionChangeConfirmationId = null,
                    )
                }
                throw ce
            }
        }
    }

    fun onDismissWorkRegionChangeDialog() {
        val state = _uiState.value
        if (state.isChangingWorkRegion) return
        state.pendingWorkRegionChangeConfirmationId?.let(authRepository::cancelWorkRegionChange)
        _uiState.update { it.copy(pendingWorkRegionChangeConfirmationId = null) }
    }

    fun onLoginSuccessConsumed() {
        _uiState.update { it.copy(loginSuccess = false) }
    }

    private fun applyLoginFailure(error: LoginError) {
        when (error) {
            is LoginError.AccountSwitchConfirmationRequired -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSwitchingAccount = false,
                        isChangingWorkRegion = false,
                        loginError = null,
                        pendingAccountSwitchConfirmationId = error.confirmationId,
                        pendingWorkRegionChangeConfirmationId = null,
                    )
                }
            }
            is LoginError.AccountSwitchBlocked -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSwitchingAccount = false,
                        isChangingWorkRegion = false,
                        pendingAccountSwitchConfirmationId = null,
                        pendingWorkRegionChangeConfirmationId = null,
                        loginError = LoginErrorMessage.ACCOUNT_SWITCH_BLOCKED,
                        accountSwitchBlockedUnsyncedCount = error.unsyncedCount,
                        accountSwitchBlockedHasUnresolvedConflict = error.hasUnresolvedConflictSnapshot,
                    )
                }
            }
            is LoginError.WorkRegionChangeConfirmationRequired -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSwitchingAccount = false,
                        isChangingWorkRegion = false,
                        loginError = null,
                        pendingAccountSwitchConfirmationId = null,
                        pendingWorkRegionChangeConfirmationId = error.confirmationId,
                    )
                }
            }
            is LoginError.WorkRegionChangeBlocked -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSwitchingAccount = false,
                        isChangingWorkRegion = false,
                        pendingAccountSwitchConfirmationId = null,
                        pendingWorkRegionChangeConfirmationId = null,
                        loginError = LoginErrorMessage.WORK_REGION_CHANGE_BLOCKED,
                        accountSwitchBlockedUnsyncedCount = error.unsyncedCount,
                        accountSwitchBlockedHasUnresolvedConflict = error.hasUnresolvedConflictSnapshot,
                    )
                }
            }
            else -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSwitchingAccount = false,
                        isChangingWorkRegion = false,
                        pendingAccountSwitchConfirmationId = null,
                        pendingWorkRegionChangeConfirmationId = null,
                        loginError = error.toErrorMessage(),
                    )
                }
            }
        }
    }
}

private fun LoginError.toErrorMessage(): LoginErrorMessage = when (this) {
    is LoginError.InvalidCredentials -> LoginErrorMessage.INVALID_CREDENTIALS
    is LoginError.AccountNotAllowed -> LoginErrorMessage.ACCOUNT_NOT_ALLOWED
    is LoginError.NoConnectivity -> LoginErrorMessage.NO_CONNECTIVITY
    is LoginError.Timeout -> LoginErrorMessage.TIMEOUT
    is LoginError.ServerError -> LoginErrorMessage.SERVER_ERROR
    is LoginError.SessionRecoveryPending -> LoginErrorMessage.SESSION_RECOVERY_PENDING
    is LoginError.AccountSwitchBlocked -> LoginErrorMessage.ACCOUNT_SWITCH_BLOCKED
    is LoginError.AccountSwitchConfirmationRequired -> LoginErrorMessage.SESSION_RECOVERY_PENDING
    is LoginError.WorkRegionChangeBlocked -> LoginErrorMessage.WORK_REGION_CHANGE_BLOCKED
    is LoginError.WorkRegionChangeConfirmationRequired -> LoginErrorMessage.SESSION_RECOVERY_PENDING
    is LoginError.UnverifiedLegacyData -> LoginErrorMessage.UNVERIFIED_LEGACY_DATA
    is LoginError.Unknown -> LoginErrorMessage.UNKNOWN
}
