package com.stature.app.feature.history.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.ErrorContainer
import com.stature.app.core.ui.theme.InfoContainer
import com.stature.app.core.ui.theme.OnErrorContainer
import com.stature.app.core.ui.theme.OnInfoContainer
import com.stature.app.core.ui.theme.OnSuccessContainer
import com.stature.app.core.ui.theme.OnWarningContainer
import com.stature.app.core.ui.theme.SuccessContainer
import com.stature.app.core.ui.theme.SurfaceWhite
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.core.ui.theme.WarningContainer
import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val IndonesianLocale = Locale.forLanguageTag("id-ID")
private val TimeFormatter = DateTimeFormatter.ofPattern("HH.mm", IndonesianLocale)

/**
 * Kartu item riwayat skrining global: nama anak, jam skrining, tinggi badan, usia,
 * jenis kelamin, hasil klasifikasi, dan status sinkronisasi.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlobalScreeningItemCard(
    item: ActiveScreeningItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isChildInactive: Boolean = false,
) {
    val screening = item.screening

    val classification = when (screening.classification) {
        NutritionalStatus.SEVERELY_STUNTED ->
            PillStyle("Sangat pendek", ErrorContainer, OnErrorContainer, R.drawable.ic_error_circle)
        NutritionalStatus.STUNTED ->
            PillStyle("Pendek", WarningContainer, OnWarningContainer, R.drawable.ic_warning_triangle)
        NutritionalStatus.NORMAL ->
            PillStyle("Normal", SuccessContainer, OnSuccessContainer, R.drawable.ic_check_circle)
        NutritionalStatus.TALL ->
            PillStyle("Tinggi", InfoContainer, OnInfoContainer, R.drawable.ic_info_circle)
    }

    val sync = when (screening.syncStatus) {
        "SYNCED" -> PillStyle("Terkirim", SuccessContainer, OnSuccessContainer, R.drawable.ic_cloud_done)
        "SYNCING" -> PillStyle("Mengirim…", InfoContainer, OnInfoContainer, R.drawable.ic_clock)
        "FAILED" -> PillStyle("Gagal dikirim", ErrorContainer, OnErrorContainer, R.drawable.ic_detail_sync_problem)
        "PENDING" -> PillStyle("Menunggu dikirim", WarningContainer, OnWarningContainer, R.drawable.ic_clock)
        else -> PillStyle(screening.syncStatus, WarningContainer, OnWarningContainer, R.drawable.ic_clock)
    }

    val genderText = if (screening.gender == Gender.MALE) "Laki-laki" else "Perempuan"
    val heightText = "%.1f cm".format(IndonesianLocale, screening.heightCm)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = SurfaceWhite,
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = item.childName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DeepTeal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isChildInactive) {
                        Spacer(Modifier.width(8.dp))
                        Surface(shape = RoundedCornerShape(4.dp), color = DividerColor) {
                            Text(
                                text = "Nonaktif",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatScreenedAtTime(screening.screenedAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
            }

            Text(
                text = "$heightText · ${screening.ageMonths} bulan · $genderText",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )

            Spacer(Modifier.height(12.dp))

            // FlowRow: pil pindah baris bila layar sempit atau huruf diperbesar
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill(classification)
                StatusPill(sync)
            }
        }
    }
}

@Composable
private fun StatusPill(style: PillStyle) {
    Surface(shape = CircleShape, color = style.containerColor) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painter = painterResource(style.iconRes),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = style.contentColor,
            )
            Text(
                text = style.label,
                style = MaterialTheme.typography.labelMedium,
                color = style.contentColor,
            )
        }
    }
}

private data class PillStyle(
    val label: String,
    val containerColor: Color,
    val contentColor: Color,
    @DrawableRes val iconRes: Int,
)

private fun formatScreenedAtTime(isoUtc: String): String =
    runCatching {
        Instant.parse(isoUtc).atZone(ZoneId.of("Asia/Jakarta")).format(TimeFormatter)
    }.getOrDefault("")
