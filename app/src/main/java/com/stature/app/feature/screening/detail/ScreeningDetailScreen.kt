package com.stature.app.feature.screening.detail

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.banner.StatureSessionExpiredBanner
import com.stature.app.core.ui.components.button.StatureSecondaryButton
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.components.skeleton.ScreeningDetailSkeleton
import com.stature.app.core.ui.components.sync.SYNC_ERROR_CHILD_INACTIVE
import com.stature.app.core.ui.components.sync.SyncErrorEntityType
import com.stature.app.core.ui.components.sync.resolveScreeningSyncNotice
import com.stature.app.core.ui.components.sync.resolveSyncErrorPresentation
import com.stature.app.core.ui.components.sync.resolveSyncStatusVisual
import com.stature.app.core.ui.components.sync.toThemeColors
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.*
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus

private val TextPrimary = Color(0xFF081E26)
private val CardShape = RoundedCornerShape(12.dp)

/**
 * Layar Detail Riwayat Skrining Antropometri (Design System §2.4 & §9.1).
 */
@Composable
fun ScreeningDetailScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onReLoginClick: () -> Unit = {},
    viewModel: ScreeningDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSessionStatus()
    }

    val classification = uiState.classification
    val hasData = !uiState.isLoading && !uiState.isNotFound && uiState.errorMessageRes == null && classification != null

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            StatureTopAppBar(
                title = "Detail Skrining",
                onBackClick = onBackClick,
            )
        },
        bottomBar = { if (hasData) LockedFooter() },
    ) { padding ->
        val errorMessageRes = uiState.errorMessageRes
        when {
            uiState.isLoading -> ScreeningDetailSkeleton(modifier = Modifier.padding(padding))

            errorMessageRes != null -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                StatureEmptyState(
                    title = "Gagal memuat detail skrining",
                    description = stringResource(errorMessageRes),
                    actionButtonText = stringResource(R.string.sync_sheet_retry),
                    onActionClick = viewModel::loadScreeningDetail,
                )
            }

            uiState.isNotFound || classification == null -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                StatureEmptyState(
                    title = "Detail skrining tidak ditemukan",
                    description = "Data catatan skrining tidak tersedia di HP ini.",
                )
            }

            else -> DetailContent(
                state = uiState,
                classification = classification,
                onRetryClick = viewModel::onRetrySyncClick,
                onReLoginClick = onReLoginClick,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun DetailContent(
    state: ScreeningDetailUiState,
    classification: NutritionalStatus,
    onRetryClick: () -> Unit,
    onReLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isFailed = state.syncStatusRaw.equals("FAILED", ignoreCase = true)
    val errorPresentation = if (isFailed) {
        resolveSyncErrorPresentation(
            entityType = SyncErrorEntityType.SCREENING,
            lastSyncError = state.lastSyncError,
        )
    } else {
        null
    }
    val rejectedChildInactive = isFailed &&
        state.lastSyncError?.trim()?.equals(SYNC_ERROR_CHILD_INACTIVE, ignoreCase = true) == true
    val canRetry = isFailed && errorPresentation?.canRetry == true

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.isSessionBlocked) {
            StatureSessionExpiredBanner(
                onReLoginClick = onReLoginClick,
                titleRes = if (state.isSessionUnauthenticated) {
                    R.string.home_unauthenticated_banner_title
                } else {
                    R.string.home_expired_banner_title
                },
                messageRes = if (state.isSessionUnauthenticated) {
                    R.string.home_unauthenticated_banner
                } else {
                    R.string.home_expired_banner
                },
            )
        }

        if (isFailed && errorPresentation != null) {
            Notice(
                icon = if (rejectedChildInactive) R.drawable.ic_detail_block else R.drawable.ic_error_circle,
                message = stringResource(errorPresentation.messageRes),
                container = ErrorContainer,
                content = OnErrorContainer,
            )
        }

        if (state.hasRetryError) {
            StatureBanner(
                message = stringResource(R.string.sync_error_retry_failed),
                type = StatureBannerType.Error,
            )
        }

        ResultCard(classification)
        InfoCard(state, rejectedChildInactive, isFailed, canRetry)

        when {
            rejectedChildInactive -> Notice(
                icon = R.drawable.ic_detail_clipboard,
                message = "Data skrining ini tetap tersimpan sebagai riwayat di HP Anda.",
                container = SoftMint,
                content = DeepTeal,
            )

            canRetry -> RetrySection(
                isOnline = state.isOnline,
                isRetrying = state.isRetrying,
                canAccessSyncApi = state.canAccessSyncApi,
                onClick = onRetryClick,
            )

            state.syncStatusRaw.equals("SYNCED", ignoreCase = true) -> Notice(
                icon = R.drawable.ic_detail_shield,
                message = stringResource(R.string.screening_detail_synced_notice),
                container = InfoContainer,
                content = Charcoal,
            )

            state.syncStatusRaw.equals("PENDING", ignoreCase = true) ||
                state.syncStatusRaw.equals("SYNCING", ignoreCase = true) -> {
                val noticeSpec = resolveScreeningSyncNotice(state.syncStatusRaw)
                if (noticeSpec != null) {
                    val (containerColor, contentColor) = noticeSpec.tone.toThemeColors()
                    Notice(
                        icon = noticeSpec.iconRes,
                        title = stringResource(noticeSpec.titleRes),
                        message = stringResource(noticeSpec.messageRes),
                        container = containerColor,
                        content = contentColor,
                    )
                }
            }
        }
    }
}

private data class ResultStyle(
    val label: String,
    val container: Color,
    val content: Color,
    val accent: Color,
)

private fun NutritionalStatus.style() = when (this) {
    NutritionalStatus.SEVERELY_STUNTED ->
        ResultStyle("Sangat pendek", ErrorContainer, OnErrorContainer, ErrorStrong)
    NutritionalStatus.STUNTED ->
        ResultStyle("Pendek", WarningContainer, OnWarningContainer, WarningBase)
    NutritionalStatus.NORMAL ->
        ResultStyle("Normal", SuccessContainer, OnSuccessContainer, SuccessStrong)
    NutritionalStatus.TALL ->
        ResultStyle("Tinggi", InfoContainer, OnInfoContainer, InfoStrong)
}

@Composable
private fun ResultCard(classification: NutritionalStatus) {
    val style = classification.style()
    Surface(
        shape = CardShape,
        color = style.container,
        border = BorderStroke(1.dp, style.accent.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 24.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.screening_result_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = style.content,
                )
                Text(
                    style.label,
                    style = MaterialTheme.typography.headlineMedium,
                    color = style.content,
                )
            }
            Box(
                Modifier.size(48.dp).background(Color.White.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val iconRes = when (classification) {
                    NutritionalStatus.SEVERELY_STUNTED -> R.drawable.ic_result_severely_stunted
                    NutritionalStatus.STUNTED -> R.drawable.ic_result_stunted
                    NutritionalStatus.NORMAL -> R.drawable.ic_result_normal
                    NutritionalStatus.TALL -> R.drawable.ic_result_tall
                }
                Glyph(iconRes, style.accent, 26)
            }
        }
    }
}

@Composable
private fun InfoCard(
    state: ScreeningDetailUiState,
    rejectedChildInactive: Boolean,
    isFailed: Boolean,
    canRetry: Boolean,
) {
    Surface(
        shape = CardShape,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, DividerColor),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            InfoRow("Nama anak") {
                Value(
                    state.childName,
                    MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (state.isChildInactive) {
                    Spacer(Modifier.width(6.dp))
                    Surface(shape = RoundedCornerShape(4.dp), color = DividerColor) {
                        Text(
                            stringResource(R.string.child_status_inactive),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            InfoRow("Tanggal") { Value(state.screenedAtFormatted) }
            InfoRow("Usia") { Value(state.ageText) }
            InfoRow("Jenis kelamin") {
                Value(if (state.gender == Gender.MALE) "Laki-laki" else "Perempuan")
            }
            // < 24 bulan diukur panjang badan (PB), selebihnya tinggi badan (TB)
            InfoRow(if (state.ageMonths < 24) "Tinggi / PB" else "Tinggi / TB") {
                Value(state.heightCmText, MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), DeepTeal)
            }
            InfoRow("Lokasi posyandu") {
                if (state.locationSource == "GPS") {
                    Glyph(R.drawable.ic_detail_navigation, TealGreen, 16)
                    Spacer(Modifier.width(4.dp))
                }
                Value(state.locationNameText)
            }
            SyncStatus(state, rejectedChildInactive, isFailed, canRetry)
        }
    }
}

@Composable
private fun InfoRow(label: String, divider: Boolean = true, value: @Composable RowScope.() -> Unit) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Spacer(Modifier.width(12.dp))
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                content = value,
            )
        }
        if (divider) HorizontalDivider(color = DividerColor)
    }
}

@Composable
private fun Value(
    text: String,
    style: TextStyle = MaterialTheme.typography.labelLarge,
    color: Color = TextPrimary,
    modifier: Modifier = Modifier,
) {
    Text(text, style = style, color = color, textAlign = TextAlign.End, modifier = modifier)
}

private data class SyncStyle(
    val label: String,
    @DrawableRes val icon: Int,
    val container: Color,
    val content: Color,
    val note: String?,
)

@Composable
private fun SyncStatus(
    state: ScreeningDetailUiState,
    rejectedChildInactive: Boolean,
    isFailed: Boolean,
    canRetry: Boolean,
) {
    val visual = resolveSyncStatusVisual(
        rawStatus = state.syncStatusRaw,
        entityType = SyncErrorEntityType.SCREENING,
        lastSyncError = state.lastSyncError,
    )
    val (container, content) = visual.tone.toThemeColors()
    val note = when {
        rejectedChildInactive -> stringResource(R.string.screening_detail_rejected_note)
        state.syncStatusRaw.equals("SYNCED", ignoreCase = true) ->
            stringResource(R.string.screening_detail_synced_note)
        isFailed && canRetry -> state.syncAttemptCount?.let { "Gagal terkirim setelah $it× percobaan." }
            ?: "Gagal terkirim ke server."
        isFailed -> stringResource(R.string.screening_detail_permanent_failed_note)
        state.syncStatusRaw.equals("SYNCING", ignoreCase = true) ->
            stringResource(R.string.sync_notice_syncing_message)
        state.syncStatusRaw.equals("PENDING", ignoreCase = true) ->
            stringResource(R.string.sync_notice_pending_message)
        else -> null
    }
    val style = SyncStyle(
        label = stringResource(visual.labelRes),
        icon = visual.iconRes,
        container = container,
        content = content,
        note = note,
    )

    InfoRow("Status data", divider = false) {
        Surface(shape = CircleShape, color = style.container) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(style.icon, style.content, 14)
                Spacer(Modifier.width(4.dp))
                Text(
                    style.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = style.content,
                )
            }
        }
    }
    style.note?.let {
        Text(
            it,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun Notice(
    @DrawableRes icon: Int,
    message: String,
    container: Color,
    content: Color,
    title: String? = null,
) {
    StatureBanner(
        message = message,
        title = title,
        iconRes = icon,
        containerColor = container,
        contentColor = content,
        iconTint = content,
    )
}

@Composable
private fun RetrySection(
    isOnline: Boolean,
    isRetrying: Boolean,
    canAccessSyncApi: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        StatureSecondaryButton(
            text = if (isRetrying) {
                stringResource(R.string.sync_sheet_retrying)
            } else {
                stringResource(R.string.sync_sheet_retry)
            },
            iconRes = R.drawable.ic_detail_refresh,
            containerColor = SoftMint,
            contentColor = DeepTeal,
            borderColor = TealGreen.copy(alpha = 0.4f),
            enabled = isOnline && !isRetrying && canAccessSyncApi,
            onClick = onClick,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = when {
                !canAccessSyncApi -> stringResource(R.string.sync_sheet_relogin_retry_hint)
                !isOnline -> stringResource(R.string.sync_sheet_offline_retry_hint)
                else -> stringResource(R.string.screening_detail_retry_hint)
            },
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** Ikon dekoratif; maknanya selalu disertai teks di sebelahnya. */
@Composable
private fun Glyph(@DrawableRes icon: Int, tint: Color, size: Int) {
    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(size.dp))
}

@Composable
private fun LockedFooter() {
    Column(Modifier.fillMaxWidth().background(OffWhite)) {
        HorizontalDivider(color = DividerColor)
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(R.drawable.ic_lock, TextSecondary, 14)
            Spacer(Modifier.width(6.dp))
            Text(
                "Catatan skrining tidak bisa diubah setelah disimpan.",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )
        }
    }
}


