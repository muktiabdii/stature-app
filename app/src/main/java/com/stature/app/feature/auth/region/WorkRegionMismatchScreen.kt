package com.stature.app.feature.auth.region

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.OnWarningContainer
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.core.ui.theme.WarningContainer

/**
 * Layar fail-closed ketika wilayah kerja akun tidak cocok dengan data lokal (`work_region_mismatch`).
 *
 * Mencegah akses baca maupun mutasi data wilayah lama hingga diselesaikan,
 * sembari menjaga agar pengguna tetap dapat keluar dengan aman tanpa menghapus data lokal.
 */
@Composable
fun WorkRegionMismatchScreen(
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoggingOut: Boolean = false,
) {
    BackHandler(enabled = true) {
        // Blokir bypass menuju layar operasional melalui tombol Back.
    }

    WorkRegionMismatchContent(
        isLoggingOut = isLoggingOut,
        onLogoutClick = onLogoutClick,
        modifier = modifier,
    )
}

@Composable
internal fun WorkRegionMismatchContent(
    isLoggingOut: Boolean,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(WarningContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_warning_triangle),
                    contentDescription = null,
                    tint = OnWarningContainer,
                    modifier = Modifier.size(32.dp),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.login_work_region_change_blocked_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = DeepTeal,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(R.string.login_work_region_change_blocked_message),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(32.dp))

            StaturePrimaryButton(
                text = stringResource(R.string.work_region_mismatch_logout_action),
                onClick = onLogoutClick,
                enabled = !isLoggingOut,
                isLoading = isLoggingOut,
                loadingText = stringResource(R.string.work_region_mismatch_logout_loading),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Work Region Mismatch - Blocked")
@Composable
private fun WorkRegionMismatchPreview() {
    StatureTheme {
        var loggingOut by remember { mutableStateOf(false) }
        WorkRegionMismatchContent(
            isLoggingOut = loggingOut,
            onLogoutClick = { loggingOut = true },
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Work Region Mismatch - Logging Out")
@Composable
private fun WorkRegionMismatchLoggingOutPreview() {
    StatureTheme {
        WorkRegionMismatchContent(
            isLoggingOut = true,
            onLogoutClick = {},
        )
    }
}
