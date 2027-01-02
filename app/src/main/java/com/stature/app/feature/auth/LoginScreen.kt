package com.stature.app.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.textfield.StaturePasswordField
import com.stature.app.core.ui.components.textfield.StatureTextField
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.ErrorContainer
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.OnErrorContainer
import com.stature.app.core.ui.theme.OnWarningContainer
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.SurfaceWhite
import com.stature.app.core.ui.theme.TealGreen
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.core.ui.theme.WarningContainer
import com.stature.app.domain.model.SessionStatus
import com.stature.app.feature.auth.components.AppLogoHeader

/**
 * Layar login Stature termasuk state blocker, kepemilikan tidak terverifikasi,
 * dan dialog konfirmasi pergantian akun (Checkpoint 7.2C).
 */
@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onSessionActive: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.checkSession()
    }

    LaunchedEffect(uiState.loginSuccess) {
        if (uiState.loginSuccess) {
            onLoginSuccess()
            viewModel.onLoginSuccessConsumed()
        }
    }

    LaunchedEffect(uiState.sessionCheckResult) {
        when (uiState.sessionCheckResult) {
            is SessionStatus.Active,
            is SessionStatus.OfflineGracePeriod,
            -> onSessionActive()
            else -> Unit
        }
    }

    LoginScreenContent(
        uiState = uiState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onLoginClick = viewModel::login,
        onConfirmAccountSwitch = viewModel::onConfirmAccountSwitch,
        onDismissAccountSwitchDialog = viewModel::onDismissAccountSwitchDialog,
        onConfirmWorkRegionChange = viewModel::onConfirmWorkRegionChange,
        onDismissWorkRegionChangeDialog = viewModel::onDismissWorkRegionChangeDialog,
        modifier = modifier,
    )
}

@Composable
private fun LoginScreenContent(
    uiState: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onLoginClick: () -> Unit,
    onConfirmAccountSwitch: () -> Unit,
    onDismissAccountSwitchDialog: () -> Unit,
    onConfirmWorkRegionChange: () -> Unit,
    onDismissWorkRegionChangeDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current

    val banner: LoginBanner? = when (uiState.loginError) {
        LoginErrorMessage.NO_CONNECTIVITY -> LoginBanner.Offline
        LoginErrorMessage.TIMEOUT -> LoginBanner.Timeout
        LoginErrorMessage.ACCOUNT_NOT_ALLOWED -> LoginBanner.InactiveAccount
        LoginErrorMessage.SERVER_ERROR -> LoginBanner.ServerError
        LoginErrorMessage.SESSION_RECOVERY_PENDING -> LoginBanner.SessionRecoveryPending
        LoginErrorMessage.ACCOUNT_SWITCH_BLOCKED -> LoginBanner.AccountSwitchBlocked
        LoginErrorMessage.WORK_REGION_CHANGE_BLOCKED -> LoginBanner.WorkRegionChangeBlocked
        LoginErrorMessage.UNVERIFIED_LEGACY_DATA -> LoginBanner.UnverifiedLegacyData
        LoginErrorMessage.UNKNOWN -> LoginBanner.Unknown
        else -> null
    }

    val buttonEnabled = !uiState.isLoading && !uiState.isSwitchingAccount && !uiState.isChangingWorkRegion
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                Spacer(Modifier.height(50.dp))

                AppLogoHeader()

                Spacer(Modifier.height(24.dp))

                when (banner) {
                    LoginBanner.AccountSwitchBlocked -> {
                        val message = if (
                            uiState.accountSwitchBlockedUnsyncedCount > 0 &&
                            !uiState.accountSwitchBlockedHasUnresolvedConflict
                        ) {
                            stringResource(
                                R.string.login_account_switch_blocked_count_message,
                                uiState.accountSwitchBlockedUnsyncedCount,
                            )
                        } else {
                            stringResource(R.string.login_account_switch_blocked_general_message)
                        }
                        AccountSecurityBanner(
                            title = stringResource(R.string.login_account_switch_blocked_title),
                            message = message,
                            containerColor = WarningContainer,
                            contentColor = OnWarningContainer,
                        )
                        Spacer(Modifier.height(20.dp))
                    }
                    LoginBanner.WorkRegionChangeBlocked -> {
                        AccountSecurityBanner(
                            title = stringResource(R.string.login_work_region_change_blocked_title),
                            message = stringResource(R.string.login_work_region_change_blocked_message),
                            containerColor = WarningContainer,
                            contentColor = OnWarningContainer,
                        )
                        Spacer(Modifier.height(20.dp))
                    }
                    LoginBanner.UnverifiedLegacyData -> {
                        AccountSecurityBanner(
                            title = stringResource(R.string.login_unknown_ownership_title),
                            message = stringResource(R.string.login_error_unverified_legacy_data),
                            containerColor = ErrorContainer,
                            contentColor = OnErrorContainer,
                        )
                        Spacer(Modifier.height(20.dp))
                    }
                    null -> Unit
                    else -> {
                        StatureBanner(
                            message = stringResource(
                                when (banner) {
                                    LoginBanner.Offline -> R.string.login_banner_offline
                                    LoginBanner.Timeout -> R.string.login_error_timeout
                                    LoginBanner.InactiveAccount -> R.string.login_banner_inactive_account
                                    LoginBanner.ServerError -> R.string.login_error_server_error
                                    LoginBanner.SessionRecoveryPending -> R.string.login_error_session_recovery_pending
                                    LoginBanner.Unknown -> R.string.login_error_unknown
                                    else -> R.string.login_error_unknown
                                },
                            ),
                            type = when (banner) {
                                LoginBanner.Offline -> StatureBannerType.Info
                                else -> StatureBannerType.Error
                            },
                        )
                        Spacer(Modifier.height(20.dp))
                    }
                }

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

                Spacer(Modifier.height(100.dp))
            }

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

    if (uiState.pendingAccountSwitchConfirmationId != null) {
        Dialog(
            onDismissRequest = onDismissAccountSwitchDialog,
            properties = DialogProperties(
                dismissOnBackPress = !uiState.isSwitchingAccount,
                dismissOnClickOutside = !uiState.isSwitchingAccount,
            ),
        ) {
            AccountSwitchConfirmationDialogContent(
                isSwitching = uiState.isSwitchingAccount,
                onConfirm = onConfirmAccountSwitch,
                onDismiss = onDismissAccountSwitchDialog,
            )
        }
    }

    if (uiState.pendingWorkRegionChangeConfirmationId != null) {
        Dialog(
            onDismissRequest = onDismissWorkRegionChangeDialog,
            properties = DialogProperties(
                dismissOnBackPress = !uiState.isChangingWorkRegion,
                dismissOnClickOutside = !uiState.isChangingWorkRegion,
            ),
        ) {
            WorkRegionChangeConfirmationDialogContent(
                isChanging = uiState.isChangingWorkRegion,
                onConfirm = onConfirmWorkRegionChange,
                onDismiss = onDismissWorkRegionChangeDialog,
            )
        }
    }
}

@Composable
private fun AccountSecurityBanner(
    title: String,
    message: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_warning_triangle),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor,
                )
            }
        }
    }
}

@Composable
internal fun AccountSwitchConfirmationDialogContent(
    isSwitching: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = SurfaceWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(WarningContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_warning_triangle),
                        contentDescription = null,
                        tint = OnWarningContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.login_account_switch_confirm_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DeepTeal,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.login_account_switch_confirm_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Text(
                    text = stringResource(R.string.login_cleanup_confirm_screening_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                )
                Text(
                    text = stringResource(R.string.login_cleanup_confirm_server_retained),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isSwitching,
                ) {
                    Text(
                        text = stringResource(R.string.login_account_switch_cancel_action),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = TealGreen,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onConfirm,
                    enabled = !isSwitching,
                    shape = MaterialTheme.shapes.medium,
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorStrong,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    if (isSwitching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.login_account_switch_confirm_loading),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.login_account_switch_confirm_action),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WorkRegionChangeConfirmationDialogContent(
    isChanging: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = SurfaceWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(WarningContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_warning_triangle),
                        contentDescription = null,
                        tint = OnWarningContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.login_work_region_change_confirm_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DeepTeal,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.login_work_region_change_confirm_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Text(
                    text = stringResource(R.string.login_cleanup_confirm_screening_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary,
                )
                Text(
                    text = stringResource(R.string.login_cleanup_confirm_server_retained),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isChanging,
                ) {
                    Text(
                        text = stringResource(R.string.login_work_region_change_cancel_action),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = TealGreen,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onConfirm,
                    enabled = !isChanging,
                    shape = MaterialTheme.shapes.medium,
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TealGreen,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    if (isChanging) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.login_work_region_change_confirm_loading),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.login_work_region_change_confirm_action),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

private enum class LoginBanner {
    Offline,
    Timeout,
    InactiveAccount,
    ServerError,
    SessionRecoveryPending,
    AccountSwitchBlocked,
    WorkRegionChangeBlocked,
    UnverifiedLegacyData,
    Unknown,
}

// ── Previews ──────────────────────────────────────────────────────────────────

@Preview(showBackground = true, showSystemUi = true, name = "Login - Default")
@Composable
private fun LoginScreenDefaultPreview() {
    StatureTheme {
        LoginScreenContent(
            uiState = LoginUiState(),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
            onConfirmAccountSwitch = {},
            onDismissAccountSwitchDialog = {},
            onConfirmWorkRegionChange = {},
            onDismissWorkRegionChangeDialog = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Login - Account Switch Blocked (Count)")
@Composable
private fun LoginScreenAccountSwitchBlockedPreview() {
    StatureTheme {
        LoginScreenContent(
            uiState = LoginUiState(
                email = "budi@contoh.id",
                password = "password123",
                loginError = LoginErrorMessage.ACCOUNT_SWITCH_BLOCKED,
                accountSwitchBlockedUnsyncedCount = 3,
                accountSwitchBlockedHasUnresolvedConflict = false,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
            onConfirmAccountSwitch = {},
            onDismissAccountSwitchDialog = {},
            onConfirmWorkRegionChange = {},
            onDismissWorkRegionChangeDialog = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Login - Work Region Change Blocked")
@Composable
private fun LoginScreenWorkRegionChangeBlockedPreview() {
    StatureTheme {
        LoginScreenContent(
            uiState = LoginUiState(
                email = "budi@contoh.id",
                password = "password123",
                loginError = LoginErrorMessage.WORK_REGION_CHANGE_BLOCKED,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
            onConfirmAccountSwitch = {},
            onDismissAccountSwitchDialog = {},
            onConfirmWorkRegionChange = {},
            onDismissWorkRegionChangeDialog = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Login - Unknown Ownership")
@Composable
private fun LoginScreenUnknownOwnershipPreview() {
    StatureTheme {
        LoginScreenContent(
            uiState = LoginUiState(
                email = "budi@contoh.id",
                password = "password123",
                loginError = LoginErrorMessage.UNVERIFIED_LEGACY_DATA,
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onLoginClick = {},
            onConfirmAccountSwitch = {},
            onDismissAccountSwitchDialog = {},
            onConfirmWorkRegionChange = {},
            onDismissWorkRegionChangeDialog = {},
        )
    }
}

@Preview(showBackground = true, name = "Account Switch Dialog - Default")
@Composable
private fun AccountSwitchDialogDefaultPreview() {
    StatureTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            AccountSwitchConfirmationDialogContent(
                isSwitching = false,
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(showBackground = true, name = "Account Switch Dialog - Switching")
@Composable
private fun AccountSwitchDialogSwitchingPreview() {
    StatureTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            AccountSwitchConfirmationDialogContent(
                isSwitching = true,
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(showBackground = true, name = "Work Region Change Dialog - Default")
@Composable
private fun WorkRegionChangeDialogDefaultPreview() {
    StatureTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            WorkRegionChangeConfirmationDialogContent(
                isChanging = false,
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(showBackground = true, name = "Work Region Change Dialog - Loading")
@Composable
private fun WorkRegionChangeDialogLoadingPreview() {
    StatureTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            WorkRegionChangeConfirmationDialogContent(
                isChanging = true,
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}
