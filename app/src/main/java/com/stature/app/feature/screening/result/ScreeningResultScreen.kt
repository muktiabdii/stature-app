package com.stature.app.feature.screening.result

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.domain.model.Gender
import com.stature.app.feature.screening.result.components.ClassificationResultCard
import com.stature.app.feature.screening.result.components.ScreeningMetadataSection

// Warna yang diambil langsung dari Hi-Fi. Ganti dengan token theme bila sudah ada yang setara.
private val TextPrimary = Color(0xFF263B43)
private val NameColor = Color(0xFF003541)
private val OutlineTeal = Color(0xFF036A66)
private val DisclaimerBackground = Color(0xFFCBE5E1)
private val DisclaimerBorder = Color(0xFFA3CCC8)

/**
 * Layar Tampilan Hasil Skrining Antropometri (Screening Result Screen).
 *
 * Sesuai Hi-Fi: ringkasan anak satu baris, kartu klasifikasi berwarna, disclaimer non-diagnosis,
 * rincian lokasi dan status data, lalu tombol Selesai dan Skrining Lagi.
 */
@Composable
fun ScreeningResultScreen(
    onBackClick: () -> Unit,
    onDoneClick: () -> Unit,
    onScreenAgainClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ScreeningResultViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            ScreeningResultTopBar(
                title = "Hasil Skrining",
                onCloseClick = onBackClick,
            )
        },
        bottomBar = {
            if (!uiState.isLoading && !uiState.isNotFound && uiState.classification != null) {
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
                    Column(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StaturePrimaryButton(
                            text = "Selesai",
                            onClick = onDoneClick,
                        )

                        OutlinedButton(
                            onClick = { onScreenAgainClick(uiState.childId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, OutlineTeal),
                        ) {
                            Text(
                                text = "Skrining Lagi",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = NameColor,
                            )
                        }
                    }
                }
            }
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
            uiState.isNotFound || uiState.classification == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    StatureEmptyState(
                        title = "Hasil skrining tidak ditemukan",
                        description = uiState.errorMessage ?: "Data catatan skrining tidak tersedia di database lokal.",
                    )
                }
            }
            else -> {
                val genderText = if (uiState.gender == Gender.MALE) "Laki-laki" else "Perempuan"

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ChildSummaryChip(
                        name = uiState.childName,
                        details = listOf(uiState.ageText, genderText, uiState.heightCmText),
                    )

                    ClassificationResultCard(classification = uiState.classification!!)

                    // Disclaimer permanen non-diagnosis (Design System §9.1)
                    DisclaimerBanner(
                        message = "Hasil ini adalah alat bantu skrining awal dan bukan diagnosis. " +
                            "Keputusan tetap pada penilaian tenaga kesehatan.",
                    )

                    ScreeningMetadataSection(
                        locationSource = uiState.locationSource,
                        locationNameText = uiState.locationNameText,
                        syncStatusRaw = uiState.syncStatusRaw,
                    )
                }
            }
        }
    }
}

/** Top bar Hi-Fi: judul di kiri dan ikon tutup (X) di kanan, tanpa garis pemisah. */
@Composable
private fun ScreeningResultTopBar(
    title: String,
    onCloseClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(OffWhite)
            .statusBarsPadding()
            .height(64.dp)
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        IconButton(onClick = onCloseClick) {
            Icon(
                painter = painterResource(R.drawable.ic_close_x),
                contentDescription = "Tutup",
                tint = NameColor,
            )
        }
    }
}

/** Ringkasan satu baris: nama (tebal) lalu usia, jenis kelamin, dan tinggi dipisah titik tengah. */
@Composable
private fun ChildSummaryChip(
    name: String,
    details: List<String>,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, DividerColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = NameColor)) {
                    append(name)
                }
                details.filter { it.isNotBlank() }.forEach { detail ->
                    append(" · ")
                    append(detail)
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

/** Banner disclaimer berlatar hijau teal muda dengan ikon info, sesuai Hi-Fi. */
@Composable
private fun DisclaimerBanner(
    message: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DisclaimerBackground,
        border = BorderStroke(1.dp, DisclaimerBorder),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_info),
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(20.dp),
                tint = OutlineTeal,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
            )
        }
    }
}
