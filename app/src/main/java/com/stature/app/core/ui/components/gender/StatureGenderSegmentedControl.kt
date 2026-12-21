package com.stature.app.core.ui.components.gender

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.OutlineColor
import com.stature.app.core.ui.theme.SurfaceWhite
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Segmented Control untuk pemilihan jenis kelamin (Laki-laki / Perempuan).
 * Mengikuti Design System §256.
 */
@Composable
fun StatureGenderSegmentedControl(
    selectedGender: String, // "MALE" atau "FEMALE"
    onGenderSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Jenis kelamin",
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .border(1.dp, OutlineColor, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceWhite),
        ) {
            val isMale = selectedGender.equals("MALE", ignoreCase = true)

            // Laki-laki
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .background(if (isMale) DeepTeal else Color.Transparent)
                    .clickable { onGenderSelected("MALE") },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Laki-laki",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isMale) Color.White else TextSecondary,
                )
            }

            // Perempuan
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .background(if (!isMale) DeepTeal else Color.Transparent)
                    .clickable { onGenderSelected("FEMALE") },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Perempuan",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (!isMale) Color.White else TextSecondary,
                )
            }
        }
    }
}
