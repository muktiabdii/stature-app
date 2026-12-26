package com.stature.app.feature.sync.components

import androidx.annotation.StringRes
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
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.feature.sync.SyncEntityType
import com.stature.app.feature.sync.SyncItemStatus
import com.stature.app.feature.sync.SyncQueueItem

internal const val SYNC_ERROR_RETRY_EXHAUSTED = "RETRY_EXHAUSTED"
private const val SYNC_ERROR_CHILD_INACTIVE = "CHILD_INACTIVE"
private const val SYNC_ERROR_CHILD_NOT_FOUND = "CHILD_NOT_FOUND"
private const val SYNC_ERROR_WORK_REGION_NOT_FOUND = "WORK_REGION_NOT_FOUND"
private const val SYNC_ERROR_MANUAL_REGION_MISMATCH = "MANUAL_REGION_MISMATCH"
private const val SYNC_ERROR_VALIDATION_ERROR = "VALIDATION_ERROR"
private const val SYNC_ERROR_VALIDATION_FAILED = "VALIDATION_FAILED"
private const val SYNC_ERROR_IDEMPOTENCY_CONFLICT = "IDEMPOTENCY_CONFLICT"
private const val SYNC_ERROR_FORBIDDEN_REGION = "FORBIDDEN_REGION"
private const val SYNC_ERROR_QUEUE_ENQUEUE_FAILED = "QUEUE_ENQUEUE_FAILED"

/**
 * Representasi visual dan hak aksi retry untuk item `FAILED`.
 *
 * Hanya `RETRY_EXHAUSTED` yang memiliki [canRetry] = `true`, sesuai mekanisme
 * `resetFailedForRetry` existing pada `ChildDao` dan `ScreeningDao`.
 */
internal data class SyncErrorPresentation(
    @param:StringRes val titleRes: Int,
    @param:StringRes val messageRes: Int,
    val canRetry: Boolean,
)

/**
 * Memetakan `lastSyncError` dan jenis entitas ke pesan pengguna dan aturan retry.
 */
internal fun resolveSyncErrorPresentation(
    entityType: SyncEntityType,
    lastSyncError: String?,
): SyncErrorPresentation {
    val normalizedError = lastSyncError?.trim()?.uppercase()
    return when (normalizedError) {
        SYNC_ERROR_RETRY_EXHAUSTED -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_retryable_title,
            messageRes = R.string.sync_sheet_retryable_message,
            canRetry = true,
        )

        SYNC_ERROR_CHILD_INACTIVE -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = when (entityType) {
                SyncEntityType.SCREENING -> R.string.sync_sheet_child_inactive_screening_message
                SyncEntityType.CHILD -> R.string.sync_sheet_child_inactive_child_message
            },
            canRetry = false,
        )

        SYNC_ERROR_IDEMPOTENCY_CONFLICT -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_idempotency_conflict_message,
            canRetry = false,
        )

        SYNC_ERROR_FORBIDDEN_REGION -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_forbidden_region_message,
            canRetry = false,
        )

        SYNC_ERROR_CHILD_NOT_FOUND -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_child_not_found_message,
            canRetry = false,
        )

        SYNC_ERROR_WORK_REGION_NOT_FOUND,
        SYNC_ERROR_MANUAL_REGION_MISMATCH,
        -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_region_mismatch_message,
            canRetry = false,
        )

        SYNC_ERROR_VALIDATION_ERROR,
        SYNC_ERROR_VALIDATION_FAILED,
        -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_validation_error_message,
            canRetry = false,
        )

        SYNC_ERROR_QUEUE_ENQUEUE_FAILED -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_queue_enqueue_failed_title,
            messageRes = R.string.sync_sheet_queue_enqueue_failed_message,
            canRetry = false,
        )

        else -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_generic_rejected_message,
            canRetry = false,
        )
    }
}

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
) {
    val colorScheme = MaterialTheme.colorScheme
    val presentation = resolveSyncErrorPresentation(
        entityType = item.entityType,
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
            if (!isOnline) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.sync_sheet_offline_retry_hint),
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
                    enabled = isOnline && !isSyncing && !isRetrying,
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
