package com.stature.app.feature.screening.form.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.badge.StatureBadge
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Enum mode lokasi yang didukung saat skrining.
 */
enum class LocationMode {
    GPS,
    MANUAL,
}

private val RegionBackground = Color(0xFFECF1EF)

/**
 * Kartu pemilih sumber lokasi (GPS vs Wilayah Manual Desa).
 *
 * Mengikuti Design System §8.8 & §9.4.
 */
@Composable
fun LocationSelectorCard(
    locationMode: LocationMode,
    onLocationModeChanged: (LocationMode) -> Unit,
    latitude: Double?,
    longitude: Double?,
    isFetchingGps: Boolean,
    gpsErrorText: String?,
    workRegionText: String,
    onRequestGpsPermission: () -> Unit,
    onRetryGps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Lokasi pemeriksaan",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
        )

        // Segmented selector (GPS vs Manual)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(RegionBackground)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LocationOptionChip(
                text = "GPS Otomatis",
                iconRes = R.drawable.ic_location_pin,
                isSelected = locationMode == LocationMode.GPS,
                onClick = {
                    onLocationModeChanged(LocationMode.GPS)
                    onRequestGpsPermission()
                },
                modifier = Modifier.weight(1f),
            )

            LocationOptionChip(
                text = "Wilayah Manual",
                iconRes = R.drawable.ic_icon_location_administrative,
                isSelected = locationMode == LocationMode.MANUAL,
                onClick = { onLocationModeChanged(LocationMode.MANUAL) },
                modifier = Modifier.weight(1f),
            )
        }

        // Tampilan konten berdasarkan mode terpilih
        when (locationMode) {
            LocationMode.GPS -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, DividerColor),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_location_pin),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = DeepTeal,
                                )
                                Text(
                                    text = "Koordinat GPS",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }

                            StatureBadge(text = "GPS")
                        }

                        if (isFetchingGps) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = DeepTeal,
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Mencari lokasi GPS…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        } else if (latitude != null && longitude != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Lintang: %.6f, Bujur: %.6f".format(latitude, longitude),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Koordinat berhasil diperoleh secara otomatis.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }

                            OutlinedButton(
                                onClick = onRetryGps,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = "Ambil Ulang Lokasi",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DeepTeal,
                                )
                            }
                        } else {
                            if (gpsErrorText != null) {
                                StatureBanner(
                                    message = gpsErrorText,
                                    type = StatureBannerType.Info,
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = onRetryGps,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(36.dp),
                                ) {
                                    Text(
                                        text = "Coba Lagi GPS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = DeepTeal,
                                    )
                                }

                                Text(
                                    text = "atau pilih Wilayah Manual di atas",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            LocationMode.MANUAL -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RegionBackground,
                    border = BorderStroke(1.dp, DividerColor),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_icon_location_administrative),
                            contentDescription = null,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(20.dp),
                            tint = DeepTeal,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = workRegionText.ifBlank { "Wilayah Kerja Nakes" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                StatureBadge(text = "Manual")
                            }
                            Text(
                                text = "Sesuai wilayah kerja desa/kelurahan Anda.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocationOptionChip(
    text: String,
    iconRes: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
        border = if (isSelected) BorderStroke(1.dp, DividerColor) else null,
        modifier = modifier.height(40.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (isSelected) DeepTeal else TextSecondary,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) DeepTeal else TextSecondary,
            )
        }
    }
}
