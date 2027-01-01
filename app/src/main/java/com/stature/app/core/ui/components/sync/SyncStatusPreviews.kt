package com.stature.app.core.ui.components.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.pill.StatureStatusPill
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.feature.home.HomeUiState
import com.stature.app.feature.home.components.HomeSyncStatusCard
import com.stature.app.feature.screening.result.components.ScreeningMetadataSection
import com.stature.app.feature.sync.SyncEntityType
import com.stature.app.feature.sync.SyncItemStatus
import com.stature.app.feature.sync.SyncQueueItem
import com.stature.app.feature.sync.components.SyncQueueItemCard

@OptIn(ExperimentalLayoutApi::class)
@Preview(showBackground = true, name = "Sync Pills — All Statuses")
@Composable
private fun SyncStatusPillsPreview() {
    StatureTheme {
        Surface {
            val samples = listOf(
                resolveSyncStatusVisual("PENDING", SyncErrorEntityType.SCREENING),
                resolveSyncStatusVisual("SYNCING", SyncErrorEntityType.SCREENING),
                resolveSyncStatusVisual("SYNCED", SyncErrorEntityType.SCREENING),
                resolveSyncStatusVisual("FAILED", SyncErrorEntityType.SCREENING),
                resolveSyncStatusVisual("FAILED", SyncErrorEntityType.SCREENING, SYNC_ERROR_CHILD_INACTIVE),
                resolveSyncStatusVisual("CONFLICT", SyncErrorEntityType.CHILD),
                resolveSyncStatusVisual("UNKNOWN_VALUE", SyncErrorEntityType.SCREENING),
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                samples.forEach { visual ->
                    val (container, content) = visual.tone.toThemeColors()
                    StatureStatusPill(
                        label = stringResource(visual.labelRes),
                        containerColor = container,
                        contentColor = content,
                        iconRes = visual.iconRes,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, name = "Screening Detail Notices — PENDING vs SYNCING")
@Composable
private fun ScreeningSyncNoticesPreview() {
    StatureTheme {
        Surface {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                listOf("PENDING", "SYNCING").forEach { raw ->
                    val spec = resolveScreeningSyncNotice(raw)
                    if (spec != null) {
                        val (container, content) = spec.tone.toThemeColors()
                        StatureBanner(
                            title = stringResource(spec.titleRes),
                            message = stringResource(spec.messageRes),
                            iconRes = spec.iconRes,
                            containerColor = container,
                            contentColor = content,
                            iconTint = content,
                        )
                    }
                }
                val (syncedBg, syncedFg) = SyncStatusTone.SUCCESS.toThemeColors()
                StatureBanner(
                    message = stringResource(R.string.screening_detail_synced_notice),
                    iconRes = R.drawable.ic_detail_shield,
                    containerColor = syncedBg,
                    contentColor = syncedFg,
                    iconTint = syncedFg,
                )
            }
        }
    }
}

@Preview(showBackground = true, name = "Screening Result Metadata — All Statuses")
@Composable
private fun ScreeningMetadataStatusesPreview() {
    StatureTheme {
        Surface {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ScreeningMetadataSection("GPS", "", "PENDING")
                ScreeningMetadataSection("GPS", "", "SYNCING")
                ScreeningMetadataSection("GPS", "", "SYNCED")
                ScreeningMetadataSection("MANUAL", "Desa Sumberejo", "FAILED")
                ScreeningMetadataSection("GPS", "", "FAILED", lastSyncError = SYNC_ERROR_CHILD_INACTIVE)
            }
        }
    }
}

@Preview(showBackground = true, name = "Sync Queue Cards — All Active Statuses")
@Composable
private fun SyncQueueItemCardsPreview() {
    StatureTheme {
        Surface {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SyncQueueItemCard(
                    item = SyncQueueItem("c1", SyncEntityType.CHILD, "1", "Budi Santoso", "2026-11-10T01:40:00Z", SyncItemStatus.CONFLICT, "VERSION_CONFLICT"),
                )
                SyncQueueItemCard(
                    item = SyncQueueItem("s1", SyncEntityType.SCREENING, "2", "Raka Pratama", "2026-11-10T01:30:00Z", SyncItemStatus.FAILED, SYNC_ERROR_RETRY_EXHAUSTED),
                )
                SyncQueueItemCard(
                    item = SyncQueueItem("s2", SyncEntityType.SCREENING, "3", "Fajar Ramadhan", "2026-11-10T01:20:00Z", SyncItemStatus.FAILED, SYNC_ERROR_CHILD_INACTIVE),
                )
                SyncQueueItemCard(
                    item = SyncQueueItem("s3", SyncEntityType.SCREENING, "4", "Naura Aulia", "2026-11-10T01:10:00Z", SyncItemStatus.SYNCING, null),
                )
                SyncQueueItemCard(
                    item = SyncQueueItem("s4", SyncEntityType.SCREENING, "5", "Siti Aminah", "2026-11-10T01:00:00Z", SyncItemStatus.PENDING, null),
                )
            }
        }
    }
}

@Preview(showBackground = true, name = "Home Aggregation — Conflict Only vs Failed + Conflict")
@Composable
private fun HomeSyncAggregationPreview() {
    StatureTheme {
        Surface {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HomeSyncStatusCard(
                    uiState = HomeUiState(isLoading = false, conflictCount = 2, failedCount = 0),
                    onSendNowClick = {},
                    onViewDetailClick = {},
                )
                HomeSyncStatusCard(
                    uiState = HomeUiState(isLoading = false, conflictCount = 1, failedCount = 2),
                    onSendNowClick = {},
                    onViewDetailClick = {},
                )
            }
        }
    }
}
