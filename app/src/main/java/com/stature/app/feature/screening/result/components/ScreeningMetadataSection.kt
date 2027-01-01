package com.stature.app.feature.screening.result.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.pill.StatureStatusPill
import com.stature.app.core.ui.components.sync.SyncErrorEntityType
import com.stature.app.core.ui.components.sync.resolveScreeningMetadataHelperRes
import com.stature.app.core.ui.components.sync.resolveSyncStatusVisual
import com.stature.app.core.ui.components.sync.toThemeColors
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.TealGreen
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Kartu rincian hasil skrining, sesuai Hi-Fi: dua baris saja, yaitu Lokasi dan Status data.
 *
 * @param locationSource "GPS" atau "MANUAL".
 * @param locationNameText nama wilayah (dipakai saat manual; hanya tingkat desa yang ditampilkan).
 * @param syncStatusRaw "PENDING", "SYNCING", "SYNCED", atau "FAILED".
 * @param lastSyncError alasan kegagalan bila status `FAILED` (opsional).
 */
@Composable
fun ScreeningMetadataSection(
    locationSource: String,
    locationNameText: String,
    syncStatusRaw: String,
    modifier: Modifier = Modifier,
    lastSyncError: String? = null,
) {
    val isGps = locationSource.equals("GPS", ignoreCase = true)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            // Lokasi
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Lokasi",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(if (isGps) R.drawable.ic_my_location else R.drawable.ic_location_pin),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (isGps) DeepTeal else TealGreen,
                    )
                    Text(
                        text = if (isGps) {
                            "Lokasi otomatis"
                        } else {
                            val village = locationNameText.substringBefore(",").trim()
                                .ifBlank { "Wilayah manual" }
                            "$village (manual)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = DeepTeal,
                        textAlign = TextAlign.End,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(DividerColor),
            )

            // Status data
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Status data",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                SyncStatusChip(
                    syncStatusRaw = syncStatusRaw,
                    lastSyncError = lastSyncError,
                )
            }
            Text(
                text = stringResource(resolveScreeningMetadataHelperRes(syncStatusRaw, lastSyncError)),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun SyncStatusChip(
    syncStatusRaw: String,
    lastSyncError: String?,
) {
    val visual = resolveSyncStatusVisual(
        rawStatus = syncStatusRaw,
        entityType = SyncErrorEntityType.SCREENING,
        lastSyncError = lastSyncError,
    )
    val (container, content) = visual.tone.toThemeColors()
    StatureStatusPill(
        label = stringResource(visual.labelRes),
        containerColor = container,
        contentColor = content,
        iconRes = visual.iconRes,
    )
}
