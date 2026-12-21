package com.stature.app.feature.screening.form

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.badge.StatureBadge
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.feature.screening.form.components.HeightInputField
import com.stature.app.feature.screening.form.components.HeightWarningDialog
import com.stature.app.feature.screening.form.components.LocationSelectorCard

private val TextPrimary = Color(0xFF081E26)
private val InactiveAvatarBackground = Color(0xFFE4ECEB)

/**
 * Layar Form Skrining Antropometri (Screening Form Screen).
 *
 * Mengikuti Design System §8.2, §8.8, §9.4.
 */
@Composable
fun ScreeningFormScreen(
    onBackClick: () -> Unit,
    onScreeningSuccess: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ScreeningFormViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.fetchGpsLocation()
    }

    LaunchedEffect(uiState.submissionSuccessScreeningId) {
        val screeningId = uiState.submissionSuccessScreeningId
        if (!screeningId.isNullOrBlank()) {
            onScreeningSuccess(screeningId)
        }
    }

    if (uiState.showHeightWarningDialog && uiState.pendingHeightCmWarning != null) {
        HeightWarningDialog(
            heightCm = uiState.pendingHeightCmWarning!!,
            onConfirm = viewModel::onConfirmHeightWarningAndSubmit,
            onDismiss = viewModel::onDismissHeightWarningDialog,
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            ScreeningFormTopBar(
                title = "Skrining Antropometri",
                onBackClick = onBackClick,
            )
        },
        bottomBar = {
            if (!uiState.isLoadingChild && !uiState.isChildInactive && !uiState.isAgeInvalid) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(OffWhite),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(DividerColor),
                    )
                    Box(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(16.dp),
                    ) {
                        StaturePrimaryButton(
                            text = "Hitung Hasil Skrining",
                            enabled = uiState.isFormValid,
                            isLoading = uiState.isSubmitting,
                            loadingText = "Menghitung & Menyimpan…",
                            onClick = viewModel::submitScreening,
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
        when {
            uiState.isLoadingChild -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = DeepTeal)
                }
            }
            uiState.childName.isBlank() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    StatureEmptyState(
                        title = "Profil anak tidak ditemukan",
                        description = uiState.errorMessage ?: "Data anak tidak tersedia di database lokal.",
                    )
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    uiState.errorMessage?.let { message ->
                        StatureBanner(
                            message = message,
                            type = StatureBannerType.Error,
                        )
                    }

                    if (uiState.isChildInactive) {
                        StatureBanner(
                            message = stringResource(R.string.child_detail_inactive_banner),
                            type = StatureBannerType.Warning,
                        )
                    }

                    if (uiState.isAgeInvalid) {
                        StatureBanner(
                            message = "Usia anak (${uiState.ageText ?: "di luar 0-60 bulan"}) berada di luar rentang valid skrining stunting (0–60 bulan). Skrining tidak dapat dilanjutkan.",
                            type = StatureBannerType.Warning,
                        )
                    }

                    // Kartu Profil Anak Read-only
                    ChildProfileHeaderCard(
                        name = uiState.childName,
                        subtitle = "${uiState.ageText ?: ""} • ${if (uiState.gender.name == "MALE") "Laki-laki" else "Perempuan"}",
                        displayDob = uiState.displayDateOfBirth,
                        isInactive = uiState.isChildInactive,
                    )

                    if (!uiState.isChildInactive && !uiState.isAgeInvalid) {
                        // Input Tinggi Badan
                        HeightInputField(
                            value = uiState.heightCmInput,
                            onValueChange = viewModel::onHeightInputChanged,
                            isError = uiState.heightError != null,
                            errorMessage = uiState.heightError,
                            enabled = !uiState.isSubmitting,
                        )

                        // Kartu Lokasi
                        LocationSelectorCard(
                            locationMode = uiState.locationMode,
                            onLocationModeChanged = viewModel::onLocationModeChanged,
                            latitude = uiState.gpsLatitude,
                            longitude = uiState.gpsLongitude,
                            isFetchingGps = uiState.isFetchingGps,
                            gpsErrorText = uiState.gpsErrorText,
                            workRegionText = uiState.workRegionText,
                            onRequestGpsPermission = {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                    ),
                                )
                            },
                            onRetryGps = viewModel::fetchGpsLocation,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreeningFormTopBar(
    title: String,
    onBackClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(OffWhite),
    ) {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = "Kembali",
                    tint = TextPrimary,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DividerColor),
        )
    }
}

@Composable
private fun ChildProfileHeaderCard(
    name: String,
    subtitle: String,
    displayDob: String,
    isInactive: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(if (isInactive) InactiveAvatarBackground else SoftMint),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = getInitials(name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isInactive) TextSecondary else DeepTeal,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    if (isInactive) {
                        StatureBadge(text = "Nonaktif")
                    }
                }

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )

                Text(
                    text = "Lahir: $displayDob",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }
    }
}

private fun getInitials(name: String): String {
    val parts = name.trim().split("\\s+".toRegex())
    return when {
        parts.isEmpty() -> ""
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}
