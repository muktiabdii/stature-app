package com.stature.app.feature.sync.components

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.pill.StatureStatusPill
import com.stature.app.core.ui.components.sync.SyncErrorEntityType
import com.stature.app.core.ui.components.sync.resolveSyncStatusVisual
import com.stature.app.core.ui.components.sync.toThemeColors
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.LocalStatusColors
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.feature.sync.SyncEntityType
import com.stature.app.feature.sync.SyncItemStatus
import com.stature.app.feature.sync.SyncQueueItem

/**
 * Chip status konektivitas offline pada TopAppBar layar Kirim Data.
 */
@Composable
fun OfflineStatusChip(
    modifier: Modifier = Modifier,
) {
    StatureStatusPill(
        label = stringResource(R.string.sync_chip_offline),
        containerColor = DividerColor.copy(alpha = 0.6f),
        contentColor = TextSecondary,
        iconRes = R.drawable.ic_wifi_off,
        modifier = modifier,
    )
}

/**
 * Kartu ringkasan jumlah item sinkronisasi (Menunggu, Mengirim, Gagal, Konflik)
 * dan tombol aksi sinkronisasi manual tonal.
 */
@Composable
fun SyncSummaryCard(
    pendingCount: Int,
    syncingCount: Int,
    failedCount: Int,
    conflictCount: Int,
    isSyncing: Boolean,
    canTriggerManualSync: Boolean,
    onManualSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusColors = LocalStatusColors.current
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SyncStatusCounter(
                    count = pendingCount,
                    label = stringResource(R.string.sync_status_pending_label),
                    iconRes = R.drawable.ic_clock,
                    containerColor = statusColors.warningContainer,
                    contentColor = statusColors.onWarningContainer,
                    modifier = Modifier.weight(1f),
                )
                SyncStatusCounter(
                    count = syncingCount,
                    label = stringResource(R.string.sync_status_syncing_label),
                    iconRes = R.drawable.ic_history_sync,
                    containerColor = statusColors.infoContainer,
                    contentColor = statusColors.onInfoContainer,
                    modifier = Modifier.weight(1f),
                )
                SyncStatusCounter(
                    count = failedCount,
                    label = stringResource(R.string.sync_status_failed_label),
                    iconRes = R.drawable.ic_error_circle,
                    containerColor = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
                SyncStatusCounter(
                    count = conflictCount,
                    label = stringResource(R.string.sync_status_conflict_label),
                    iconRes = R.drawable.ic_warning_triangle,
                    containerColor = statusColors.warningContainer,
                    contentColor = statusColors.onWarningContainer,
                    modifier = Modifier.weight(1f),
                )
            }

            SyncManualActionButton(
                isSyncing = isSyncing,
                enabled = canTriggerManualSync,
                onClick = onManualSyncClick,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun SyncStatusCounter(
    count: Int,
    label: String,
    @DrawableRes iconRes: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(color = containerColor, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SyncManualActionButton(
    isSyncing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled && !isSyncing,
        shape = MaterialTheme.shapes.medium,
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
            disabledContainerColor = if (isSyncing) {
                colorScheme.primaryContainer
            } else {
                colorScheme.outlineVariant
            },
            disabledContentColor = if (isSyncing) {
                colorScheme.onPrimaryContainer
            } else {
                TextDisabled
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        if (isSyncing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = colorScheme.onPrimaryContainer,
                strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.sync_button_sending),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                text = stringResource(R.string.sync_button_send_now),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Header kelompok data pada daftar antrean sinkronisasi.
 */
@Composable
fun SyncSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .padding(top = 8.dp, bottom = 2.dp)
            .semantics { heading() },
    )
}

/**
 * Kartu item antrean sinkronisasi dengan pembeda visual tegas antara
 * `CONFLICT`, `FAILED`, `SYNCING`, dan `PENDING`.
 */
@Composable
fun SyncQueueItemCard(
    item: SyncQueueItem,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val style = rememberSyncStatusStyle(item)
    val colorScheme = MaterialTheme.colorScheme

    val typeLabel = when (item.entityType) {
        SyncEntityType.CHILD -> stringResource(R.string.sync_item_type_child)
        SyncEntityType.SCREENING -> stringResource(R.string.sync_item_type_screening)
    }
    val titleText = stringResource(R.string.sync_item_title_format, typeLabel, item.childName)
    val cardOnClick = onClick.takeIf {
        item.status == SyncItemStatus.FAILED || item.status == SyncItemStatus.CONFLICT
    }
    val borderColor = colorScheme.outlineVariant

    val cardContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(color = style.containerColor, shape = CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(style.iconRes),
                    contentDescription = null,
                    tint = style.contentColor,
                    modifier = Modifier.size(22.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                val formattedDate = item.formattedTimestamp
                if (formattedDate != null) {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                StatureStatusPill(
                    label = stringResource(style.pillLabelRes),
                    containerColor = style.containerColor,
                    contentColor = style.contentColor,
                    iconRes = style.iconRes,
                )
            }

            if (cardOnClick != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_history_chevron),
                    contentDescription = stringResource(R.string.sync_action_open_detail),
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    if (cardOnClick != null) {
        Surface(
            onClick = cardOnClick,
            shape = MaterialTheme.shapes.large,
            color = colorScheme.surface,
            border = BorderStroke(1.dp, borderColor),
            modifier = modifier.fillMaxWidth(),
            content = cardContent,
        )
    } else {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = colorScheme.surface,
            border = BorderStroke(1.dp, borderColor),
            modifier = modifier.fillMaxWidth(),
            content = cardContent,
        )
    }
}

/**
 * Actionable banner saat pembaruan status sinkronisasi gagal setelah data sebelumnya tersedia.
 *
 * Mempertahankan pembacaan data terakhir sembari menandai kemungkinan data belum mutakhir
 * dan menyediakan aksi **Coba Lagi** khusus untuk reload informasi lokal.
 */
@Composable
fun SyncStaleDataBanner(
    isRetrying: Boolean,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colorScheme.errorContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_warning_triangle),
                    contentDescription = null,
                    tint = colorScheme.onErrorContainer,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sync_error_stale_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onErrorContainer,
                    )
                    Text(
                        text = stringResource(R.string.sync_error_stale_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onErrorContainer,
                    )
                }
            }

            Button(
                onClick = onRetryClick,
                enabled = !isRetrying,
                shape = MaterialTheme.shapes.medium,
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    disabledElevation = 0.dp,
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.error,
                    contentColor = colorScheme.onError,
                    disabledContainerColor = colorScheme.error.copy(alpha = 0.7f),
                    disabledContentColor = colorScheme.onError,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                if (isRetrying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = colorScheme.onError,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.sync_action_retrying_load),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.sync_sheet_retry),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * Empty state keberhasilan yang hanya ditampilkan ketika seluruh antrean bersih
 * (PENDING, SYNCING, FAILED, dan CONFLICT semuanya bernilai 0).
 */
@Composable
fun SyncAllDoneEmptyState(
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_all_synced),
            contentDescription = null,
            modifier = Modifier.size(96.dp),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.sync_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.sync_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private data class SyncStatusStyle(
    val containerColor: Color,
    val contentColor: Color,
    @param:DrawableRes val iconRes: Int,
    val pillLabelRes: Int,
)

@Composable
private fun rememberSyncStatusStyle(item: SyncQueueItem): SyncStatusStyle {
    val entityType = when (item.entityType) {
        SyncEntityType.CHILD -> SyncErrorEntityType.CHILD
        SyncEntityType.SCREENING -> SyncErrorEntityType.SCREENING
    }
    val visual = resolveSyncStatusVisual(
        rawStatus = item.status.name,
        entityType = entityType,
        lastSyncError = item.lastSyncError,
    )
    val (container, content) = visual.tone.toThemeColors()
    return SyncStatusStyle(
        containerColor = container,
        contentColor = content,
        iconRes = visual.iconRes,
        pillLabelRes = visual.labelRes,
    )
}
