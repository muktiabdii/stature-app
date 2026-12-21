package com.stature.app.feature.screening.result.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.LocalStatusColors
import com.stature.app.domain.model.NutritionalStatus

/**
 * Kartu hasil klasifikasi status gizi stunting.
 *
 * Mengikuti Design System §2.4 & §9.1.
 * Pemetaan warna, ikon, label Indonesia (utama), dan label Inggris (subteks miring).
 */
@Composable
fun ClassificationResultCard(
    classification: NutritionalStatus,
    modifier: Modifier = Modifier,
) {
    val statusColors = LocalStatusColors.current
    val colorScheme = MaterialTheme.colorScheme

    val (labelIndonesian, labelEnglish, iconRes, containerColor, contentColor) = when (classification) {
        NutritionalStatus.SEVERELY_STUNTED -> ClassificationCardStyle(
            labelIndonesian = "Sangat pendek",
            labelEnglish = "Severely stunted",
            iconRes = R.drawable.ic_error,
            containerColor = colorScheme.errorContainer,
            contentColor = colorScheme.onErrorContainer,
        )
        NutritionalStatus.STUNTED -> ClassificationCardStyle(
            labelIndonesian = "Pendek",
            labelEnglish = "Stunted",
            iconRes = R.drawable.ic_error,
            containerColor = statusColors.warningContainer,
            contentColor = statusColors.onWarningContainer,
        )
        NutritionalStatus.NORMAL -> ClassificationCardStyle(
            labelIndonesian = "Normal",
            labelEnglish = "Normal",
            iconRes = R.drawable.ic_check_circle,
            containerColor = statusColors.successContainer,
            contentColor = statusColors.onSuccessContainer,
        )
        NutritionalStatus.TALL -> ClassificationCardStyle(
            labelIndonesian = "Tinggi",
            labelEnglish = "Tall",
            iconRes = R.drawable.ic_info,
            containerColor = statusColors.infoContainer,
            contentColor = statusColors.onInfoContainer,
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = contentColor,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = labelIndonesian,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                Text(
                    text = labelEnglish,
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    color = contentColor.copy(alpha = 0.8f),
                )
            }
        }
    }
}

private data class ClassificationCardStyle(
    val labelIndonesian: String,
    val labelEnglish: String,
    val iconRes: Int,
    val containerColor: Color,
    val contentColor: Color,
)
