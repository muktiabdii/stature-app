package com.stature.app.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.stature.app.core.ui.components.skeleton.HomeSkeleton
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.TealGreen
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.domain.model.ActiveScreeningItem
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus
import com.stature.app.domain.model.Screening
import com.stature.app.feature.home.components.HomeNotificationButton
import com.stature.app.feature.home.components.HomeOfflineChip
import com.stature.app.feature.home.components.HomeRecentEmptyCard
import com.stature.app.feature.home.components.HomeRecentScreeningCard
import com.stature.app.feature.home.components.HomeStartScreeningButton
import com.stature.app.feature.home.components.HomeStatusBanner
import com.stature.app.feature.home.components.HomeSyncStatusCard
import java.time.LocalDate
import java.time.ZoneId

/**
 * Layar utama Beranda (`HomeScreen`).
 *
 * Menampilkan status konektivitas/sesi, sapaan Nakes dan wilayah kerja, tombol utama
 * Mulai Skrining, ringkasan status sinkronisasi, serta maksimal 3 skrining terakhir.
 */
@Composable
fun HomeScreen(
    onStartScreeningClick: () -> Unit,
    onNavigateToSync: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onScreeningClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onReLoginClick: () -> Unit = {},
    onNotificationClick: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSessionStatus()
    }

    HomeScreenContent(
        uiState = uiState,
        onStartScreeningClick = onStartScreeningClick,
        onSendNowClick = viewModel::onManualSyncClick,
        onNavigateToSync = onNavigateToSync,
        onNavigateToHistory = onNavigateToHistory,
        onScreeningClick = onScreeningClick,
        onReLoginClick = onReLoginClick,
        onNotificationClick = onNotificationClick,
        modifier = modifier,
    )
}

@Composable
internal fun HomeScreenContent(
    uiState: HomeUiState,
    onStartScreeningClick: () -> Unit,
    onSendNowClick: () -> Unit,
    onNavigateToSync: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onScreeningClick: (String) -> Unit,
    onNotificationClick: () -> Unit,
    modifier: Modifier = Modifier,
    onReLoginClick: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            StatureTopAppBar(
                title = stringResource(R.string.home_title),
                actions = {
                    if (!uiState.isOnline) {
                        HomeOfflineChip()
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    HomeNotificationButton(onClick = onNotificationClick)
                },
            )
        },
    ) { paddingValues ->
        if (uiState.isLoading) {
            HomeSkeleton(modifier = Modifier.padding(paddingValues))
            return@Scaffold
        }

        val today = uiState.todayDate ?: LocalDate.now(ZoneId.of("Asia/Jakarta"))
        val showBanner = uiState.sessionMode != HomeSessionMode.ACTIVE || !uiState.isOnline
        val displayName = uiState.firstName ?: stringResource(R.string.home_default_user_name)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showBanner) {
                item(key = "status_banner") {
                    HomeStatusBanner(
                        sessionMode = uiState.sessionMode,
                        graceDaysRemaining = uiState.graceDaysRemaining,
                        isOnline = uiState.isOnline,
                        onReLoginClick = onReLoginClick,
                    )
                }
            }

            if (uiState.hasLoadError) {
                item(key = "load_error_banner") {
                    StatureBanner(
                        message = stringResource(R.string.home_load_error),
                        type = StatureBannerType.Error,
                    )
                }
            }

            item(key = "greeting") {
                Column(
                    modifier = Modifier.padding(top = if (showBanner) 8.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.home_greeting_format, displayName),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = DeepTeal,
                    )
                    uiState.workRegionName?.let { regionName ->
                        Text(
                            text = regionName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }

            item(key = "start_screening_button") {
                HomeStartScreeningButton(
                    enabled = uiState.canStartScreening,
                    onClick = onStartScreeningClick,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            item(key = "sync_status_card") {
                HomeSyncStatusCard(
                    uiState = uiState,
                    onSendNowClick = onSendNowClick,
                    onViewDetailClick = onNavigateToSync,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            item(key = "recent_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.home_recent_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DeepTeal,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (uiState.recentScreenings.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.home_recent_see_all),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = TealGreen,
                            modifier = Modifier
                                .clickable(role = Role.Button, onClick = onNavigateToHistory)
                                .padding(vertical = 4.dp),
                        )
                    }
                }
            }

            if (uiState.recentScreenings.isEmpty()) {
                item(key = "recent_empty") {
                    HomeRecentEmptyCard()
                }
            } else {
                items(
                    items = uiState.recentScreenings,
                    key = { it.screening.screeningId },
                ) { item ->
                    HomeRecentScreeningCard(
                        item = item,
                        todayDate = today,
                        isOnline = uiState.isOnline,
                        onClick = { onScreeningClick(item.screening.screeningId) },
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun HomeScreenPendingPreview() {
    StatureTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                isLoading = false,
                userName = "Sari Rahma",
                workRegionName = "Desa Sumberejo",
                isOnline = true,
                pendingCount = 2,
                todayDate = LocalDate.of(2026, 11, 12),
                recentScreenings = listOf(
                    previewScreeningItem(
                        id = "1",
                        name = "Naura Aulia",
                        ageMonths = 18,
                        gender = Gender.FEMALE,
                        heightCm = 72.0,
                        status = NutritionalStatus.STUNTED,
                        screenedAt = "2026-11-12T01:40:00Z",
                        syncStatus = "PENDING",
                    ),
                    previewScreeningItem(
                        id = "2",
                        name = "Raka Pratama",
                        ageMonths = 31,
                        gender = Gender.MALE,
                        heightCm = 90.5,
                        status = NutritionalStatus.NORMAL,
                        screenedAt = "2026-11-10T03:00:00Z",
                        syncStatus = "SYNCED",
                    ),
                    previewScreeningItem(
                        id = "3",
                        name = "Dimas Saputra",
                        ageMonths = 10,
                        gender = Gender.MALE,
                        heightCm = 66.0,
                        status = NutritionalStatus.SEVERELY_STUNTED,
                        screenedAt = "2026-11-08T02:15:00Z",
                        syncStatus = "SYNCED",
                    ),
                ),
            ),
            onStartScreeningClick = {},
            onSendNowClick = {},
            onNavigateToSync = {},
            onNavigateToHistory = {},
            onScreeningClick = {},
            onNotificationClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun HomeScreenEmptyPreview() {
    StatureTheme {
        HomeScreenContent(
            uiState = HomeUiState(
                isLoading = false,
                userName = "Sari Rahma",
                workRegionName = "Desa Sumberejo",
                isOnline = true,
            ),
            onStartScreeningClick = {},
            onSendNowClick = {},
            onNavigateToSync = {},
            onNavigateToHistory = {},
            onScreeningClick = {},
            onNotificationClick = {},
        )
    }
}

private fun previewScreeningItem(
    id: String,
    name: String,
    ageMonths: Int,
    gender: Gender,
    heightCm: Double,
    status: NutritionalStatus,
    screenedAt: String,
    syncStatus: String,
) = ActiveScreeningItem(
    screening = Screening(
        screeningId = id,
        childId = "child-$id",
        createdByUserId = "user-1",
        ageMonths = ageMonths,
        gender = gender,
        heightCm = heightCm,
        classification = status,
        screenedAt = screenedAt,
        locationSource = "GPS",
        latitude = null,
        longitude = null,
        manualRegionCode = null,
        createdAt = screenedAt,
        syncStatus = syncStatus,
        syncAttemptCount = 0,
        lastSyncError = null,
        syncedAt = if (syncStatus == "SYNCED") screenedAt else null,
    ),
    childName = name,
)
