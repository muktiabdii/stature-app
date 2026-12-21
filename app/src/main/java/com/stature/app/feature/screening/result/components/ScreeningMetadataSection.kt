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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stature.app.core.ui.components.badge.StatureBadge
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.TextSecondary

private val TextPrimary = Color(0xFF081E26)
private val ItemDividerColor = Color(0xFFF0F4F3)

/**
 * Kartu metadata informasi pendukung hasil skrining.
 *
 * Mengikuti Design System §8.3 & §9.1.
 */
@Composable
fun ScreeningMetadataSection(
    screenedAtFormatted: String,
    heightCmText: String,
    ageText: String,
    locationSource: String,
    locationNameText: String,
    syncStatusText: String,
    modifier: Modifier = Modifier,
) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetadataItem(
                label = "Waktu pemeriksaan",
                value = screenedAtFormatted,
            )
            ItemDivider()

            MetadataItem(
                label = "Tinggi badan",
                value = heightCmText,
                emphasized = true,
            )
            ItemDivider()

            MetadataItem(
                label = "Usia saat diperiksa",
                value = ageText,
            )
            ItemDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Lokasi pemeriksaan",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    Text(
                        text = locationNameText.ifBlank { if (locationSource == "GPS") "GPS Otomatis" else "Wilayah Manual" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary,
                    )
                }
                StatureBadge(text = if (locationSource == "GPS") "GPS" else "Manual")
            }
            ItemDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Status sinkronisasi",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    Text(
                        text = syncStatusText,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                    )
                }
                StatureBadge(text = syncStatusText)
            }
        }
    }
}

@Composable
private fun MetadataItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
            color = TextPrimary,
        )
    }
}

@Composable
private fun ItemDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ItemDividerColor),
    )
}
