package com.stature.app.core.ui.components.banner

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.InfoContainer
import com.stature.app.core.ui.theme.InfoStrong
import com.stature.app.core.ui.theme.OnInfoContainer
import com.stature.app.core.ui.theme.OnSuccessContainer
import com.stature.app.core.ui.theme.OnWarningContainer
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.SuccessContainer
import com.stature.app.core.ui.theme.SuccessStrong
import com.stature.app.core.ui.theme.WarningBase
import com.stature.app.core.ui.theme.WarningContainer

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.font.FontWeight

/**
 * Tipe banner inline Stature.
 */
enum class StatureBannerType {
    Info,
    Warning,
    Error,
    Success,
}

/**
 * Banner inline Stature untuk menampilkan status atau pesan penting.
 *
 * Mengikuti Design System §8.5.
 */
@Composable
fun StatureBanner(
    message: String,
    modifier: Modifier = Modifier,
    type: StatureBannerType = StatureBannerType.Info,
    @DrawableRes iconRes: Int? = null,
    title: String? = null,
    containerColor: Color? = null,
    contentColor: Color? = null,
    iconTint: Color? = null,
) {
    val style = when (type) {
        StatureBannerType.Info -> BannerStyle(
            container = InfoContainer,
            content = OnInfoContainer,
            iconTint = InfoStrong,
            icon = R.drawable.ic_info,
        )
        StatureBannerType.Warning -> BannerStyle(
            container = WarningContainer,
            content = OnWarningContainer,
            iconTint = WarningBase,
            icon = R.drawable.ic_info,
        )
        StatureBannerType.Error -> BannerStyle(
            container = MaterialTheme.colorScheme.errorContainer,
            content = MaterialTheme.colorScheme.onErrorContainer,
            iconTint = MaterialTheme.colorScheme.error,
            icon = R.drawable.ic_error,
        )
        StatureBannerType.Success -> BannerStyle(
            container = SuccessContainer,
            content = OnSuccessContainer,
            iconTint = SuccessStrong,
            icon = R.drawable.ic_info,
        )
    }

    val finalContainerColor = containerColor ?: style.container
    val finalContentColor = contentColor ?: style.content
    val finalIconTint = iconTint ?: style.iconTint
    val finalIconRes = iconRes ?: style.icon

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(finalContainerColor)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(finalIconRes),
            contentDescription = null,
            modifier = Modifier
                .size(20.dp)
                .padding(top = 1.dp),
            tint = finalIconTint,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = finalContentColor,
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = finalContentColor,
            )
        }
    }
}

private data class BannerStyle(
    val container: Color,
    val content: Color,
    val iconTint: Color,
    val icon: Int,
)

@Preview(showBackground = true)
@Composable
private fun StatureBannerInfoPreview() {
    StatureTheme {
        StatureBanner(
            message = "Untuk masuk pertama kali, sambungkan internet.",
            type = StatureBannerType.Info,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun StatureBannerErrorPreview() {
    StatureTheme {
        StatureBanner(
            message = "Akun Anda tidak aktif. Hubungi admin Dinas Kesehatan.",
            type = StatureBannerType.Error,
        )
    }
}
