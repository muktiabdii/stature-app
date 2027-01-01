package com.stature.app.feature.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.textfield.StaturePasswordField
import com.stature.app.core.ui.components.textfield.StatureTextField
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.domain.model.SessionStatus
import com.stature.app.feature.auth.components.AppLogoHeader

/**
 * Layar login Stature.
 *
 * Callback:
 * - [onLoginSuccess]: dipanggil tepat sekali setelah login berhasil. Caller
 *   bertanggung jawab melakukan navigasi.
 * - [onSessionActive]: dipanggil jika sesi sudah aktif ([SessionStatus.Active])
 *   atau dalam masa tenggang ([SessionStatus.OfflineGracePeriod]). Caller
 *   bertanggung jawab melakukan navigasi.
 *
 * Screen memanggil [LoginViewModel.checkSession] satu kali saat pertama tampil.
 * Jika sessionCheckResult null (belum selesai diperiksa), tidak ada form yang
 * ditampilkan — hanya loading indicator.
 */
@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onSessionActive: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Periksa sesi saat pertama kali tampil
    LaunchedEffect(Unit) {
        viewModel.checkSession()
    }

    // Tangani loginSuccess sebagai one-time event
    LaunchedEffect(uiState.loginSuccess) {
        if (uiState.loginSuccess) {
            onLoginSuccess()
            viewModel.onLoginSuccessConsumed()
        }
    }

    // Tangani sesi aktif atau grace period
    LaunchedEffect(uiState.sessionCheckResult) {
        when (uiState.sessionCheckResult) {
            is SessionStatus.Active,
            is SessionStatus.OfflineGracePeriod,
            -> {
                onSessionActive()
            }
            else -> Unit
        }
    }

    LoginScreenContent(
        uiState = uiState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onLoginClick = viewModel::login,
        modifier = modifier,
    )
}

@Composable
private fun LoginScreenContent(
    uiState: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current

    // Tentukan banner yang perlu ditampilkan berdasarkan state
    val banner: LoginBanner? = when (uiState.loginError) {
        LoginErrorMessage.NO_CONNECTIVITY -> LoginBanner.Offline
        LoginErrorMessage.TIMEOUT -> LoginBanner.Timeout
        LoginErrorMessage.ACCOUNT_NOT_ALLOWED -> LoginBanner.InactiveAccount
        LoginErrorMessage.SERVER_ERROR -> LoginBanner.ServerError
        LoginErrorMessage.UNKNOWN -> LoginBanner.Unknown
        else -> null
    }

    val buttonEnabled = !uiState.isLoading
    val emailErrorRes = uiState.emailErrorRes
    val passwordErrorRes = uiState.passwordErrorRes
        ?: if (uiState.loginError == LoginErrorMessage.INVALID_CREDENTIALS) {
            R.string.login_error_invalid_credentials
        } else {
            null
        }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
        ) {
            // Form Utama: Scrollable & merespons keyboard via imePadding()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                Spacer(Modifier.height(50.dp))

                // ── Header: logo + nama app ───────────────────────────────────────
                AppLogoHeader()

                Spacer(Modifier.height(24.dp))

                // ── Banner kondisional ────────────────────────────────────────────
                if (banner != null) {
                    StatureBanner(
                        message = stringResource(
                            when (banner) {
                                LoginBanner.Offline -> R.string.login_banner_offline
                                LoginBanner.Timeout -> R.string.login_error_timeout
                                LoginBanner.InactiveAccount -> R.string.login_banner_inactive_account
                                LoginBanner.ServerError -> R.string.login_error_server_error
                                LoginBanner.Unknown -> R.string.login_error_unknown
                            }
                        ),
                        type = when (banner) {
                            LoginBanner.Offline -> StatureBannerType.Info
                            LoginBanner.Timeout,
                            LoginBanner.InactiveAccount,
                            LoginBanner.ServerError,
                            LoginBanner.Unknown,
                            -> StatureBannerType.Error
                        },
                    )
                    Spacer(Modifier.height(20.dp))
                }

                // ── Judul ─────────────────────────────────────────────────────────
                Text(
                    text = stringResource(R.string.login_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.login_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )

                Spacer(Modifier.height(28.dp))

                // ── Field Email ───────────────────────────────────────────────────
                StatureTextField(
                    value = uiState.email,
                    onValueChange = onEmailChange,
                    label = stringResource(R.string.login_label_email),
                    placeholder = stringResource(R.string.login_placeholder_email),
                    isError = emailErrorRes != null,
                    errorMessage = emailErrorRes?.let { stringResource(it) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                )

                Spacer(Modifier.height(16.dp))

                // ── Field Kata sandi ──────────────────────────────────────────────
                StaturePasswordField(
                    value = uiState.password,
                    onValueChange = onPasswordChange,
                    label = stringResource(R.string.login_label_password),
                    placeholder = stringResource(R.string.login_placeholder_password),
                    isError = passwordErrorRes != null,
                    errorMessage = passwordErrorRes?.let { stringResource(it) },
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onLoginClick()
                        },
                    ),
                )

                Spacer(Modifier.height(24.dp))

                // ── Tombol Masuk ──────────────────────────────────────────────────
                StaturePrimaryButton(
                    text = stringResource(R.string.login_button),
                    onClick = {
                        focusManager.clearFocus()
                        onLoginClick()
                    },
                    enabled = buttonEnabled,
                    isLoading = uiState.isLoading,
                    loadingText = stringResource(R.string.login_button_loading),
                )

                // Memberi ruang ekstra di bagian bawah scroll form agar tidak tertutup footer saat tidak ada keyboard
                Spacer(Modifier.height(100.dp))
            }

            // ── Footer "Belum punya akun": Tetap menempel di bawah layar (diluar imePadding) ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.login_no_account_line1),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.login_no_account_line2),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

// ── Banner Type ───────────────────────────────────────────────────────────────

private enum class LoginBanner { Offline, Timeout, InactiveAccount, ServerError, Unknown }

// ── Preview ───────────────────────────────────────────────────────────────────

@Preview(showBackground = true, showSystemUi = true, name = "Login - Default")
@Composable
private fun LoginScreenDefaultPreview() {
    StatureTheme {
        LoginScreenContent(
            uiState = LoginUiState(),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Login - Loading")
@Composable
private fun LoginScreenLoadingPreview() {
    StatureTheme {
        LoginScreenContent(
            uiState = LoginUiState(
                email = "sari.wulandari@contoh.id",
                password = "password123",
                isLoading = true,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Login - Invalid Credentials")
@Composable
private fun LoginScreenInvalidCredsPreview() {
    StatureTheme {
        LoginScreenContent(
            uiState = LoginUiState(
                email = "sari.wulandari@contoh.id",
                password = "salah",
                loginError = LoginErrorMessage.INVALID_CREDENTIALS,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Login - Offline")
@Composable
private fun LoginScreenOfflinePreview() {
    StatureTheme {
        LoginScreenContent(
            uiState = LoginUiState(
                email = "sari.wulandari@contoh.id",
                password = "password123",
                loginError = LoginErrorMessage.NO_CONNECTIVITY,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Login - Inactive Account")
@Composable
private fun LoginScreenInactiveAccountPreview() {
    StatureTheme {
        LoginScreenContent(
            uiState = LoginUiState(
                email = "sari.wulandari@contoh.id",
                password = "password123",
                loginError = LoginErrorMessage.ACCOUNT_NOT_ALLOWED,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
        )
    }
}
