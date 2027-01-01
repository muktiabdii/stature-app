package com.stature.app.core.ui.components.banner

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.ErrorContainer
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.OnErrorContainer
import com.stature.app.core.ui.theme.SurfaceWhite

/**
 * Actionable banner terpadu untuk kondisi sesi kedaluwarsa (`SessionStatus.Expired`).
 *
 * Digunakan bersama pada `HomeScreen` dan `ChildDetailScreen` agar hierarki
 * informasi dan penempatan tombol pemulihan **Masuk Ulang** konsisten.
 */
@Composable
fun StatureSessionExpiredBanner(
    onReLoginClick: () -> Unit,
    modifier: Modifier = Modifier,
    @StringRes titleRes: Int = R.string.home_expired_banner_title,
    @StringRes messageRes: Int = R.string.home_expired_banner,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = ErrorContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_error_circle),
                    contentDescription = null,
                    tint = ErrorStrong,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = OnErrorContainer,
                    )
                    Text(
                        text = stringResource(messageRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = OnErrorContainer,
                    )
                }
            }

            Button(
                onClick = onReLoginClick,
                shape = MaterialTheme.shapes.medium,
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ErrorStrong,
                    contentColor = SurfaceWhite,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_relogin_button),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
