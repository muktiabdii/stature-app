package com.stature.app.feature.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.feature.sync.components.OfflineStatusChip
import com.stature.app.feature.sync.components.SyncAllDoneEmptyState
import com.stature.app.feature.sync.components.SyncFailedItemBottomSheet
import com.stature.app.feature.sync.components.SyncQueueItemCard
import com.stature.app.feature.sync.components.SyncSectionHeader
import com.stature.app.feature.sync.components.SyncSummaryCard

/**
 * Layar utama sinkronisasi data (Kirim Data).
 *
 * Menampilkan ringkasan status sinkronisasi (`PENDING`, `SYNCING`, `FAILED`, `CONFLICT`),
 * kondisi konektivitas, pemicu sinkronisasi manual, daftar antrean terkelompok,
 * serta empty state saat seluruh antrean bersih.
 *
 * Interaksi item `FAILED` menampilkan bottom sheet detail kegagalan (Tahap 5.8).
 * Callback [onConflictClick] disediakan untuk integrasi layar resolusi konflik Tahap 5.9.
 */
@Composable
fun SyncScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    notificationMessageRes: Int? = null,
    onNotificationShown: () -> Unit = {},
    onConflictClick: (childId: String) -> Unit = {},
    viewModel: SyncViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val notificationText = notificationMessageRes?.let { stringResource(it) }

    LaunchedEffect(notificationMessageRes, notificationText) {
        if (notificationMessageRes != null && notificationText != null) {
            onNotificationShown()
            snackbarHostState.showSnackbar(notificationText)
        }
    }

    SyncScreenContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBackClick = onBackClick,
        onManualSyncClick = viewModel::onManualSyncClick,
        onFailedItemClick = viewModel::onFailedItemClick,
        onRetryFailedItemClick = viewModel::onRetryFailedItemClick,
        onDismissFailedItemSheet = viewModel::onDismissFailedItemSheet,
        onConflictClick = onConflictClick,
        modifier = modifier,
    )
}

@Composable
internal fun SyncScreenContent(
    uiState: SyncUiState,
    onBackClick: () -> Unit,
    onManualSyncClick: () -> Unit,
    onFailedItemClick: (SyncQueueItem) -> Unit,
    onRetryFailedItemClick: () -> Unit,
    onDismissFailedItemSheet: () -> Unit,
    onConflictClick: (childId: String) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colorScheme = MaterialTheme.colorScheme

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            StatureTopAppBar(
                title = stringResource(R.string.sync_screen_title),
                onBackClick = onBackClick,
                actions = {
                    if (!uiState.isOnline) {
                        OfflineStatusChip()
                    }
                },
            )
        },
        bottomBar = {
            val formattedLastSync = uiState.formattedLastSuccessfulSyncAt
            if (!uiState.isLoading && formattedLastSync != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colorScheme.background)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.sync_last_success_format, formattedLastSync),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
    ) { paddingValues ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = colorScheme.primary)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "summary_card") {
                SyncSummaryCard(
                    pendingCount = uiState.pendingCount,
                    syncingCount = uiState.syncingCount,
                    failedCount = uiState.failedCount,
                    conflictCount = uiState.conflictCount,
                    isSyncing = uiState.isSyncing,
                    canTriggerManualSync = uiState.canTriggerManualSync,
                    onManualSyncClick = onManualSyncClick,
                )
            }

            if (!uiState.isOnline) {
                item(key = "offline_message") {
                    Text(
                        text = stringResource(R.string.sync_offline_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            } else if (uiState.conflictCount > 0 && uiState.pendingCount == 0 && !uiState.isSyncing) {
                item(key = "conflict_only_hint") {
                    Text(
                        text = stringResource(R.string.sync_conflict_only_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            if (uiState.errorMessage != null || uiState.hasEnqueueError || uiState.hasRetryError) {
                item(key = "error_banner") {
                    val message = when {
                        uiState.errorMessage != null -> uiState.errorMessage.ifBlank {
                            stringResource(R.string.sync_error_load_failed)
                        }
                        uiState.hasRetryError -> stringResource(R.string.sync_error_retry_failed)
                        else -> stringResource(R.string.sync_error_enqueue_failed)
                    }
                    StatureBanner(
                        message = message,
                        type = StatureBannerType.Error,
                    )
                }
            }

            if (uiState.isAllSynced) {
                item(key = "all_synced_empty_state") {
                    SyncAllDoneEmptyState(
                        modifier = Modifier.padding(top = 48.dp),
                    )
                }
            } else {
                if (uiState.conflictItems.isNotEmpty()) {
                    item(key = "header_conflict") {
                        SyncSectionHeader(title = stringResource(R.string.sync_section_conflict))
                    }
                    items(
                        items = uiState.conflictItems,
                        key = { it.key },
                    ) { item ->
                        SyncQueueItemCard(
                            item = item,
                            onClick = if (item.entityType == SyncEntityType.CHILD) {
                                { onConflictClick(item.entityId) }
                            } else {
                                null
                            },
                        )
                    }
                }

                if (uiState.failedItems.isNotEmpty()) {
                    item(key = "header_failed") {
                        SyncSectionHeader(title = stringResource(R.string.sync_section_attention))
                    }
                    items(
                        items = uiState.failedItems,
                        key = { it.key },
                    ) { item ->
                        SyncQueueItemCard(
                            item = item,
                            onClick = { onFailedItemClick(item) },
                        )
                    }
                }

                if (uiState.syncingItems.isNotEmpty()) {
                    item(key = "header_syncing") {
                        SyncSectionHeader(title = stringResource(R.string.sync_section_sending))
                    }
                    items(
                        items = uiState.syncingItems,
                        key = { it.key },
                    ) { item ->
                        SyncQueueItemCard(item = item)
                    }
                }

                if (uiState.pendingItems.isNotEmpty()) {
                    item(key = "header_pending") {
                        SyncSectionHeader(title = stringResource(R.string.sync_section_pending))
                    }
                    items(
                        items = uiState.pendingItems,
                        key = { it.key },
                    ) { item ->
                        SyncQueueItemCard(item = item)
                    }
                }
            }
        }
    }

    val selectedFailedItem = uiState.selectedFailedItem
    if (selectedFailedItem != null) {
        SyncFailedItemBottomSheet(
            item = selectedFailedItem,
            isOnline = uiState.isOnline,
            isSyncing = uiState.isSyncing,
            isRetrying = uiState.isRetryingFailedItem,
            onRetryClick = onRetryFailedItemClick,
            onDismiss = onDismissFailedItemSheet,
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SyncScreenOnlinePreview() {
    StatureTheme {
        SyncScreenContent(
            uiState = SyncUiState(
                isLoading = false,
                isOnline = true,
                isSyncing = false,
                pendingCount = 2,
                syncingCount = 0,
                failedCount = 1,
                conflictCount = 1,
                conflictItems = listOf(
                    SyncQueueItem(
                        key = "CHILD_1",
                        entityType = SyncEntityType.CHILD,
                        entityId = "child-1",
                        childName = "Budi Santoso",
                        timestampIso = "2026-11-10T01:40:00Z",
                        status = SyncItemStatus.CONFLICT,
                        lastSyncError = "VERSION_CONFLICT",
                    ),
                ),
                failedItems = listOf(
                    SyncQueueItem(
                        key = "SCREENING_1",
                        entityType = SyncEntityType.SCREENING,
                        entityId = "scr-1",
                        childName = "Fajar Ramadhan",
                        timestampIso = "2026-11-03T02:30:00Z",
                        status = SyncItemStatus.FAILED,
                        lastSyncError = "CHILD_INACTIVE",
                    ),
                ),
                pendingItems = listOf(
                    SyncQueueItem(
                        key = "SCREENING_2",
                        entityType = SyncEntityType.SCREENING,
                        entityId = "scr-2",
                        childName = "Naura Aulia",
                        timestampIso = "2026-11-10T01:40:00Z",
                        status = SyncItemStatus.PENDING,
                        lastSyncError = null,
                    ),
                    SyncQueueItem(
                        key = "SCREENING_3",
                        entityType = SyncEntityType.SCREENING,
                        entityId = "scr-3",
                        childName = "Raka Pratama",
                        timestampIso = "2026-11-10T01:25:00Z",
                        status = SyncItemStatus.PENDING,
                        lastSyncError = null,
                    ),
                ),
                lastSuccessfulSyncAt = "2026-11-10T01:40:00Z",
            ),
            onBackClick = {},
            onManualSyncClick = {},
            onFailedItemClick = {},
            onRetryFailedItemClick = {},
            onDismissFailedItemSheet = {},
            onConflictClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SyncScreenOfflinePreview() {
    StatureTheme {
        SyncScreenContent(
            uiState = SyncUiState(
                isLoading = false,
                isOnline = false,
                pendingCount = 1,
                failedCount = 1,
                failedItems = listOf(
                    SyncQueueItem(
                        key = "SCREENING_1",
                        entityType = SyncEntityType.SCREENING,
                        entityId = "scr-1",
                        childName = "Fajar Ramadhan",
                        timestampIso = "2026-11-03T02:30:00Z",
                        status = SyncItemStatus.FAILED,
                        lastSyncError = "RETRY_EXHAUSTED",
                    ),
                ),
                pendingItems = listOf(
                    SyncQueueItem(
                        key = "SCREENING_2",
                        entityType = SyncEntityType.SCREENING,
                        entityId = "scr-2",
                        childName = "Naura Aulia",
                        timestampIso = "2026-11-10T01:40:00Z",
                        status = SyncItemStatus.PENDING,
                        lastSyncError = null,
                    ),
                ),
                lastSuccessfulSyncAt = "2026-11-10T01:40:00Z",
            ),
            onBackClick = {},
            onManualSyncClick = {},
            onFailedItemClick = {},
            onRetryFailedItemClick = {},
            onDismissFailedItemSheet = {},
            onConflictClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SyncScreenEmptyPreview() {
    StatureTheme {
        SyncScreenContent(
            uiState = SyncUiState(
                isLoading = false,
                isOnline = true,
                lastSuccessfulSyncAt = "2026-11-10T01:40:00Z",
            ),
            onBackClick = {},
            onManualSyncClick = {},
            onFailedItemClick = {},
            onRetryFailedItemClick = {},
            onDismissFailedItemSheet = {},
            onConflictClick = {},
        )
    }
}
