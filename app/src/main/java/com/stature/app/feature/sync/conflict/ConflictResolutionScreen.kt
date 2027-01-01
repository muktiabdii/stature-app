package com.stature.app.feature.sync.conflict

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.banner.StatureSessionExpiredBanner
import com.stature.app.core.ui.components.skeleton.ConflictResolutionSkeleton
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.PendingServerChange
import com.stature.app.feature.sync.conflict.components.ConflictConfirmationDialog
import com.stature.app.feature.sync.conflict.components.ConflictErrorState
import com.stature.app.feature.sync.conflict.components.ConflictFieldComparisonCard
import com.stature.app.feature.sync.conflict.components.ConflictIdentityCard
import com.stature.app.feature.sync.conflict.components.ConflictOptionsGuide
import com.stature.app.feature.sync.conflict.components.ConflictResolutionBottomBar
import com.stature.app.feature.sync.conflict.components.ConflictSameFieldsCard
import com.stature.app.feature.sync.conflict.components.rememberConflictFieldComparisons
import com.stature.app.feature.sync.conflict.components.resolveConflictErrorText

/**
 * Layar penyelesaian konflik OCC profil anak (Tahap 5.9).
 *
 * Menampilkan perbandingan antara data lokal (`Child`) dan snapshot server
 * (`PendingServerChange`) secara adaptif serta menyediakan Opsi A (Gunakan Data Server)
 * dan Opsi B (Pertahankan Data Lokal) dengan dialog konfirmasi eksplisit.
 */
@Composable
fun ConflictResolutionScreen(
    onBackClick: () -> Unit,
    onResolutionSuccess: (ConflictResolutionOption) -> Unit,
    modifier: Modifier = Modifier,
    onReLoginClick: () -> Unit = {},
    viewModel: ConflictResolutionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSessionStatus()
    }

    LaunchedEffect(uiState.resolvedOption) {
        val resolved = uiState.resolvedOption ?: return@LaunchedEffect
        viewModel.onResolutionSuccessConsumed()
        onResolutionSuccess(resolved)
    }

    ConflictResolutionScreenContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onOptionSelected = viewModel::onOptionSelected,
        onConfirmResolution = viewModel::onConfirmResolution,
        onDismissConfirmation = viewModel::onDismissConfirmation,
        onReLoginClick = onReLoginClick,
        modifier = modifier,
    )
}

@Composable
internal fun ConflictResolutionScreenContent(
    uiState: ConflictResolutionUiState,
    onBackClick: () -> Unit,
    onOptionSelected: (ConflictResolutionOption) -> Unit,
    onConfirmResolution: () -> Unit,
    onDismissConfirmation: () -> Unit,
    modifier: Modifier = Modifier,
    onReLoginClick: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val safeOnBackClick: () -> Unit = {
        if (!uiState.isResolving) {
            onBackClick()
        }
    }

    // Prioritas LIFO: aktif hanya saat resolusi berjalan untuk mengalahkan BackHandler root di AppNavHost.
    BackHandler(enabled = uiState.isResolving) {
        // Cegah navigasi kembali selama transaksi resolusi konflik berlangsung.
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        topBar = {
            StatureTopAppBar(
                title = stringResource(R.string.conflict_screen_title),
                onBackClick = safeOnBackClick,
                backEnabled = !uiState.isResolving,
            )
        },
        bottomBar = {
            if (uiState.contentState is ConflictContentState.Ready) {
                ConflictResolutionBottomBar(
                    resolvingOption = uiState.resolvingOption,
                    actionsEnabled = !uiState.isSessionBlocked,
                    onSelectServer = { onOptionSelected(ConflictResolutionOption.USE_SERVER) },
                    onSelectLocal = { onOptionSelected(ConflictResolutionOption.KEEP_LOCAL) },
                )
            }
        },
    ) { paddingValues ->
        when (val content = uiState.contentState) {
            ConflictContentState.Loading -> {
                ConflictResolutionSkeleton(modifier = Modifier.padding(paddingValues))
            }

            is ConflictContentState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    ConflictErrorState(
                        error = content.error,
                        onBackClick = safeOnBackClick,
                    )
                }
            }

            is ConflictContentState.Ready -> {
                val comparisons = rememberConflictFieldComparisons(content.data)
                val differences = comparisons.filter { it.isDifferent }
                val sameFields = comparisons.filterNot { it.isDifferent }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (uiState.isSessionBlocked) {
                        item(key = "session_expired_banner") {
                            StatureSessionExpiredBanner(
                                onReLoginClick = onReLoginClick,
                                titleRes = if (uiState.isSessionUnauthenticated) {
                                    R.string.home_unauthenticated_banner_title
                                } else {
                                    R.string.home_expired_banner_title
                                },
                                messageRes = R.string.conflict_error_session_invalid_message,
                            )
                        }
                    }

                    uiState.resolutionError?.takeIf { !uiState.isSessionBlocked }?.let { error ->
                        item(key = "resolution_error_banner") {
                            val (_, messageRes) = resolveConflictErrorText(error)
                            StatureBanner(
                                message = stringResource(messageRes),
                                type = StatureBannerType.Error,
                            )
                        }
                    }

                    item(key = "identity_card") {
                        ConflictIdentityCard(childName = content.data.localChild.name)
                    }

                    if (differences.isNotEmpty()) {
                        item(key = "differences_header") {
                            ConflictSectionTitle(
                                text = stringResource(
                                    R.string.conflict_differences_title,
                                    differences.size,
                                ),
                            )
                        }
                        items(
                            items = differences,
                            key = { it.labelRes },
                        ) { comparison ->
                            ConflictFieldComparisonCard(comparison = comparison)
                        }
                    }

                    if (sameFields.isNotEmpty()) {
                        item(key = "same_header") {
                            ConflictSectionTitle(text = stringResource(R.string.conflict_same_title))
                        }
                        item(key = "same_fields") {
                            ConflictSameFieldsCard(comparisons = sameFields)
                        }
                    }

                    item(key = "options_header") {
                        ConflictSectionTitle(text = stringResource(R.string.conflict_options_title))
                    }
                    item(key = "options_guide") {
                        ConflictOptionsGuide()
                    }
                }
            }
        }
    }

    val confirmationOption = uiState.pendingConfirmation
    if (confirmationOption != null && uiState.contentState is ConflictContentState.Ready) {
        ConflictConfirmationDialog(
            option = confirmationOption,
            onConfirm = onConfirmResolution,
            onDismiss = onDismissConfirmation,
        )
    }
}

@Composable
private fun ConflictSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .padding(top = 8.dp)
            .semantics { heading() },
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ConflictResolutionReadyPreview() {
    StatureTheme {
        ConflictResolutionScreenContent(
            uiState = ConflictResolutionUiState(
                contentState = ConflictContentState.Ready(
                    data = ConflictData(
                        localChild = Child(
                            childId = "child-1",
                            name = "Budi Santoso",
                            dateOfBirth = "2024-03-15",
                            gender = Gender.MALE,
                            address = "Jl. Melati No. 5",
                            assignedRegionCode = "3573010001",
                            recordStatus = "ACTIVE",
                            createdByUserId = "user-1",
                            updatedByUserId = "user-1",
                            createdAt = "2026-11-01T01:00:00Z",
                            updatedAt = "2026-11-10T01:40:00Z",
                            syncStatus = "CONFLICT",
                            syncAttemptCount = 0,
                            lastSyncError = "VERSION_CONFLICT",
                            syncedAt = "2026-11-05T01:00:00Z",
                            pendingChangeId = "chg-1",
                            serverVersion = 2L,
                        ),
                        serverSnapshot = PendingServerChange(
                            childId = "child-1",
                            name = "Budi Santoso",
                            dateOfBirth = "2024-03-15",
                            gender = Gender.MALE,
                            address = "Jl. Mawar No. 12",
                            recordStatus = "ACTIVE",
                            serverUpdatedAt = "2026-11-10T02:10:00Z",
                            receivedAt = "2026-11-10T02:15:00Z",
                            serverVersion = 3L,
                        ),
                    ),
                ),
            ),
            onBackClick = {},
            onOptionSelected = {},
            onConfirmResolution = {},
            onDismissConfirmation = {},
        )
    }
}
