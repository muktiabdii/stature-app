package com.stature.app.core.ui.components.gender

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.TextSecondary

private val TrackColor = Color(0xFFE6ECEB)
private val SelectedTextColor = Color(0xFF263B43)

private const val MALE = "MALE"
private const val FEMALE = "FEMALE"

/**
 * Segmented Control untuk pemilihan jenis kelamin (Laki-laki / Perempuan).
 *
 * Sesuai Hi-Fi: satu wadah abu-abu tanpa border, dan opsi aktif berupa pill putih
 * (dengan bayangan tipis) yang bergeser di dalam wadah. Jika belum ada yang dipilih,
 * pill disembunyikan.
 */
@Composable
fun StatureGenderSegmentedControl(
    selectedGender: String, // "MALE" atau "FEMALE"; selain itu dianggap belum dipilih
    onGenderSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Jenis kelamin",
    labelColor: Color = TextSecondary,
    height: Dp = 48.dp,
    contentPadding: Dp = 4.dp,
    enabled: Boolean = true,
) {
    val isMale = selectedGender.equals(MALE, ignoreCase = true)
    val isFemale = selectedGender.equals(FEMALE, ignoreCase = true)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = labelColor,
            )
            if (!enabled) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lock),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = TextSecondary,
                    )
                    Text(
                        text = "Terkunci",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(12.dp))
                .background(TrackColor)
                .padding(contentPadding),
        ) {
            val itemWidth = maxWidth / 2
            val pillOffset by animateDpAsState(
                targetValue = if (isFemale) itemWidth else 0.dp,
                label = "genderPillOffset",
            )
            val pillAlpha by animateFloatAsState(
                targetValue = if (isMale || isFemale) 1f else 0f,
                label = "genderPillAlpha",
            )

            // Pill putih untuk opsi aktif
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .alpha(pillAlpha)
                    .shadow(elevation = 2.dp, shape = RoundedCornerShape(8.dp))
                    .background(Color.White, RoundedCornerShape(8.dp)),
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .selectableGroup(),
            ) {
                GenderOption(
                    text = "Laki-laki",
                    iconRes = R.drawable.ic_boy,
                    selected = isMale,
                    enabled = enabled,
                    onClick = { if (enabled) onGenderSelected(MALE) },
                )
                GenderOption(
                    text = "Perempuan",
                    iconRes = R.drawable.ic_girl,
                    selected = isFemale,
                    enabled = enabled,
                    onClick = { if (enabled) onGenderSelected(FEMALE) },
                )
            }
        }
    }
}

@Composable
private fun RowScope.GenderOption(
    text: String,
    @DrawableRes iconRes: Int,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (selected) DeepTeal else TextSecondary,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) SelectedTextColor else TextSecondary,
            )
        }
    }
}
