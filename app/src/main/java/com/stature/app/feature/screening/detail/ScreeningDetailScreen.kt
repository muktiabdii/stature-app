package com.stature.app.feature.screening.detail

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.theme.*
import com.stature.app.domain.model.Gender
import com.stature.app.domain.model.NutritionalStatus

private val TextPrimary = Color(0xFF081E26)
private val CardShape = RoundedCornerShape(12.dp)

/**
 * Layar Detail Riwayat Skrining Antropometri (Design System §2.4 & §9.1).
 *
 * @param onRetryClick dipanggil dengan screeningId saat "Coba Lagi" ditekan.
 */
@Composable
fun ScreeningDetailScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRetryClick: (String) -> Unit = {},
    viewModel: ScreeningDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val classification = uiState.classification
    val hasData = !uiState.isLoading && !uiState.isNotFound && classification != null

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = { DetailTopBar(onBackClick) },
        bottomBar = { if (hasData) LockedFooter() },
    ) { padding ->
        when {
            uiState.isLoading -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = DeepTeal)
            }

            uiState.isNotFound || classification == null -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                StatureEmptyState(
                    title = "Detail skrining tidak ditemukan",
                    description = uiState.errorMessage
                        ?: "Data catatan skrining tidak tersedia di database lokal.",
                )
            }

            else -> DetailContent(
                state = uiState,
                classification = classification,
                onRetryClick = { onRetryClick(uiState.screeningId) },
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun DetailContent(
    state: ScreeningDetailUiState,
    classification: NutritionalStatus,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rejected = state.isChildInactive && state.syncStatusRaw != "SYNCED"
    val failed = !rejected && state.syncStatusRaw == "FAILED"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (rejected) {
            Notice(
                icon = R.drawable.ic_detail_block,
                message = "Data anak ini dinonaktifkan sebelum skrining diterima. Skrining tetap tersimpan di HP ini.",
                container = ErrorContainer,
                content = OnErrorContainer,
            )
        } else if (failed) {
            Notice(
                icon = R.drawable.ic_error_circle,
                message = "Data belum berhasil dikirim setelah beberapa kali mencoba. Periksa internet lalu coba lagi.",
                container = ErrorContainer,
                content = OnErrorContainer,
            )
        }

        ResultCard(classification)
        InfoCard(state, rejected)

        when {
            rejected -> Notice(
                icon = R.drawable.ic_detail_clipboard,
                message = "Data skrining ini tetap sah sebagai riwayat rekam fisik di perangkat nakes.",
                container = SoftMint,
                content = DeepTeal,
            )

            failed -> RetrySection(onRetryClick)

            state.syncStatusRaw == "SYNCED" -> Notice(
                icon = R.drawable.ic_detail_shield,
                message = "Hasil skrining telah diproses dan tervalidasi oleh sistem e-PPGBM Dinas Kesehatan.",
                container = InfoContainer,
                content = Charcoal,
            )

            state.syncStatusRaw == "PENDING" || state.syncStatusRaw == "SYNCING" -> Notice(
                icon = R.drawable.ic_detail_offline,
                title = "Antrian Luring Aktif",
                message = "Skrining selesai dicatat secara offline. Tidak perlu tindakan tambahan.",
                container = SoftMint,
                content = TealGreen,
            )
        }
    }
}

private data class ResultStyle(
    val label: String,
    val container: Color,
    val content: Color,
    val accent: Color,
)

private fun NutritionalStatus.style() = when (this) {
    NutritionalStatus.SEVERELY_STUNTED ->
        ResultStyle("Sangat pendek", ErrorContainer, OnErrorContainer, ErrorStrong)
    NutritionalStatus.STUNTED ->
        ResultStyle("Pendek", WarningContainer, OnWarningContainer, WarningBase)
    NutritionalStatus.NORMAL ->
        ResultStyle("Normal", SuccessContainer, OnSuccessContainer, SuccessStrong)
    NutritionalStatus.TALL ->
        ResultStyle("Tinggi", InfoContainer, OnInfoContainer, InfoStrong)
}

@Composable
private fun ResultCard(classification: NutritionalStatus) {
    val style = classification.style()
    Surface(
        shape = CardShape,
        color = style.container,
        border = BorderStroke(1.dp, style.accent.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 24.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "HASIL ANTROPOMETRI",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = style.content,
                )
                Text(
                    style.label,
                    style = MaterialTheme.typography.headlineMedium,
                    color = style.content,
                )
            }
            Box(
                Modifier.size(48.dp).background(Color.White.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                when (classification) {
                    NutritionalStatus.SEVERELY_STUNTED -> Box(
                        Modifier.size(22.dp).background(style.accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("!", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 14.sp)
                    }
                    NutritionalStatus.STUNTED -> Glyph(R.drawable.ic_warning_triangle, style.accent, 26)
                    NutritionalStatus.NORMAL -> Glyph(R.drawable.ic_check_circle, style.accent, 26)
                    NutritionalStatus.TALL -> Glyph(R.drawable.ic_info_circle, style.accent, 26)
                }
            }
        }
    }
}

@Composable
private fun InfoCard(state: ScreeningDetailUiState, rejected: Boolean) {
    Surface(
        shape = CardShape,
        color = SurfaceWhite,
        border = BorderStroke(1.dp, DividerColor),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            InfoRow("Nama anak") {
                Value(
                    state.childName,
                    MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (state.isChildInactive) {
                    Spacer(Modifier.width(6.dp))
                    Surface(shape = RoundedCornerShape(4.dp), color = DividerColor) {
                        Text(
                            "NONAKTIF",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            InfoRow("Tanggal") { Value(state.screenedAtFormatted) }
            InfoRow("Usia") { Value(state.ageText) }
            InfoRow("Jenis kelamin") {
                Value(if (state.gender == Gender.MALE) "Laki-laki" else "Perempuan")
            }
            // < 24 bulan diukur panjang badan (PB), selebihnya tinggi badan (TB)
            InfoRow(if (state.ageMonths < 24) "Tinggi / PB" else "Tinggi / TB") {
                Value(state.heightCmText, MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), DeepTeal)
            }
            InfoRow("Lokasi posyandu") {
                if (state.locationSource == "GPS") {
                    Glyph(R.drawable.ic_detail_navigation, TealGreen, 16)
                    Spacer(Modifier.width(4.dp))
                }
                Value(state.locationNameText)
            }
            SyncStatus(state, rejected)
        }
    }
}

@Composable
private fun InfoRow(label: String, divider: Boolean = true, value: @Composable RowScope.() -> Unit) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Spacer(Modifier.width(12.dp))
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                content = value,
            )
        }
        if (divider) HorizontalDivider(color = DividerColor)
    }
}

@Composable
private fun Value(
    text: String,
    style: TextStyle = MaterialTheme.typography.labelLarge,
    color: Color = TextPrimary,
    modifier: Modifier = Modifier,
) {
    Text(text, style = style, color = color, textAlign = TextAlign.End, modifier = modifier)
}

private data class SyncStyle(
    val label: String,
    @DrawableRes val icon: Int,
    val container: Color,
    val content: Color,
    val note: String?,
)

@Composable
private fun SyncStatus(state: ScreeningDetailUiState, rejected: Boolean) {
    val style = when {
        rejected -> SyncStyle(
            "Ditolak: Anak Nonaktif", R.drawable.ic_close_circle, ErrorContainer, OnErrorContainer,
            "Data tidak diunggah ulang ke server pusat.",
        )
        state.syncStatusRaw == "SYNCED" -> SyncStyle(
            "Terkirim", R.drawable.ic_cloud_done, SuccessContainer, OnSuccessContainer,
            "Data telah tersimpan di server Dinas Kesehatan.",
        )
        state.syncStatusRaw == "FAILED" -> SyncStyle(
            "Gagal dikirim", R.drawable.ic_detail_sync_problem, ErrorContainer, OnErrorContainer,
            state.syncAttemptCount?.let { "Gagal terkirim setelah $it× percobaan." }
                ?: "Gagal terkirim ke server.",
        )
        state.syncStatusRaw == "PENDING" -> SyncStyle(
            "Menunggu dikirim", R.drawable.ic_clock, WarningContainer, OnWarningContainer,
            "Tersimpan di HP ini. Akan dikirim otomatis saat ada internet.",
        )
        else -> SyncStyle(
            state.syncStatusText, R.drawable.ic_clock, WarningContainer, OnWarningContainer, null,
        )
    }

    InfoRow("Status data", divider = false) {
        Surface(shape = CircleShape, color = style.container) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(style.icon, style.content, 14)
                Spacer(Modifier.width(4.dp))
                Text(
                    style.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = style.content,
                )
            }
        }
    }
    style.note?.let {
        Text(
            it,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun Notice(
    @DrawableRes icon: Int,
    message: String,
    container: Color,
    content: Color,
    title: String? = null,
) {
    Surface(
        shape = CardShape,
        color = container,
        border = BorderStroke(1.dp, content.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp).semantics(mergeDescendants = true) {}) {
            Glyph(icon, content, 20)
            Spacer(Modifier.width(10.dp))
            Column {
                title?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = content) }
                Text(message, style = MaterialTheme.typography.labelMedium, color = content)
            }
        }
    }
}

@Composable
private fun RetrySection(onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onClick,
            shape = CardShape,
            border = BorderStroke(1.dp, TealGreen.copy(alpha = 0.4f)),
            colors = ButtonDefaults.buttonColors(containerColor = SoftMint, contentColor = DeepTeal),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Glyph(R.drawable.ic_detail_refresh, DeepTeal, 18)
            Spacer(Modifier.width(8.dp))
            Text("Coba Lagi", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Tekan untuk memulai ulang proses pengiriman data.",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** Ikon dekoratif; maknanya selalu disertai teks di sebelahnya. */
@Composable
private fun Glyph(@DrawableRes icon: Int, tint: Color, size: Int) {
    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(size.dp))
}

@Composable
private fun LockedFooter() {
    Column(Modifier.fillMaxWidth().background(OffWhite)) {
        HorizontalDivider(color = DividerColor)
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(R.drawable.ic_lock, TextSecondary, 14)
            Spacer(Modifier.width(6.dp))
            Text(
                "Catatan skrining tidak bisa diubah setelah disimpan.",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )
        }
    }
}

@Composable
private fun DetailTopBar(onBackClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(OffWhite)) {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBackClick) {
                Icon(painterResource(R.drawable.ic_back), contentDescription = "Kembali", tint = TextPrimary)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "Detail Skrining",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        HorizontalDivider(color = DividerColor)
    }
}
