package com.stature.app.feature.screening.result.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stature.app.R
import com.stature.app.domain.model.NutritionalStatus

/**
 * Kartu hasil klasifikasi status gizi stunting.
 *
 * Sesuai Hi-Fi: warna kartu, ikon, dan teks mengikuti hasil (Normal, Pendek, Sangat pendek,
 * Tinggi), dengan label "HASIL INFERENSI" di kanan atas, judul besar, dan keterangan singkat.
 * Warna diambil dari Hi-Fi; ganti dengan token status theme bila sudah tersedia.
 */
@Composable
fun ClassificationResultCard(
    classification: NutritionalStatus,
    modifier: Modifier = Modifier,
) {
    val style = classification.toCardStyle()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = style.container,
        border = BorderStroke(1.dp, style.border),
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                // Dibaca sebagai satu kalimat oleh pembaca layar.
                contentDescription = "Hasil skrining: ${style.title}. ${style.description}"
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(style.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(style.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = Color.White,
                    )
                }
                val resultLabel = stringResource(R.string.screening_result_label)
                Text(
                    text = resultLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = style.content,
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = style.title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = style.content,
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = style.description,
                style = MaterialTheme.typography.bodyMedium,
                color = style.content,
            )
        }
    }
}

private data class ClassificationCardStyle(
    val title: String,
    val description: String,
    val iconRes: Int,
    val container: Color,
    val border: Color,
    val accent: Color,
    val content: Color,
)

private fun NutritionalStatus.toCardStyle(): ClassificationCardStyle = when (this) {
    NutritionalStatus.NORMAL -> ClassificationCardStyle(
        title = "Normal",
        description = "Tinggi badan anak sesuai ukuran umum untuk usianya.",
        iconRes = R.drawable.ic_result_normal,
        container = Color(0xFFE3F2EC),
        border = Color(0xFFB8DFD1),
        accent = Color(0xFF2C6B55),
        content = Color(0xFF1F4F3F),
    )
    NutritionalStatus.STUNTED -> ClassificationCardStyle(
        title = "Pendek",
        description = "Tinggi badan anak di bawah ukuran umum untuk usianya.",
        iconRes = R.drawable.ic_result_stunted,
        container = Color(0xFFFCF0DA),
        border = Color(0xFFF6DCAB),
        accent = Color(0xFFE8A13B),
        content = Color(0xFF6B4308),
    )
    NutritionalStatus.SEVERELY_STUNTED -> ClassificationCardStyle(
        title = "Sangat pendek",
        description = "Tinggi badan anak jauh di bawah ukuran umum untuk usianya.",
        iconRes = R.drawable.ic_result_severely_stunted,
        container = Color(0xFFFBE6E6),
        border = Color(0xFFF3C2C2),
        accent = Color(0xFFB84545),
        content = Color(0xFF8F2F2F),
    )
    NutritionalStatus.TALL -> ClassificationCardStyle(
        title = "Tinggi",
        description = "Tinggi badan anak di atas ukuran umum untuk usianya.",
        iconRes = R.drawable.ic_result_tall,
        container = Color(0xFFE4ECF6),
        border = Color(0xFFBFD5ED),
        accent = Color(0xFF4A6E9E),
        content = Color(0xFF2F4B73),
    )
}
