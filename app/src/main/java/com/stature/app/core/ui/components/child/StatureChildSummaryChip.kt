package com.stature.app.core.ui.components.child

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Kartu ringkasan anak satu baris resmi Stature (Design System §8.3 & §9.1).
 *
 * Menampilkan nama anak (teks tebal) beserta atribut usia, jenis kelamin, dan tinggi badan
 * yang dipisahkan oleh titik tengah (`·`).
 *
 * @param name nama profil anak.
 * @param ageText usia dalam teks (mis. "18 bulan").
 * @param genderText jenis kelamin dalam teks (mis. "Laki-laki" / "Perempuan").
 * @param heightCmText tinggi badan dalam teks (mis. "78.0 cm").
 */
@Composable
fun StatureChildSummaryChip(
    name: String,
    ageText: String,
    genderText: String,
    heightCmText: String,
    modifier: Modifier = Modifier,
) {
    val details = listOf(ageText, genderText, heightCmText).filter { it.isNotBlank() }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    append(name)
                }
                details.forEach { detail ->
                    append(" · ")
                    append(detail)
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}
