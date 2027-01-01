package com.stature.app.feature.sync.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.button.StatureSecondaryButton
import com.stature.app.core.ui.components.sync.SYNC_ERROR_CHILD_INACTIVE
import com.stature.app.core.ui.components.sync.SYNC_ERROR_RETRY_EXHAUSTED
import com.stature.app.core.ui.components.sync.SyncErrorEntityType
import com.stature.app.core.ui.components.sync.resolveSyncErrorPresentation
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.feature.sync.SyncEntityType
import com.stature.app.feature.sync.SyncItemStatus
import com.stature.app.feature.sync.SyncQueueItem

/**
 * Bottom sheet detail kegagalan sinkronisasi untuk item berstatus `FAILED`.
 *
 * - Untuk `RETRY_EXHAUSTED`: menampilkan tombol **Coba Lagi** dan **Tutup**.
 * - Untuk `CHILD_INACTIVE` dan penolakan permanen lainnya: tidak menampilkan tombol retry biasa.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncFailedItemBottomSheet(
    item: SyncQueueItem,
    isOnline: Boolean,
    isSyncing: Boolean,
    isRetrying: Boolean,
    onRetryClick: () -> Unit,
    onDismiss: () -> Unit,
    canRetrySession: Boolean = true,
    isDataStale: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .background(
                        color = colorScheme.outlineVariant,
                        shape = CircleShape,
                    ),
            )
        },
        contentWindowInsets = { BottomSheetDefaults.windowInsets },
    ) {
        SyncFailedSheetContent(
            item = item,
            isOnline = isOnline,
            isSyncing = isSyncing,
            isRetrying = isRetrying,
            canRetrySession = canRetrySession,
            isDataStale = isDataStale,
            onRetryClick = onRetryClick,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun SyncFailedSheetContent(
    item: SyncQueueItem,
    isOnline: Boolean,
    isSyncing: Boolean,
    isRetrying: Boolean,
    onRetryClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    canRetrySession: Boolean = true,
    isDataStale: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val presentation = resolveSyncErrorPresentation(
        entityType = when (item.entityType) {
            SyncEntityType.CHILD -> SyncErrorEntityType.CHILD
            SyncEntityType.SCREENING -> SyncErrorEntityType.SCREENING
        },
        lastSyncError = item.lastSyncError,
    )
    val typeLabel = when (item.entityType) {
        SyncEntityType.CHILD -> stringResource(R.string.sync_item_type_child)
        SyncEntityType.SCREENING -> stringResource(R.string.sync_item_type_screening)
    }
    val itemTitle = stringResource(R.string.sync_item_title_format, typeLabel, item.childName)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(top = 12.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(color = colorScheme.errorContainer, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error_circle),
                contentDescription = null,
                tint = colorScheme.onErrorContainer,
                modifier = Modifier.size(28.dp),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(presentation.titleRes),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = itemTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )

        val formattedTimestamp = item.formattedTimestamp
        if (formattedTimestamp != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formattedTimestamp,
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(presentation.messageRes),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        if (presentation.canRetry) {
            val retryHintRes = when {
                !canRetrySession -> R.string.sync_sheet_relogin_retry_hint
                isDataStale -> R.string.sync_error_stale_message
                !isOnline -> R.string.sync_sheet_offline_retry_hint
                else -> null
            }
            if (retryHintRes != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(retryHintRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                StaturePrimaryButton(
                    text = stringResource(R.string.sync_sheet_retry),
                    loadingText = stringResource(R.string.sync_sheet_retrying),
                    isLoading = isRetrying,
                    enabled = isOnline && !isSyncing && !isRetrying && canRetrySession && !isDataStale,
                    onClick = onRetryClick,
                )
                TextButton(
                    onClick = onDismiss,
                    enabled = !isRetrying,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.sync_sheet_close),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.secondary,
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(24.dp))

            StatureSecondaryButton(
                text = stringResource(R.string.sync_sheet_close),
                onClick = onDismiss,
                contentColor = colorScheme.onSurface,
                borderColor = colorScheme.outline,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SyncFailedRetryableSheetPreview() {
    StatureTheme {
        SyncFailedSheetContent(
            item = SyncQueueItem(
                key = "SCREENING_1",
                entityType = SyncEntityType.SCREENING,
                entityId = "scr-1",
                childName = "Raka Pratama",
                timestampIso = "2026-11-10T01:25:00Z",
                status = SyncItemStatus.FAILED,
                lastSyncError = SYNC_ERROR_RETRY_EXHAUSTED,
            ),
            isOnline = true,
            isSyncing = false,
            isRetrying = false,
            onRetryClick = {},
            onDismiss = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SyncFailedChildInactiveSheetPreview() {
    StatureTheme {
        SyncFailedSheetContent(
            item = SyncQueueItem(
                key = "SCREENING_2",
                entityType = SyncEntityType.SCREENING,
                entityId = "scr-2",
                childName = "Fajar Ramadhan",
                timestampIso = "2026-11-03T02:30:00Z",
                status = SyncItemStatus.FAILED,
                lastSyncError = SYNC_ERROR_CHILD_INACTIVE,
            ),
            isOnline = true,
            isSyncing = false,
            isRetrying = false,
            onRetryClick = {},
            onDismiss = {},
        )
    }
}
