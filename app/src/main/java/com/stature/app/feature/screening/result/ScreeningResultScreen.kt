package com.stature.app.feature.screening.result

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.domain.model.Gender
import com.stature.app.feature.screening.result.components.ClassificationResultCard
import com.stature.app.feature.screening.result.components.ScreeningMetadataSection

private val TextPrimary = Color(0xFF081E26)

/**
 * Layar Tampilan Hasil Skrining Antropometri (Screening Result Screen).
 *
 * Mengikuti Design System §2.4 & §9.1.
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
                onBackClick = onBackClick,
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
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DeepTeal),
                        ) {
                            Text(
                                text = "Skrining Lagi",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepTeal,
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
                val summaryText = "${uiState.childName} • ${uiState.ageText} • $genderText • ${uiState.heightCmText}"

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Ringkasan Profil Anak & Hasil
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, DividerColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = uiState.childName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                            )
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }

                    // Kartu Klasifikasi Utama
                    ClassificationResultCard(classification = uiState.classification!!)

                    // Disclaimer Permanen Non-Diagnosis (Design System §9.1)
                    StatureBanner(
                        message = "Hasil ini adalah alat bantu skrining awal dan bukan diagnosis. Keputusan tetap pada penilaian tenaga kesehatan.",
                        type = StatureBannerType.Info,
                    )

                    // Section Rincian Metadata
                    ScreeningMetadataSection(
                        screenedAtFormatted = uiState.screenedAtFormatted,
                        heightCmText = uiState.heightCmText,
                        ageText = uiState.ageText,
                        locationSource = uiState.locationSource,
                        locationNameText = uiState.locationNameText,
                        syncStatusText = uiState.syncStatusText,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreeningResultTopBar(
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
