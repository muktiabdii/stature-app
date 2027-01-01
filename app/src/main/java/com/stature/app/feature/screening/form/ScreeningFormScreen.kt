package com.stature.app.feature.screening.form

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.badge.StatureBadge
import com.stature.app.core.ui.components.skeleton.ScreeningFormSkeleton
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.button.StatureSecondaryButton
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.components.gender.StatureGenderSegmentedControl
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.feature.screening.form.components.AgeStepperField
import com.stature.app.feature.screening.form.components.CalculationErrorDialog
import com.stature.app.feature.screening.form.components.HeightInputField
import com.stature.app.feature.screening.form.components.HeightWarningDialog
import com.stature.app.feature.screening.form.components.LocationPermissionDialog
import com.stature.app.feature.screening.form.components.LocationSelectorCard
import com.stature.app.feature.screening.form.components.RegionPickerSheet

// Warna yang diambil langsung dari Hi-Fi. Ganti dengan token theme bila sudah ada yang setara.
private val TextPrimary = Color(0xFF263B43)
private val InactiveAvatarBackground = Color(0xFFE4ECEB)

/**
 * Layar Form Skrining Antropometri (Screening Form Screen).
 *
 * Sesuai Hi-Fi: chip anak, usia (stepper), jenis kelamin, tinggi badan, status lokasi,
 * lalu tombol "Lihat Hasil". Usia dan jenis kelamin diinput manual di form ini.
 */
@Composable
fun ScreeningFormScreen(
    onBackClick: () -> Unit,
    onScreeningSuccess: (String) -> Unit,
    modifier: Modifier = Modifier,
    onReLoginClick: () -> Unit = {},
    viewModel: ScreeningFormViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.fetchGpsLocation()
    }

    // Periksa ulang status sesi setiap kali layar kembali aktif.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSessionStatus()
    }

    // Tanyakan izin lokasi saat layar dibuka jika belum diberikan.
    LaunchedEffect(Unit) {
        if (!hasLocationPermission(context)) {
            viewModel.promptLocationPermissionOnce()
        }
    }

    LaunchedEffect(uiState.submissionSuccessScreeningId) {
        val screeningId = uiState.submissionSuccessScreeningId
        if (!screeningId.isNullOrBlank()) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            onScreeningSuccess(screeningId)
        }
    }

    if (extras.showLocationPermissionDialog) {
        LocationPermissionDialog(
            onAllow = {
                viewModel.onDismissLocationPermissionDialog()
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            },
            onChooseManual = viewModel::onChooseManualFromPermissionDialog,
            onDismiss = viewModel::onDismissLocationPermissionDialog,
        )
    }

    if (extras.showRegionSheet) {
        RegionPickerSheet(
            regionText = uiState.workRegionText,
            canConfirm = uiState.workRegionCode.isNotBlank(),
            onConfirm = viewModel::onUseManualRegion,
            onDismiss = viewModel::onDismissRegionSheet,
        )
    }

    extras.calculationErrorKind?.let { errorKind ->
        CalculationErrorDialog(
            title = stringResource(
                when (errorKind) {
                    CalculationErrorKind.INFERENCE -> R.string.screening_error_inference_title
                    CalculationErrorKind.SAVE -> R.string.screening_error_save_title
                },
            ),
            message = stringResource(
                when (errorKind) {
                    CalculationErrorKind.INFERENCE -> R.string.screening_error_inference_message
                    CalculationErrorKind.SAVE -> R.string.screening_error_save_message
                },
            ),
            onRetry = viewModel::onRetryCalculation,
            onDismiss = viewModel::onDismissCalculationErrorDialog,
        )
    }

    if (uiState.showHeightWarningDialog && uiState.pendingHeightCmWarning != null) {
        HeightWarningDialog(
            heightCm = uiState.pendingHeightCmWarning!!,
            onConfirm = {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
                viewModel.onConfirmHeightWarningAndSubmit()
            },
            onDismiss = viewModel::onDismissHeightWarningDialog,
        )
    }

    val heightValue = uiState.heightCmInput.trim().replace(',', '.').toFloatOrNull()
    val canSubmit = extras.isAgeValid &&
        heightValue != null && heightValue > 0f &&
        uiState.heightError == null &&
        !extras.isSessionExpired

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            StatureTopAppBar(
                title = "Skrining",
                onBackClick = onBackClick,
            )
        },
        bottomBar = {
            if (!uiState.isLoadingChild && !uiState.isChildInactive) {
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
                            text = "Lihat Hasil",
                            enabled = canSubmit,
                            isLoading = uiState.isSubmitting,
                            loadingText = "Menghitung…",
                            onClick = {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                viewModel.submitScreening()
                            },
                        )
                    }
                }
            }
        },
    ) { paddingValues ->
        when {
            uiState.isLoadingChild -> {
                ScreeningFormSkeleton(modifier = Modifier.padding(paddingValues))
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
                        description = uiState.errorMessage ?: "Data anak tidak tersedia di HP ini.",
                    )
                }
            }
            else -> {
                // Terkunci total saat sesi habis; hanya-baca selama perhitungan berjalan.
                val formEnabled = !extras.isSessionExpired
                val isSubmitting = uiState.isSubmitting

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    uiState.errorMessage?.let { message ->
                        StatureBanner(
                            message = message,
                            type = StatureBannerType.Error,
                        )
                    }

                    if (extras.isSessionExpired) {
                        StatureSecondaryButton(
                            text = stringResource(R.string.home_relogin_button),
                            onClick = onReLoginClick,
                        )
                    }

                    if (uiState.isChildInactive) {
                        StatureBanner(
                            message = stringResource(R.string.child_detail_inactive_banner),
                            type = StatureBannerType.Warning,
                        )
                    }

                    ChildChip(
                        name = uiState.childName,
                        isInactive = uiState.isChildInactive,
                        enabled = formEnabled,
                    )

                    if (!uiState.isChildInactive) {
                        AgeStepperField(
                            value = extras.ageInput,
                            onValueChange = viewModel::onAgeInputChanged,
                            onIncrement = viewModel::onAgeIncrement,
                            onDecrement = viewModel::onAgeDecrement,
                            errorMessage = extras.ageError,
                            enabled = formEnabled,
                            readOnly = isSubmitting,
                        )

                        StatureGenderSegmentedControl(
                            selectedGender = extras.genderInput,
                            onGenderSelected = {},
                            enabled = false,
                            labelColor = TextPrimary,
                            height = 44.dp,
                            contentPadding = 3.dp,
                        )

                        HeightInputField(
                            value = uiState.heightCmInput,
                            onValueChange = viewModel::onHeightInputChanged,
                            helperText = "Ukur dengan alat ukur tinggi/panjang badan.",
                            isError = uiState.heightError != null,
                            errorMessage = uiState.heightError,
                            enabled = formEnabled,
                            readOnly = isSubmitting,
                        )

                        LocationSelectorCard(
                            locationMode = uiState.locationMode,
                            latitude = uiState.gpsLatitude,
                            longitude = uiState.gpsLongitude,
                            isFetchingGps = uiState.isFetchingGps,
                            workRegionText = uiState.workRegionText,
                            gpsErrorText = uiState.gpsErrorText,
                            onRetryGpsClick = viewModel::fetchGpsLocation,
                            onPickRegionClick = viewModel::onOpenRegionSheet,
                            enabled = formEnabled,
                        )
                    }
                }
            }
        }
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED



/** Chip ringkas anak yang sedang diskrining: avatar inisial dan nama. */
@Composable
private fun ChildChip(
    name: String,
    isInactive: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .alpha(if (enabled) 1f else 0.5f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isInactive) InactiveAvatarBackground else SoftMint),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = getInitials(name),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isInactive) TextSecondary else DeepTeal,
                )
            }
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isInactive) {
                StatureBadge(text = "Nonaktif")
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
