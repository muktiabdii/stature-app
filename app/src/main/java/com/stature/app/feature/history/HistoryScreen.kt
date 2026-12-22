package com.stature.app.feature.history

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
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
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            HistoryTopBar(title = "Riwayat Skrining")
        },
    ) { paddingValues ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = DeepTeal)
                }
            }
            uiState.screenings.isEmpty() -> {
                HistoryEmptyContent(
                    errorMessage = uiState.errorMessage,
                    modifier = Modifier.padding(paddingValues),
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                ) {
                    uiState.errorMessage?.let { message ->
                        Box(modifier = Modifier.padding(16.dp)) {
                            StatureBanner(
                                message = message,
                                type = StatureBannerType.Error,
                            )
                        }
                    }

                    val today = LocalDate.now(JakartaZone)
                    // Urutan sudah terbaru lebih dulu, jadi groupBy menjaga urutan bagian.
                    val sections = uiState.screenings.groupBy {
                        sectionLabel(it.screening.screenedAt, today)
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
private fun HistoryTopBar(title: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(OffWhite)
            .statusBarsPadding()
            .height(64.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = DeepTeal,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun HistoryEmptyContent(errorMessage: String?, modifier: Modifier = Modifier) {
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
            Image(
                painter = painterResource(R.drawable.ic_ilustrasi_history),
                contentDescription = null,
                modifier = Modifier.size(112.dp),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Belum ada riwayat skrining",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = DeepTeal,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = errorMessage ?: "Hasil skrining akan muncul di sini.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SoftMint, RoundedCornerShape(12.dp))
                .padding(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_info_circle),
                contentDescription = null,
                tint = DeepTeal,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Riwayat ini tersimpan di HP ini. Jika HP diganti atau aplikasi " +
                    "dipasang ulang, riwayat tidak ikut berpindah.",
                style = MaterialTheme.typography.labelMedium,
                color = DeepTeal,
            )
        }
    }
}

private val JakartaZone = ZoneId.of("Asia/Jakarta")
private val SectionDateFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("id-ID"))

private fun sectionLabel(isoUtc: String, today: LocalDate): String {
    val date = runCatching { Instant.parse(isoUtc).atZone(JakartaZone).toLocalDate() }
        .getOrNull() ?: return "TANGGAL TIDAK DIKETAHUI"
    return when (date) {
        today -> "HARI INI"
        today.minusDays(1) -> "KEMARIN"
        else -> date.format(SectionDateFormatter).uppercase()
    }
}
