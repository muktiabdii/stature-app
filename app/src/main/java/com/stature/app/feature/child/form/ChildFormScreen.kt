package com.stature.app.feature.child.form

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureSessionExpiredBanner
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.components.skeleton.ChildFormSkeleton
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.gender.StatureGenderSegmentedControl
import com.stature.app.core.ui.components.textfield.StatureTextField
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.OutlineColor
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.core.ui.theme.WarmOrange

/**
 * Layar Form Tambah dan Ubah Data Anak (Child Form Screen).
 * Mengikuti Hi-Fi: top bar dengan divider, field nama dengan ikon hapus/error,
 * field tanggal lahir dengan keterangan umur di dalam field, segmented control gender,
 * kartu wilayah terkunci, dan tombol Simpan dengan divider.
 *
 * Saat penyimpanan berhasil, layar langsung berpindah kembali (tanpa penundaan atau Toast).
 */
@Composable
fun ChildFormScreen(
    onBackClick: () -> Unit,
    onSaveSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    onReLoginClick: () -> Unit = {},
    viewModel: ChildFormViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSessionStatus()
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var nameFocused by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.saveSuccess) {
        if (uiState.saveSuccess) {
            onSaveSuccess()
        }
    }

    if (showDatePicker) {
        ChildDatePickerDialog(
            initialDateIso = uiState.dateOfBirth,
            onDismiss = { showDatePicker = false },
            onConfirm = { isoDate ->
                viewModel.onDateOfBirthChanged(isoDate)
                showDatePicker = false
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            StatureTopAppBar(
                title = if (uiState.isEditMode) {
                    stringResource(R.string.child_form_edit_title)
                } else {
                    stringResource(R.string.child_form_add_title)
                },
                onBackClick = onBackClick
            )
        },
        bottomBar = {
            if (!uiState.isLoading && !uiState.editLoadFailed) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(OffWhite),
                ) {
                    Divider()
                    Box(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(16.dp),
                    ) {
                        // Hi-Fi memakai label "Simpan" untuk mode tambah maupun ubah.
                        StaturePrimaryButton(
                            text = stringResource(R.string.child_form_save_button),
                            enabled = !uiState.isSessionExpired,
                            isLoading = uiState.isSaving,
                            loadingText = "Menyimpan…",
                            onClick = viewModel::saveChild,
                        )
                    }
                }
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                ChildFormSnackbar(data = data)
            }
        },
    ) { paddingValues ->
        if (uiState.isLoading) {
            ChildFormSkeleton(modifier = Modifier.padding(paddingValues))
        } else if (uiState.editLoadFailed) {
            val childId = uiState.childId
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center,
            ) {
                StatureEmptyState(
                    title = stringResource(
                        if (uiState.editNotFound) {
                            R.string.child_form_edit_not_found_title
                        } else {
                            R.string.child_form_edit_load_error_title
                        },
                    ),
                    description = if (uiState.editNotFound) {
                        "Data anak yang ingin diubah tidak tersedia di HP ini."
                    } else {
                        stringResource(R.string.child_form_load_error)
                    },
                    actionButtonText = if (!uiState.editNotFound && !childId.isNullOrBlank()) {
                        stringResource(R.string.sync_sheet_retry)
                    } else {
                        stringResource(R.string.conflict_error_back_button)
                    },
                    onActionClick = {
                        if (!uiState.editNotFound && !childId.isNullOrBlank()) {
                            viewModel.loadChildForEdit(childId)
                        } else {
                            onBackClick()
                        }
                    },
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val formEnabled = !uiState.isSessionExpired
                if (uiState.isSessionExpired) {
                    StatureSessionExpiredBanner(onReLoginClick = onReLoginClick)
                }

                val errorBannerMessage = uiState.errorMessageRes?.let { stringResource(it) }
                    ?: uiState.errorMessage
                errorBannerMessage?.let { message ->
                    StatureBanner(
                        message = message,
                        type = StatureBannerType.Error,
                    )
                }

                // Nama anak: ikon hapus saat fokus & terisi, ikon error saat tidak valid.
                val nameTrailingIcon: (@Composable () -> Unit)? = when {
                    uiState.nameError != null -> {
                        {
                            Icon(
                                painter = painterResource(R.drawable.ic_error_circle),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = ErrorStrong,
                            )
                        }
                    }

                    nameFocused && uiState.name.isNotEmpty() -> {
                        {
                            IconButton(onClick = { viewModel.onNameChanged("") }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close_circle),
                                    contentDescription = "Hapus nama",
                                    modifier = Modifier.size(20.dp),
                                    tint = TextDisabled,
                                )
                            }
                        }
                    }

                    else -> null
                }

                Box(modifier = Modifier.onFocusChanged { nameFocused = it.hasFocus }) {
                    StatureTextField(
                        value = uiState.name,
                        onValueChange = viewModel::onNameChanged,
                        label = stringResource(R.string.child_form_name_label),
                        placeholder = stringResource(R.string.child_form_name_placeholder),
                        enabled = formEnabled,
                        isError = uiState.nameError != null,
                        errorMessage = uiState.nameError,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        trailingIcon = nameTrailingIcon.takeIf { formEnabled },
                        showErrorIcon = false,
                    )
                }

                // Tanggal lahir: tanggal (tebal) + umur (kecil) di dalam satu field.
                ChildDateField(
                    label = stringResource(R.string.child_form_dob_label),
                    placeholder = stringResource(R.string.child_form_dob_placeholder),
                    dateText = uiState.displayDateOfBirth.ifBlank { uiState.dateOfBirth },
                    ageText = uiState.ageText,
                    errorMessage = uiState.dobError,
                    enabled = formEnabled,
                    onClick = { showDatePicker = true },
                )

                // Jenis kelamin
                StatureGenderSegmentedControl(
                    selectedGender = uiState.gender,
                    onGenderSelected = viewModel::onGenderChanged,
                    label = stringResource(R.string.child_form_gender_label),
                    enabled = formEnabled,
                )

                // Alamat
                StatureTextField(
                    value = uiState.address,
                    onValueChange = viewModel::onAddressChanged,
                    label = stringResource(R.string.child_form_address_label),
                    placeholder = stringResource(R.string.child_form_address_placeholder),
                    enabled = formEnabled,
                    isError = uiState.addressError != null,
                    errorMessage = uiState.addressError,
                    singleLine = false,
                    minLines = 3,
                    showErrorIcon = false,
                )

                // Wilayah (terkunci)
                if (uiState.workRegionText.isNotBlank()) {
                    LockedRegionField(
                        label = stringResource(R.string.child_form_region_label),
                        regionText = uiState.workRegionText,
                    )
                }
            }
        }
    }
}

@Composable
private fun Divider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(DividerColor),
    )
}



/**
 * Field tanggal lahir read-only. Saat terisi menampilkan tanggal tebal dengan umur
 * (mis. "18 bulan") sebagai teks kecil di bawahnya, di dalam field yang sama.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChildDateField(
    label: String,
    placeholder: String,
    dateText: String,
    ageText: String?,
    errorMessage: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val hasError = errorMessage != null
    val hasValue = dateText.isNotBlank()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (hasError) ErrorStrong else TextSecondary,
        )

        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = MaterialTheme.shapes.small,
            color = if (enabled) MaterialTheme.colorScheme.surface else DividerColor.copy(alpha = 0.5f),
            border = BorderStroke(
                width = 1.dp,
                color = when {
                    !enabled -> DividerColor
                    hasError -> ErrorStrong
                    else -> OutlineColor
                },
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (hasValue) {
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!ageText.isNullOrBlank()) {
                            Text(
                                text = ageText,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    } else {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextDisabled,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_date),
                    contentDescription = "Pilih tanggal lahir",
                    modifier = Modifier.size(24.dp),
                    tint = when {
                        hasError -> ErrorStrong
                        hasValue -> DeepTeal
                        else -> TextSecondary
                    },
                )
            }
        }

        if (hasError) {
            Text(
                text = errorMessage.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = ErrorStrong,
            )
        }
    }
}

/**
 * Wilayah kerja terkunci: label + "Terkunci" di atas, lalu kartu abu-abu berisi
 * nama wilayah (tebal) dan keterangan "Sesuai wilayah kerja Anda." di dalam kartu.
 */
@Composable
private fun LockedRegionField(
    label: String,
    regionText: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = TextSecondary,
                )
                Text(
                    text = "Terkunci",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, DividerColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_location_pin),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = regionText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Sesuai wilayah kerja Anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

/** Snackbar gelap dengan ikon centang oranye dan aksi "Tutup", sesuai Hi-Fi sukses. */
@Composable
private fun ChildFormSnackbar(data: SnackbarData) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_check_circle),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = WarmOrange,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            data.visuals.actionLabel?.let { action ->
                Text(
                    text = action,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier
                        .clickable { data.dismiss() }
                        .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                )
            }
        }
    }
}
