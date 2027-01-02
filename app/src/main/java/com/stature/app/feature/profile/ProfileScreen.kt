package com.stature.app.feature.profile

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.common.util.DateTimeUtils
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.pill.StatureStatusPill
import com.stature.app.core.ui.components.skeleton.ProfileSkeleton
import com.stature.app.core.ui.components.sync.SyncStatusTone
import com.stature.app.core.ui.components.sync.resolveAttentionTone
import com.stature.app.core.ui.components.sync.toThemeColors
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.ErrorContainer
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.InfoContainer
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.OnErrorContainer
import com.stature.app.core.ui.theme.OnInfoContainer
import com.stature.app.core.ui.theme.OnWarningContainer
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.SurfaceWhite
import com.stature.app.core.ui.theme.TealGreen
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.core.ui.theme.WarningContainer

/**
 * Layar Akun / Profil Nakes (`ProfileScreen`).
 *
 * Menampilkan identitas Nakes (nama, email), hierarki wilayah kerja, waktu kirim data terakhir,
 * akses ke layar Kirim Data dan Informasi Privasi, serta aksi Keluar dengan dialog konfirmasi.
 */
@Composable
fun ProfileScreen(
    onNavigateToSync: () -> Unit,
    onLogoutSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    onPrivacyClick: () -> Unit = {},
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.logoutSuccess) {
        if (uiState.logoutSuccess) {
            viewModel.onLogoutNavigated()
            onLogoutSuccess()
        }
    }

    ProfileScreenContent(
        uiState = uiState,
        onNavigateToSync = onNavigateToSync,
        onPrivacyClick = onPrivacyClick,
        onLogoutClick = viewModel::onLogoutClicked,
        onConfirmLogout = viewModel::onConfirmLogout,
        onDismissLogoutDialog = viewModel::onDismissLogoutDialog,
        modifier = modifier,
    )
}

@Composable
internal fun ProfileScreenContent(
    uiState: ProfileUiState,
    onNavigateToSync: () -> Unit,
    onPrivacyClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onConfirmLogout: () -> Unit,
    onDismissLogoutDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            StatureTopAppBar(title = stringResource(R.string.profile_title))
        },
    ) { paddingValues ->
        if (uiState.isLoading) {
            ProfileSkeleton(modifier = Modifier.padding(paddingValues))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProfileHeader(
                userName = uiState.userName,
                userEmail = uiState.userEmail,
            )

            if (uiState.hasLoadError) {
                StatureBanner(
                    message = stringResource(R.string.profile_load_error),
                    type = StatureBannerType.Error,
                )
            }

            if (uiState.hasLogoutError) {
                StatureBanner(
                    message = stringResource(R.string.profile_logout_error),
                    type = StatureBannerType.Error,
                )
            }

            ProfileInfoCard(
                workRegionHierarchy = uiState.workRegionHierarchy,
                lastSuccessfulSyncAt = uiState.lastSuccessfulSyncAt,
            )

            ProfileMenuCard(
                uiState = uiState,
                onSyncClick = onNavigateToSync,
                onPrivacyClick = onPrivacyClick,
            )

            Spacer(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(
                    onClick = onLogoutClick,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logout),
                        contentDescription = null,
                        tint = ErrorStrong,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profile_logout_button),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ErrorStrong,
                    )
                }
            }
        }
    }

    if (uiState.showLogoutDialog) {
        LogoutConfirmationDialog(
            unsyncedCount = uiState.totalUnsyncedCount,
            isLoggingOut = uiState.isLoggingOut,
            onConfirm = onConfirmLogout,
            onDismiss = onDismissLogoutDialog,
        )
    }
}

@Composable
private fun ProfileHeader(
    userName: String?,
    userEmail: String?,
    modifier: Modifier = Modifier,
) {
    val displayName = userName?.trim()?.takeIf { it.isNotEmpty() }
        ?: stringResource(R.string.profile_default_name)
    val displayEmail = userEmail?.trim()?.takeIf { it.isNotEmpty() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(SoftMint),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = getInitials(displayName),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = DeepTeal,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = DeepTeal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (displayEmail != null) {
                Text(
                    text = displayEmail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProfileInfoCard(
    workRegionHierarchy: String?,
    lastSuccessfulSyncAt: String?,
    modifier: Modifier = Modifier,
) {
    val regionText = workRegionHierarchy?.trim()?.takeIf { it.isNotEmpty() }
        ?: stringResource(R.string.profile_region_empty)
    val lastSyncText = DateTimeUtils.formatIndonesianDateTime(lastSuccessfulSyncAt)
        ?: stringResource(R.string.profile_last_sync_empty)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, DividerColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.profile_work_region_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                Text(
                    text = regionText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = DeepTeal,
                )
            }

            HorizontalDivider(color = DividerColor)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.profile_last_sync_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                Text(
                    text = lastSyncText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = DeepTeal,
                )
            }
        }
    }
}

@Composable
private fun ProfileMenuCard(
    uiState: ProfileUiState,
    onSyncClick: () -> Unit,
    onPrivacyClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val syncBadge = when {
        uiState.syncingCount > 0 -> SyncMenuBadge(
            label = stringResource(R.string.profile_sync_badge_syncing),
            containerColor = InfoContainer,
            contentColor = OnInfoContainer,
            iconRes = R.drawable.ic_history_sync,
        )
        uiState.pendingCount > 0 -> SyncMenuBadge(
            label = stringResource(R.string.profile_sync_badge_pending, uiState.pendingCount),
            containerColor = WarningContainer,
            contentColor = OnWarningContainer,
            iconRes = R.drawable.ic_clock,
        )
        uiState.attentionCount > 0 -> {
            val tone = resolveAttentionTone(uiState.failedCount, uiState.conflictCount) ?: SyncStatusTone.ERROR
            val (container, content) = tone.toThemeColors()
            SyncMenuBadge(
                label = stringResource(R.string.profile_sync_badge_attention, uiState.attentionCount),
                containerColor = container,
                contentColor = content,
                iconRes = if (tone == SyncStatusTone.WARNING) R.drawable.ic_warning_triangle else R.drawable.ic_error_circle,
            )
        }
        else -> null
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, DividerColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            ProfileMenuRow(
                iconRes = R.drawable.ic_send_data,
                title = stringResource(R.string.profile_menu_sync),
                badge = syncBadge,
                onClick = onSyncClick,
            )
            HorizontalDivider(
                color = DividerColor,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            ProfileMenuRow(
                iconRes = R.drawable.ic_privacy,
                title = stringResource(R.string.profile_menu_privacy),
                badge = null,
                onClick = onPrivacyClick,
            )
        }
    }
}

@Composable
private fun ProfileMenuRow(
    @DrawableRes iconRes: Int,
    title: String,
    badge: SyncMenuBadge?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(SoftMint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = DeepTeal,
                modifier = Modifier.size(20.dp),
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = DeepTeal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (badge != null) {
            StatureStatusPill(
                label = badge.label,
                containerColor = badge.containerColor,
                contentColor = badge.contentColor,
                iconRes = badge.iconRes,
            )
        }

        Icon(
            painter = painterResource(R.drawable.ic_history_chevron),
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

private data class SyncMenuBadge(
    val label: String,
    val containerColor: Color,
    val contentColor: Color,
    @param:DrawableRes val iconRes: Int,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogoutConfirmationDialog(
    unsyncedCount: Int,
    isLoggingOut: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    // In preview mode (LocalInspectionMode), avoid launching a Dialog window which causes layoutlib snapshot errors.
    if (LocalInspectionMode.current) {
        LogoutConfirmationDialogContent(
            unsyncedCount = unsyncedCount,
            isLoggingOut = isLoggingOut,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    } else {
        BasicAlertDialog(onDismissRequest = onDismiss) {
            LogoutConfirmationDialogContent(
                unsyncedCount = unsyncedCount,
                isLoggingOut = isLoggingOut,
                onConfirm = onConfirm,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
internal fun LogoutConfirmationDialogContent(
    unsyncedCount: Int,
    isLoggingOut: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasUnsynced = unsyncedCount > 0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(SurfaceWhite)
            .padding(24.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.profile_logout_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DeepTeal,
                )
                if (hasUnsynced) {
                    Text(
                        text = stringResource(R.string.profile_logout_dialog_queue_tag),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextSecondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (hasUnsynced) {
            val prefix = stringResource(R.string.profile_logout_dialog_queue_prefix).trimEnd()
            val countText = stringResource(R.string.profile_logout_dialog_queue_count, unsyncedCount)
            val suffix = stringResource(R.string.profile_logout_dialog_queue_suffix).trimStart()
            Text(
                text = buildAnnotatedString {
                    append(prefix)
                    append(' ')
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = DeepTeal)) {
                        append(countText)
                    }
                    append(' ')
                    append(suffix)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        } else {
            Text(
                text = stringResource(R.string.profile_logout_dialog_clean_message),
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
                enabled = !isLoggingOut,
            ) {
                Text(
                    text = stringResource(R.string.profile_logout_dialog_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = TealGreen,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onConfirm,
                enabled = !isLoggingOut,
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
                if (isLoggingOut) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profile_logout_loading),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_logout),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.profile_logout_dialog_confirm),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

private fun getInitials(name: String): String {
    val parts = name.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> ""
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProfileScreenPreview() {
    StatureTheme {
        ProfileScreenContent(
            uiState = ProfileUiState(
                isLoading = false,
                userName = "Sari Wulandari",
                userEmail = "sari.wulandari@dinkes.go.id",
                workRegionHierarchy = "Desa Sumberejo, Kec. Pakis, Kab. Malang",
                lastSuccessfulSyncAt = "2026-11-10T01:40:00Z",
                pendingCount = 2,
            ),
            onNavigateToSync = {},
            onPrivacyClick = {},
            onLogoutClick = {},
            onConfirmLogout = {},
            onDismissLogoutDialog = {},
        )
    }
}

@Preview(showBackground = true, name = "Logout Dialog — Unsynced Queue")
@Composable
private fun LogoutConfirmationDialogQueuePreview() {
    StatureTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            LogoutConfirmationDialogContent(
                unsyncedCount = 3,
                isLoggingOut = false,
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}
