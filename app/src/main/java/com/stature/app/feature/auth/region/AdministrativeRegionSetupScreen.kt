package com.stature.app.feature.auth.region

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.StatureTheme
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
    onStartClick: (com.stature.app.domain.model.SessionAuthContext) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RegionSetupViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AdministrativeRegionSetupContent(
        uiState = uiState,
        onStartClick = {
            val authorizedContext = viewModel.consumeAuthorizedCompletion() ?: return@AdministrativeRegionSetupContent
            onStartClick(authorizedContext)
        },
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
        ) {
            when (val status = uiState.status) {
                is RegionSetupStatus.Loading -> {
                    // Loading State: Seluruh konten terpusat persis di tengah viewport
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.Center)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_ilustrasi_download_wilayah),
                            contentDescription = null,
                            modifier = Modifier.size(width = 160.dp, height = 120.dp),
                        )

                        Spacer(Modifier.height(28.dp))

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

                        Spacer(Modifier.height(28.dp))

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
                    }
                }

                is RegionSetupStatus.Success -> {
                    // Success State: Konten utama di atas, tombol Mulai menempel di bawah
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(48.dp))

                        Image(
                            painter = painterResource(R.drawable.ic_ilustrasi_siap_digunakan),
                            contentDescription = null,
                            modifier = Modifier.size(80.dp),
                        )

                        Spacer(Modifier.height(24.dp))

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
                                Image(
                                    painter = painterResource(R.drawable.ic_icon_location_administrative),
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                )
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

                        StaturePrimaryButton(
                            text = stringResource(R.string.region_setup_button_start),
                            onClick = onStartClick,
                        )

                        Spacer(Modifier.height(24.dp))
                    }
                }

                is RegionSetupStatus.Error -> {
                    val (bannerMessage, errorTitle, errorSubtitle) = when (status.kind) {
                        RegionSetupErrorKind.NO_CONNECTIVITY -> Triple(
                            stringResource(R.string.region_setup_error_banner_title) + "\n" +
                                stringResource(R.string.region_setup_error_banner_desc),
                            stringResource(R.string.region_setup_error_title),
                            stringResource(R.string.region_setup_error_subtitle),
                        )
                        RegionSetupErrorKind.TIMEOUT -> Triple(
                            stringResource(R.string.region_setup_error_timeout_desc),
                            stringResource(R.string.region_setup_error_title),
                            stringResource(R.string.login_error_timeout),
                        )
                        RegionSetupErrorKind.SERVER_ERROR -> Triple(
                            stringResource(R.string.region_setup_error_server_banner),
                            stringResource(R.string.region_setup_error_server_title),
                            stringResource(R.string.region_setup_error_server_subtitle),
                        )
                        RegionSetupErrorKind.AUTH_ERROR -> Triple(
                            stringResource(R.string.region_setup_error_auth_banner),
                            stringResource(R.string.region_setup_error_auth_title),
                            stringResource(R.string.region_setup_error_auth_subtitle),
                        )
                        RegionSetupErrorKind.REGION_MISSING -> Triple(
                            stringResource(R.string.region_setup_error_region_missing_banner),
                            stringResource(R.string.region_setup_error_region_missing_title),
                            stringResource(R.string.region_setup_error_region_missing_subtitle),
                        )
                        RegionSetupErrorKind.UNKNOWN -> Triple(
                            stringResource(R.string.region_setup_error_unknown_banner),
                            stringResource(R.string.region_setup_error_unknown_title),
                            stringResource(R.string.region_setup_error_unknown_subtitle),
                        )
                    }

                    // Error State: Banner dan konten utama di atas, tombol Coba Lagi menempel di bawah
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(45.dp))

                        StatureBanner(
                            message = bannerMessage,
                            type = StatureBannerType.Error,
                        )

                        Spacer(Modifier.height(36.dp))

                        Image(
                            painter = painterResource(R.drawable.ic_ilustrasi_belum_siap_digunakan),
                            contentDescription = null,
                            modifier = Modifier.size(80.dp),
                        )

                        Spacer(Modifier.height(20.dp))

                        Text(
                            text = errorTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = errorSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(Modifier.weight(1f))
                        Spacer(Modifier.height(32.dp))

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

@Preview(showBackground = true, showSystemUi = true, name = "Region Setup - Active Region Missing")
@Composable
private fun RegionSetupRegionMissingPreview() {
    StatureTheme {
        AdministrativeRegionSetupContent(
            uiState = RegionSetupUiState(
                status = RegionSetupStatus.Error(kind = RegionSetupErrorKind.REGION_MISSING),
            ),
            onStartClick = {},
            onRetryClick = {},
        )
    }
}
