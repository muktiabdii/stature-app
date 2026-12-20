package com.stature.app.feature.auth.region

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.ErrorContainer
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.SuccessContainer
import com.stature.app.core.ui.theme.TealGreen
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Screen Penyiapan Data Wilayah Administratif (Fase 4.4.2).
 *
 * Mengikuti referensi desain `docs/design/auth/administrative-region/`:
 * 1. Loading: `administrative-region-loading.png`
 * 2. Success: `administrative-region-success.png`
 * 3. Error: `administrative-region-error.png`
 */
@Composable
fun AdministrativeRegionSetupScreen(
    onStartClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RegionSetupViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AdministrativeRegionSetupContent(
        uiState = uiState,
        onStartClick = onStartClick,
        onRetryClick = viewModel::startRegionDownload,
        modifier = modifier,
    )
}

@Composable
private fun AdministrativeRegionSetupContent(
    uiState: RegionSetupUiState,
    onStartClick: () -> Unit,
    onRetryClick: () -> Unit,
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
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val status = uiState.status) {
                is RegionSetupStatus.Loading -> {
                    Spacer(Modifier.height(48.dp))

                    // ── Ilustrasi Download Wilayah ──────────────────────────────
                    Image(
                        painter = painterResource(R.drawable.ic_ilustrasi_download_wilayah),
                        contentDescription = null,
                        modifier = Modifier.size(width = 160.dp, height = 120.dp),
                    )

                    Spacer(Modifier.height(32.dp))

                    // ── Judul & Subtitle ────────────────────────────────────────
                    Text(
                        text = stringResource(R.string.region_setup_loading_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.region_setup_loading_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(32.dp))

                    // ── Progress Bar Determinate 0% - 100% ────────────────────
                    val animatedProgress by animateFloatAsState(
                        targetValue = uiState.progress,
                        animationSpec = tween(durationMillis = 200, easing = LinearEasing),
                        label = "RegionSetupProgress",
                    )

                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(MaterialTheme.shapes.small),
                        color = DeepTeal,
                        trackColor = SoftMint,
                        strokeCap = StrokeCap.Round,
                    )

                    Spacer(Modifier.height(12.dp))

                    val percentageText = (animatedProgress * 100).toInt().coerceIn(0, 100)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = TealGreen,
                        )
                        Text(
                            text = stringResource(R.string.region_setup_loading_progress) + " $percentageText%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }

                    Spacer(Modifier.height(48.dp))
                }

                is RegionSetupStatus.Success -> {
                    Spacer(Modifier.height(48.dp))

                    // ── Badge Ikon Keberhasilan ───────────────────────────────
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(SuccessContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check_circle),
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    // ── Judul & Subtitle ────────────────────────────────────────
                    Text(
                        text = stringResource(R.string.region_setup_success_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.region_setup_success_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(32.dp))

                    // ── Kartu Wilayah Kerja Aktif ───────────────────────────────
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(SoftMint),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_location_pin),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = TealGreen,
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.region_setup_active_region_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = status.activeRegionName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.height(32.dp))

                    // ── Tombol Mulai ──────────────────────────────────────────
                    StaturePrimaryButton(
                        text = stringResource(R.string.region_setup_button_start),
                        onClick = onStartClick,
                    )

                    Spacer(Modifier.height(24.dp))
                }

                is RegionSetupStatus.Error -> {
                    Spacer(Modifier.height(16.dp))

                    // ── Banner Error Atas ─────────────────────────────────────
                    StatureBanner(
                        message = stringResource(R.string.region_setup_error_banner_title) + "\n" +
                                stringResource(R.string.region_setup_error_banner_desc),
                        type = StatureBannerType.Error,
                    )

                    Spacer(Modifier.height(48.dp))

                    // ── Badge Ikon Wifi Off / Error ──────────────────────────
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(ErrorContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_wifi_off),
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = ErrorStrong,
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    // ── Judul & Subtitle ────────────────────────────────────────
                    Text(
                        text = stringResource(R.string.region_setup_error_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.region_setup_error_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.height(32.dp))

                    // ── Tombol Coba Lagi ──────────────────────────────────────
                    StaturePrimaryButton(
                        text = stringResource(R.string.region_setup_button_retry),
                        onClick = onRetryClick,
                    )

                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Region Setup - Loading")
@Composable
private fun RegionSetupLoadingPreview() {
    StatureTheme {
        AdministrativeRegionSetupContent(
            uiState = RegionSetupUiState(
                status = RegionSetupStatus.Loading,
                progress = 0.6f,
            ),
            onStartClick = {},
            onRetryClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Region Setup - Success")
@Composable
private fun RegionSetupSuccessPreview() {
    StatureTheme {
        AdministrativeRegionSetupContent(
            uiState = RegionSetupUiState(
                status = RegionSetupStatus.Success(activeRegionName = "Desa Sumberejo"),
                progress = 1.0f,
            ),
            onStartClick = {},
            onRetryClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Region Setup - Error")
@Composable
private fun RegionSetupErrorPreview() {
    StatureTheme {
        AdministrativeRegionSetupContent(
            uiState = RegionSetupUiState(status = RegionSetupStatus.Error()),
            onStartClick = {},
            onRetryClick = {},
        )
    }
}
