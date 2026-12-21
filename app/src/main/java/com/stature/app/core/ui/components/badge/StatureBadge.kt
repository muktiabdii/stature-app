package com.stature.app.core.ui.components.badge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Badge status Stature (mis. status Nonaktif / INACTIVE).
 * Mengikuti Design System §9.3.
 */
@Composable
fun StatureBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = Color(0xFFEFEFEF),
    contentColor: Color = TextSecondary,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
        )
    }
}
