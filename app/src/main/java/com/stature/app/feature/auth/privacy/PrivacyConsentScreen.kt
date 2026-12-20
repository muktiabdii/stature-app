package com.stature.app.feature.auth.privacy

import android.util.Log
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.TealGreen
import com.stature.app.core.ui.theme.TextSecondary

private const val TAG = "StatureAuthNav"

/**
 * Layar Persetujuan Privasi Stature (MOB-12).
 *
 * Tampilan disesuaikan dengan referensi desain (docs/design/privacy-consent/privacy-consent.png).
 * Ditampilkan saat pertama kali pengguna masuk (penggunaan pertama).
 */
@Composable
fun PrivacyConsentScreen(
    onConsentAccepted: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PrivacyConsentViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isConsentSaved) {
        if (uiState.isConsentSaved) {
            Log.d(TAG, "PrivacyConsentScreen: isConsentSaved is true, triggering onConsentAccepted()")
            onConsentAccepted()
        }
    }

    PrivacyConsentContent(
        uiState = uiState,
        onAcceptClick = viewModel::acceptConsent,
        modifier = modifier,
    )
}

@Composable
private fun PrivacyConsentContent(
    uiState: PrivacyConsentUiState,
    onAcceptClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(32.dp))

            // ── Ilustrasi Privasi ─────────────────────────────────────────────
            Image(
                painter = painterResource(R.drawable.ic_ilustrasi_privacy_content),
                contentDescription = null,
                modifier = Modifier.size(width = 90.dp, height = 80.dp),
            )

            Spacer(Modifier.height(20.dp))

            // ── Judul & Subtitle ──────────────────────────────────────────────
            Text(
                text = stringResource(R.string.privacy_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.privacy_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )

            Spacer(Modifier.height(28.dp))

            // ── 3 Poin Ringkasan Privasi ──────────────────────────────────────
            PrivacyPointItem(
                iconRes = R.drawable.ic_badge,
                title = stringResource(R.string.privacy_point1_title),
                description = stringResource(R.string.privacy_point1_desc),
            )
            Spacer(Modifier.height(24.dp))

            PrivacyPointItem(
                iconRes = R.drawable.ic_dashboard,
                title = stringResource(R.string.privacy_point2_title),
                description = stringResource(R.string.privacy_point2_desc),
            )
            Spacer(Modifier.height(24.dp))

            PrivacyPointItem(
                iconRes = R.drawable.ic_lock,
                title = stringResource(R.string.privacy_point3_title),
                description = stringResource(R.string.privacy_point3_desc),
            )

            // ── Spacer fleksibel sebelum tombol ────────────────────────────────
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(32.dp))

            // ── Tombol Persetujuan ────────────────────────────────────────────
            StaturePrimaryButton(
                text = stringResource(R.string.privacy_button_agree),
                onClick = onAcceptClick,
                isLoading = uiState.isLoading,
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PrivacyPointItem(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(SoftMint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = TealGreen,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        }
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Privacy Consent Screen")
@Composable
private fun PrivacyConsentScreenPreview() {
    StatureTheme {
        PrivacyConsentContent(
            uiState = PrivacyConsentUiState(),
            onAcceptClick = {},
        )
    }
}
