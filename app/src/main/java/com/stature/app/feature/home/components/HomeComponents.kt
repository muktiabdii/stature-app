package com.stature.app.feature.home.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.banner.StatureSessionExpiredBanner
import com.stature.app.core.ui.components.pill.StatureStatusPill
import com.stature.app.core.ui.components.sync.SyncErrorEntityType
import com.stature.app.core.ui.components.sync.SyncStatusTone
import com.stature.app.core.ui.components.sync.resolveAttentionTone
import com.stature.app.core.ui.components.sync.resolveSyncStatusVisual
import com.stature.app.core.ui.components.sync.toThemeColors
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.ErrorContainer
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.InfoContainer
import com.stature.app.core.ui.theme.OnErrorContainer
import com.stature.app.core.ui.theme.OnInfoContainer
import com.stature.app.core.ui.theme.OnSuccessContainer
import com.stature.app.core.ui.theme.OnWarningContainer
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.SuccessContainer
import com.stature.app.core.ui.theme.SurfaceWhite
import com.stature.app.core.ui.theme.TealGreen
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.core.ui.theme.WarningContainer
import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus
import com.stature.app.feature.home.HomeSessionMode
import com.stature.app.feature.home.HomeUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val IndonesianLocale = Locale.forLanguageTag("id-ID")
private val JakartaZone = ZoneId.of("Asia/Jakarta")
private val TimeFormatter = DateTimeFormatter.ofPattern("HH.mm", IndonesianLocale)
private val ShortDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", IndonesianLocale)

/**
 * Chip status tanpa internet yang ditampilkan di TopAppBar Beranda saat offline.
 */
@Composable
fun HomeOfflineChip(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = DividerColor.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, DividerColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_wifi_off),
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = stringResource(R.string.home_offline_chip),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Tombol ikon notifikasi bulat pada TopAppBar Beranda (sementara belum memiliki aksi).
 */
@Composable
fun HomeNotificationButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_notif),
                contentDescription = stringResource(R.string.home_notification_cd),
                tint = DeepTeal,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Banner status sesi/konektivitas di atas sapaan sesuai prioritas:
 * Expired > OfflineGracePeriod > Offline.
 */
@Composable
fun HomeStatusBanner(
    sessionMode: HomeSessionMode,
    graceDaysRemaining: Int?,
    isOnline: Boolean,
    modifier: Modifier = Modifier,
    onReLoginClick: () -> Unit = {},
) {
    when {
        sessionMode == HomeSessionMode.EXPIRED -> {
            StatureSessionExpiredBanner(
                onReLoginClick = onReLoginClick,
                modifier = modifier,
            )
        }
        sessionMode == HomeSessionMode.UNAUTHENTICATED -> {
            StatureSessionExpiredBanner(
                onReLoginClick = onReLoginClick,
                titleRes = R.string.home_unauthenticated_banner_title,
                messageRes = R.string.home_unauthenticated_banner,
                modifier = modifier,
            )
        }
        sessionMode == HomeSessionMode.OFFLINE_GRACE_PERIOD -> {
            val days = (graceDaysRemaining ?: 1).coerceAtLeast(1)
            StatureBanner(
                message = stringResource(R.string.home_grace_banner, days),
                type = StatureBannerType.Warning,
                iconRes = R.drawable.ic_warning_triangle,
                iconTint = OnWarningContainer,
                modifier = modifier,
            )
        }
        !isOnline -> {
            StatureBanner(
                message = stringResource(R.string.home_offline_banner),
                type = StatureBannerType.Info,
                iconRes = R.drawable.ic_info,
                modifier = modifier,
            )
        }
    }
}

/**
 * Tombol utama "Mulai Skrining". Terkunci dengan ikon gembok saat masa tenggang habis.
 */
@Composable
fun HomeStartScreeningButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = DeepTeal,
            contentColor = SurfaceWhite,
            disabledContainerColor = DividerColor,
            disabledContentColor = TextDisabled,
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        Icon(
            painter = painterResource(if (enabled) R.drawable.ic_ruler_measure else R.drawable.ic_lock),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.home_start_screening),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Kartu status sinkronisasi terpadu di Beranda.
 *
 * Seluruh kondisi (`SYNCING`, `PENDING`, `FAILED`/`CONFLICT`, `ALL_SYNCED`, dan `READY`)
 * menggunakan wadah kartu yang konsisten agar tata letak tidak melompat dan akses ke
 * layar sinkronisasi (`SyncScreen`) selalu jelas.
 */
@Composable
fun HomeSyncStatusCard(
    uiState: HomeUiState,
    onSendNowClick: () -> Unit,
    onViewDetailClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasScreenings = uiState.recentScreenings.isNotEmpty()
    val today = uiState.todayDate ?: LocalDate.now(JakartaZone)

    val visual = when {
        uiState.isSyncing -> SyncCardVisual(
            iconRes = R.drawable.ic_history_sync,
            iconContainer = InfoContainer,
            iconTint = OnInfoContainer,
            title = stringResource(R.string.home_sync_sending_title),
            subtitle = stringResource(R.string.home_sync_sending_subtitle),
        )
        uiState.pendingCount > 0 -> SyncCardVisual(
            iconRes = R.drawable.ic_clock,
            iconContainer = WarningContainer,
            iconTint = OnWarningContainer,
            title = stringResource(R.string.home_sync_pending_title, uiState.pendingCount),
            subtitle = when {
                uiState.sessionMode == HomeSessionMode.EXPIRED ||
                    uiState.sessionMode == HomeSessionMode.UNAUTHENTICATED ->
                    stringResource(R.string.home_sync_pending_subtitle_expired)
                uiState.sessionMode == HomeSessionMode.OFFLINE_GRACE_PERIOD ->
                    stringResource(R.string.home_sync_pending_subtitle_grace)
                !uiState.isOnline ->
                    stringResource(R.string.home_sync_pending_subtitle_offline)
                else ->
                    stringResource(R.string.home_sync_pending_subtitle_online)
            },
        )
        uiState.attentionCount > 0 -> {
            val tone = resolveAttentionTone(uiState.failedCount, uiState.conflictCount) ?: SyncStatusTone.ERROR
            val (container, content) = tone.toThemeColors()
            SyncCardVisual(
                iconRes = if (tone == SyncStatusTone.WARNING) R.drawable.ic_warning_triangle else R.drawable.ic_error_circle,
                iconContainer = container,
                iconTint = content,
                title = stringResource(R.string.home_sync_attention_title, uiState.attentionCount),
                subtitle = stringResource(R.string.home_sync_attention_subtitle),
            )
        }
        hasScreenings -> SyncCardVisual(
            iconRes = R.drawable.ic_check_circle,
            iconContainer = SuccessContainer,
            iconTint = OnSuccessContainer,
            title = stringResource(R.string.home_sync_all_sent),
            subtitle = stringResource(R.string.home_sync_all_sent_subtitle),
        )
        else -> SyncCardVisual(
            iconRes = R.drawable.ic_cloud_ready,
            iconContainer = SoftMint,
            iconTint = TealGreen,
            title = stringResource(R.string.home_sync_ready_title),
            subtitle = stringResource(R.string.home_sync_ready_subtitle),
        )
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(visual.iconContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(visual.iconRes),
                        contentDescription = null,
                        tint = visual.iconTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = visual.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DeepTeal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = visual.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (uiState.pendingCount > 0 || uiState.isSyncing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Button(
                        onClick = onSendNowClick,
                        enabled = uiState.canSendNow,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 0.dp,
                            pressedElevation = 0.dp,
                            disabledElevation = 0.dp,
                        ),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SoftMint,
                            contentColor = DeepTeal,
                            disabledContainerColor = if (uiState.isSyncing) SoftMint else DividerColor,
                            disabledContentColor = if (uiState.isSyncing) DeepTeal else TextDisabled,
                        ),
                    ) {
                        if (uiState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = DeepTeal,
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.home_sync_sending_button),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_send_data),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.home_sync_send_now),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    TextButton(
                        onClick = onViewDetailClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_sync_view_detail),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = TealGreen,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = formatLastSyncedFooter(uiState.lastSuccessfulSyncAt, today),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onViewDetailClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_sync_view_detail),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = TealGreen,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (uiState.hasEnqueueError) {
                Text(
                    text = stringResource(R.string.home_sync_enqueue_error),
                    style = MaterialTheme.typography.labelMedium,
                    color = OnErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun formatLastSyncedFooter(isoUtc: String?, todayDate: LocalDate): String {
    val zdt = isoUtc?.let { raw ->
        runCatching { Instant.parse(raw.trim()).atZone(JakartaZone) }.getOrNull()
    } ?: return stringResource(R.string.home_sync_never_synced)

    return if (zdt.toLocalDate() == todayDate) {
        stringResource(R.string.home_sync_last_synced_today_format, zdt.format(TimeFormatter))
    } else {
        stringResource(
            R.string.home_sync_last_synced_format,
            "${zdt.format(ShortDateFormatter)}, ${zdt.format(TimeFormatter)}",
        )
    }
}

private data class SyncCardVisual(
    @param:DrawableRes val iconRes: Int,
    val iconContainer: Color,
    val iconTint: Color,
    val title: String,
    val subtitle: String,
)

/**
 * Kartu item ringkasan skrining terakhir pada Beranda.
 */
@Composable
fun HomeRecentScreeningCard(
    item: ActiveScreeningItem,
    todayDate: LocalDate,
    isOnline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screening = item.screening
    val classificationStyle = rememberClassificationStyle(screening.classification)
    val syncVisual = rememberRecentSyncStyle(screening.syncStatus, screening.lastSyncError)
    val genderText = if (screening.gender == Gender.MALE) {
        stringResource(R.string.home_gender_male)
    } else {
        stringResource(R.string.home_gender_female)
    }
    val heightText = "%.1f cm".format(IndonesianLocale, screening.heightCm)
    val metaText = stringResource(
        R.string.home_recent_meta_format,
        screening.ageMonths,
        genderText,
        heightText,
    )
    val dateLabel = formatRelativeScreeningDate(screening.screenedAt, todayDate)

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = item.childName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DeepTeal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                StatureStatusPill(
                    label = classificationStyle.label,
                    containerColor = classificationStyle.containerColor,
                    contentColor = classificationStyle.contentColor,
                    iconRes = classificationStyle.iconRes,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = metaText,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = DividerColor)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(syncVisual.iconRes),
                        contentDescription = null,
                        tint = syncVisual.contentColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = syncVisual.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = syncVisual.contentColor,
                    )
                }
            }
        }
    }
}

/**
 * Empty state ketika belum ada catatan skrining di perangkat.
 */
@Composable
fun HomeRecentEmptyCard(
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_ilustrasi_no_screening),
                contentDescription = null,
                modifier = Modifier.size(88.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.home_recent_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = DeepTeal,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.home_recent_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private data class PillStyle(
    val label: String,
    val containerColor: Color,
    val contentColor: Color,
    @param:DrawableRes val iconRes: Int,
)

@Composable
private fun rememberClassificationStyle(status: NutritionalStatus): PillStyle = when (status) {
    NutritionalStatus.SEVERELY_STUNTED -> PillStyle(
        label = stringResource(R.string.home_classification_severely_stunted),
        containerColor = ErrorContainer,
        contentColor = OnErrorContainer,
        iconRes = R.drawable.ic_error_circle,
    )
    NutritionalStatus.STUNTED -> PillStyle(
        label = stringResource(R.string.home_classification_stunted),
        containerColor = WarningContainer,
        contentColor = OnWarningContainer,
        iconRes = R.drawable.ic_warning_triangle,
    )
    NutritionalStatus.NORMAL -> PillStyle(
        label = stringResource(R.string.home_classification_normal),
        containerColor = SuccessContainer,
        contentColor = OnSuccessContainer,
        iconRes = R.drawable.ic_check_circle,
    )
    NutritionalStatus.TALL -> PillStyle(
        label = stringResource(R.string.home_classification_tall),
        containerColor = InfoContainer,
        contentColor = OnInfoContainer,
        iconRes = R.drawable.ic_ruler_measure,
    )
}

private data class RecentSyncVisual(
    val label: String,
    val contentColor: Color,
    @param:DrawableRes val iconRes: Int,
)

@Composable
private fun rememberRecentSyncStyle(syncStatus: String, lastSyncError: String?): RecentSyncVisual {
    val visual = resolveSyncStatusVisual(
        rawStatus = syncStatus,
        entityType = SyncErrorEntityType.SCREENING,
        lastSyncError = lastSyncError,
    )
    val (_, contentColor) = visual.tone.toThemeColors()
    return RecentSyncVisual(
        label = stringResource(visual.labelRes),
        contentColor = contentColor,
        iconRes = visual.iconRes,
    )
}

@Composable
private fun formatRelativeScreeningDate(isoUtc: String, todayDate: LocalDate): String {
    val zdt = runCatching { Instant.parse(isoUtc).atZone(JakartaZone) }.getOrNull() ?: return ""
    return when (zdt.toLocalDate()) {
        todayDate -> stringResource(R.string.home_recent_today_format, zdt.format(TimeFormatter))
        todayDate.minusDays(1) -> stringResource(
            R.string.home_recent_yesterday_format,
            zdt.format(TimeFormatter),
        )
        else -> zdt.format(ShortDateFormatter)
    }
}
