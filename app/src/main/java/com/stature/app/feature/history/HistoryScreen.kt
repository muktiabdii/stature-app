package com.stature.app.feature.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.components.skeleton.HistorySkeleton
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.feature.history.components.GlobalScreeningItemCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Layar Pusat Riwayat Skrining Global (History Screen).
 *
 * Tampilan daftar seluruh skrining milik profil anak ACTIVE diurutkan dari terbaru.
 */
@Composable
fun HistoryScreen(
    onBackClick: () -> Unit,
    onScreeningClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onStartScreeningClick: () -> Unit = {},
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            StatureTopAppBar(title = "Riwayat Skrining")
        },
    ) { paddingValues ->
        val resolvedErrorMessage = uiState.errorMessageRes?.let { stringResource(it) }
            ?: uiState.errorMessage
        when {
            uiState.isLoading -> {
                HistorySkeleton(modifier = Modifier.padding(paddingValues))
            }
            uiState.screenings.isEmpty() && resolvedErrorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    StatureEmptyState(
                        title = stringResource(R.string.history_error_title),
                        description = resolvedErrorMessage,
                    )
                }
            }
            uiState.screenings.isEmpty() -> {
                HistoryEmptyContent(
                    onStartScreeningClick = onStartScreeningClick,
                    modifier = Modifier.padding(paddingValues),
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                ) {
                    resolvedErrorMessage?.let { message ->
                        Box(modifier = Modifier.padding(16.dp)) {
                            StatureBanner(
                                message = message,
                                type = StatureBannerType.Error,
                            )
                        }
                    }

                    val today = uiState.todayDate ?: runCatching {
                        Instant.now().atZone(JakartaZone).toLocalDate()
                    }.getOrDefault(LocalDate.now(JakartaZone))
                    val todayLabel = stringResource(R.string.history_section_today)
                    val yesterdayLabel = stringResource(R.string.history_section_yesterday)
                    val unknownDateLabel = stringResource(R.string.history_section_unknown_date)
                    // Urutan sudah terbaru lebih dulu, jadi groupBy menjaga urutan bagian.
                    val sections = uiState.screenings.groupBy {
                        sectionLabel(
                            isoUtc = it.screening.screenedAt,
                            today = today,
                            todayLabel = todayLabel,
                            yesterdayLabel = yesterdayLabel,
                            unknownDateLabel = unknownDateLabel,
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        sections.forEach { (label, sectionItems) ->
                            item(key = "header-$label") {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TextSecondary,
                                    modifier = Modifier
                                        .padding(top = 8.dp)
                                        .semantics { heading() },
                                )
                            }
                            items(
                                items = sectionItems,
                                key = { it.screening.screeningId },
                            ) { item ->
                                GlobalScreeningItemCard(
                                    item = item,
                                    onClick = { onScreeningClick(item.screening.screeningId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}



@Composable
private fun HistoryEmptyContent(
    onStartScreeningClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            StatureEmptyState(
                title = stringResource(R.string.history_empty_title),
                description = stringResource(R.string.history_empty_subtitle),
                illustrationRes = R.drawable.ic_ilustrasi_history,
                actionButtonText = stringResource(R.string.home_start_screening),
                actionIconRes = R.drawable.ic_ruler_measure,
                onActionClick = onStartScreeningClick,
            )
        }

        StatureBanner(
            message = "Riwayat ini tersimpan di HP ini. Jika HP diganti atau aplikasi " +
                "dipasang ulang, riwayat tidak ikut berpindah.",
            type = StatureBannerType.Info,
            containerColor = SoftMint,
            contentColor = DeepTeal,
            iconTint = DeepTeal,
        )
    }
}

private val JakartaZone = ZoneId.of("Asia/Jakarta")
private val SectionDateFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("id-ID"))

private fun sectionLabel(
    isoUtc: String,
    today: LocalDate,
    todayLabel: String,
    yesterdayLabel: String,
    unknownDateLabel: String,
): String {
    val date = runCatching { Instant.parse(isoUtc).atZone(JakartaZone).toLocalDate() }
        .getOrNull() ?: return unknownDateLabel
    return when (date) {
        today -> todayLabel
        today.minusDays(1) -> yesterdayLabel
        else -> date.format(SectionDateFormatter)
    }
}
