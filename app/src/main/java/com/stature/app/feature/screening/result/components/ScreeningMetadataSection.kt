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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.TextSecondary

private val ValueColor = Color(0xFF003541)
private val GpsIconColor = Color(0xFF036A66)
private val ManualIconColor = Color(0xFFE8A13B)
private val RowDividerColor = Color(0xFFE9EEED)

/**
 * Kartu rincian hasil skrining, sesuai Hi-Fi: dua baris saja, yaitu Lokasi dan Status data.
 *
 * @param locationSource "GPS" atau "MANUAL".
 * @param locationNameText nama wilayah (dipakai saat manual; hanya tingkat desa yang ditampilkan).
 * @param syncStatusRaw "PENDING", "SYNCING", "SYNCED", atau "FAILED".
 */
@Composable
fun ScreeningMetadataSection(
    locationSource: String,
    locationNameText: String,
    syncStatusRaw: String,
    modifier: Modifier = Modifier,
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
                        tint = if (isGps) GpsIconColor else ManualIconColor,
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
                        color = ValueColor,
                        textAlign = TextAlign.End,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(RowDividerColor),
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
                SyncStatusChip(syncStatusRaw)
            }
            Text(
                text = syncHelperText(syncStatusRaw),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private data class SyncChipStyle(
    val label: String,
    val iconRes: Int,
    val container: Color,
    val content: Color,
)

private fun syncChipStyle(syncStatusRaw: String): SyncChipStyle = when (syncStatusRaw) {
    "SYNCED" -> SyncChipStyle("Terkirim", R.drawable.ic_cloud_done, Color(0xFFE3F2EC), Color(0xFF1F4F3F))
    "SYNCING" -> SyncChipStyle("Mengirim…", R.drawable.ic_clock, Color(0xFFE4ECF6), Color(0xFF2F4B73))
    "FAILED" -> SyncChipStyle("Gagal dikirim", R.drawable.ic_exclamation, Color(0xFFFBE6E6), Color(0xFF8F2F2F))
    else -> SyncChipStyle("Menunggu dikirim", R.drawable.ic_clock, Color(0xFFFCF0DA), Color(0xFF6B4308))
}

private fun syncHelperText(syncStatusRaw: String): String = when (syncStatusRaw) {
    "SYNCED" -> "Tersimpan di server Dinas Kesehatan."
    "FAILED" -> "Tersimpan di HP ini. Pengiriman akan dicoba ulang otomatis saat ada internet."
    else -> "Tersimpan di HP ini. Dikirim otomatis saat ada internet."
}

@Composable
private fun SyncStatusChip(syncStatusRaw: String) {
    val style = syncChipStyle(syncStatusRaw)
    Row(
        modifier = Modifier
            .height(26.dp)
            .background(style.container, CircleShape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            painter = painterResource(style.iconRes),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = style.content,
        )
        Text(
            text = style.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = style.content,
        )
    }
}
