package com.stature.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.button.StatureSecondaryButton
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.TealGreen

/**
 * Screen sementara sebagai start destination untuk memverifikasi navigasi dan
 * Design System, serta titik akses utama ke Fitur 1 (Manajemen Profil Anak).
 */
@Composable
fun PlaceholderScreen(
    onNavigateToChildList: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToHistory: () -> Unit = {},
    onNavigateToSync: () -> Unit = {},
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.placeholder_screen_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.placeholder_screen_note),
                style = MaterialTheme.typography.labelMedium,
                color = TealGreen,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(32.dp))
            StaturePrimaryButton(
                text = stringResource(R.string.child_list_title),
                onClick = onNavigateToChildList,
            )
            Spacer(modifier = Modifier.height(12.dp))
            StaturePrimaryButton(
                text = "Riwayat Skrining Global",
                onClick = onNavigateToHistory,
            )
            Spacer(modifier = Modifier.height(12.dp))
            StatureSecondaryButton(
                text = stringResource(R.string.sync_screen_title),
                onClick = onNavigateToSync,
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun PlaceholderScreenPreview() {
    StatureTheme {
        PlaceholderScreen(onNavigateToChildList = {})
    }
}
