package com.stature.app.feature.history.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.badge.StatureBadge
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.LocalStatusColors
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TextPrimary = Color(0xFF081E26)

/**
 * Kartu item riwayat skrining global yang menampilkan nama anak, gender, hasil klasifikasi,
 * usia, tinggi badan, lokasi, dan status sinkronisasi.
 */
@Composable
fun GlobalScreeningItemCard(
    item: ActiveScreeningItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screening = item.screening
    val statusColors = LocalStatusColors.current
    val colorScheme = MaterialTheme.colorScheme

    val (label, containerColor, contentColor, iconRes) = when (screening.classification) {
        NutritionalStatus.SEVERELY_STUNTED -> ClassificationStyle(
            label = "Sangat pendek",
            containerColor = colorScheme.errorContainer,
            contentColor = colorScheme.onErrorContainer,
            iconRes = R.drawable.ic_error,
        )
        NutritionalStatus.STUNTED -> ClassificationStyle(
            label = "Pendek",
            containerColor = statusColors.warningContainer,
            contentColor = statusColors.onWarningContainer,
            iconRes = R.drawable.ic_error,
        )
        NutritionalStatus.NORMAL -> ClassificationStyle(
            label = "Normal",
            containerColor = statusColors.successContainer,
            contentColor = statusColors.onSuccessContainer,
            iconRes = R.drawable.ic_check_circle,
        )
        NutritionalStatus.TALL -> ClassificationStyle(
            label = "Tinggi",
            containerColor = statusColors.infoContainer,
            contentColor = statusColors.onInfoContainer,
            iconRes = R.drawable.ic_info,
        )
    }

    val syncStatusText = when (screening.syncStatus) {
        "PENDING" -> "Menunggu dikirim"
        "SYNCING" -> "Mengirim…"
        "SYNCED" -> "Terkirim"
        "FAILED" -> "Gagal dikirim"
        else -> screening.syncStatus
    }

    val genderText = if (screening.gender == Gender.MALE) "Laki-laki" else "Perempuan"

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header nama anak & gender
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
                        text = item.childName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Text(
                        text = "$genderText • ${formatScreenedAtDate(screening.screenedAt)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                }

                StatureBadge(text = syncStatusText)
            }

            // Body tinggi badan & badge klasifikasi
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "%.1f cm".format(screening.heightCm),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Usia ${screening.ageMonths} bulan",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = containerColor,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = contentColor,
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = contentColor,
                        )
                    }
                }
            }

            // Footer badge sumber lokasi
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatureBadge(text = if (screening.locationSource == "GPS") "GPS" else "Manual")
            }
        }
    }
}

private data class ClassificationStyle(
    val label: String,
    val containerColor: Color,
    val contentColor: Color,
    val iconRes: Int,
)

private fun formatScreenedAtDate(isoUtc: String): String {
    if (isoUtc.isBlank()) return ""
    return try {
        val instant = Instant.parse(isoUtc)
        val zdt = instant.atZone(ZoneId.of("Asia/Jakarta"))
        val formatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'WIB'", Locale.forLanguageTag("id-ID"))
        zdt.format(formatter)
    } catch (_: Exception) {
        isoUtc
    }
}
