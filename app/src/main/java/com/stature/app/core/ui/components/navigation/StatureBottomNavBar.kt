package com.stature.app.core.ui.components.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.SurfaceWhite
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Tab utama pada bottom navigation bar Stature (Design System §8.7).
 */
enum class StatureNavTab(
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
    @param:DrawableRes val selectedIconRes: Int = iconRes,
) {
    HOME(
        labelRes = R.string.nav_home,
        iconRes = R.drawable.ic_nav_home_filled,
    ),
    CHILD(
        labelRes = R.string.nav_child,
        iconRes = R.drawable.ic_nav_child,
    ),
    HISTORY(
        labelRes = R.string.nav_history,
        iconRes = R.drawable.ic_nav_history,
    ),
    ACCOUNT(
        labelRes = R.string.nav_account,
        iconRes = R.drawable.ic_nav_profile,
    ),
}

/**
 * Bottom navigation bar 4 tab resmi Stature: Beranda, Anak, Riwayat, Akun (Design System §4 & §8.7).
 *
 * Tab aktif memakai indikator pill Soft Mint (`#DCEFEB`) dengan ikon/label Deep Teal (`#174C5A`).
 * Tab tidak aktif memakai Text Secondary (`#52666D`).
 */
@Composable
fun StatureBottomNavBar(
    selectedTab: StatureNavTab,
    onTabSelected: (StatureNavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SurfaceWhite),
    ) {
        HorizontalDivider(color = DividerColor)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(72.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatureNavTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                BottomNavItem(
                    tab = tab,
                    selected = isSelected,
                    onClick = { onTabSelected(tab) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    tab: StatureNavTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (selected) DeepTeal else TextSecondary
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(30.dp)
                .clip(CircleShape)
                .background(if (selected) SoftMint else SurfaceWhite),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(if (selected) tab.selectedIconRes else tab.iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
