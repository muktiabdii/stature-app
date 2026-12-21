package com.stature.app.feature.child.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.gender.StatureGenderSegmentedControl
import com.stature.app.core.ui.components.textfield.StatureTextField
import com.stature.app.core.ui.theme.DeepTeal

/**
 * Layar Form Tambah dan Edit Profil Anak (Child Form Screen).
 * Menggunakan aset SVG Stature (ic_date, ic_boy, ic_girl, dll).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildFormScreen(
    onBackClick: () -> Unit,
    onSaveSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChildFormViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.saveSuccess) {
        if (uiState.saveSuccess) {
            onSaveSuccess()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (uiState.isEditMode) {
                            stringResource(R.string.child_form_edit_title)
                        } else {
                            stringResource(R.string.child_form_add_title)
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = "Kembali",
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = DeepTeal)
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
                if (uiState.errorMessage != null) {
                    StatureBanner(
                        message = uiState.errorMessage!!,
                        type = StatureBannerType.Error,
                    )
                }

                StatureTextField(
                    value = uiState.name,
                    onValueChange = viewModel::onNameChanged,
                    label = stringResource(R.string.child_form_name_label),
                    placeholder = stringResource(R.string.child_form_name_placeholder),
                    isError = uiState.nameError != null,
                    errorMessage = uiState.nameError,
                )

                StatureTextField(
                    value = uiState.dateOfBirth,
                    onValueChange = viewModel::onDateOfBirthChanged,
                    label = stringResource(R.string.child_form_dob_label),
                    placeholder = stringResource(R.string.child_form_dob_placeholder),
                    isError = uiState.dobError != null,
                    errorMessage = uiState.dobError,
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_date),
                            contentDescription = null,
                        )
                    },
                )

                StatureGenderSegmentedControl(
                    selectedGender = uiState.gender,
                    onGenderSelected = viewModel::onGenderChanged,
                    label = stringResource(R.string.child_form_gender_label),
                )

                StatureTextField(
                    value = uiState.address,
                    onValueChange = viewModel::onAddressChanged,
                    label = stringResource(R.string.child_form_address_label),
                    placeholder = stringResource(R.string.child_form_address_placeholder),
                    isError = uiState.addressError != null,
                    errorMessage = uiState.addressError,
                    singleLine = false,
                )

                Spacer(Modifier.height(16.dp))

                StaturePrimaryButton(
                    text = if (uiState.isEditMode) {
                        stringResource(R.string.child_form_save_changes_button)
                    } else {
                        stringResource(R.string.child_form_save_button)
                    },
                    isLoading = uiState.isSaving,
                    onClick = viewModel::saveChild,
                )
            }
        }
    }
}
