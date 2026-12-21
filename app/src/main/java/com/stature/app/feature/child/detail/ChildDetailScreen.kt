package com.stature.app.feature.child.detail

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.badge.StatureBadge
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.TextSecondary

// Warna yang diambil langsung dari Hi-Fi. Ganti dengan token theme bila sudah ada yang setara.
private val TextPrimary = Color(0xFF081E26)
private val DividerColor = Color(0xFFDCE5E3)
private val ItemDividerColor = Color(0xFFF0F4F3)
private val DashedBorderColor = Color(0xFFC5D3D0)
private val OutlineTeal = Color(0xFF267C78)
private val InactiveAvatarBackground = Color(0xFFE4ECEB)
private val DisabledButtonBackground = Color(0xFFE3EAE8)
private val DisabledButtonContent = Color(0xFF9AA8AC)

/**
 * Layar Detail Profil Anak (Child Detail Screen).
 * Disesuaikan dengan Hi-Fi: avatar dan nama di tengah, kartu info (tanggal lahir, alamat,
 * wilayah), tombol Mulai Skrining + Ubah Data, lalu riwayat skrining.
 */
@Composable
fun ChildDetailScreen(
    onBackClick: () -> Unit,
    onEditClick: (String) -> Unit,
    onStartScreeningClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChildDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            ChildDetailTopBar(
                title = uiState.child?.name ?: stringResource(R.string.child_detail_title),
                onBackClick = onBackClick,
            )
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
            uiState.isNotFound || uiState.child == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    StatureEmptyState(
                        title = "Profil tidak ditemukan",
                        description = "Data anak yang Anda cari tidak tersedia atau sudah dihapus.",
                    )
                }
            }
            else -> {
                val child = uiState.child!!
                val isInactive = !uiState.isActive
                val isMale = child.gender.name == "MALE"
                val genderText = if (isMale) "Laki-laki" else "Perempuan"
                val ageText = uiState.ageText.orEmpty()
                val dobText = uiState.displayDateOfBirth.ifBlank { child.dateOfBirth }
                // Hi-Fi hanya menampilkan tingkat desa, mis. "Desa Sumberejo".
                val regionText = uiState.workRegionText
                    .ifBlank { child.assignedRegionCode }
                    .substringBefore(",")
                    .trim()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ProfileHeader(
                        name = child.name,
                        subtitle = if (ageText.isNotBlank()) "$ageText • $genderText" else genderText,
                        isInactive = isInactive,
                    )

                    Spacer(Modifier.height(0.dp))

                    // Kartu info
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, DividerColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            DetailItem(label = "Tanggal lahir", value = dobText, emphasized = true)
                            ItemDivider()
                            DetailItem(label = "Alamat", value = child.address)
                            ItemDivider()
                            DetailItem(label = "Wilayah", value = regionText)
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Mulai Skrining (terkunci jika anak nonaktif)
                    StartScreeningButton(
                        text = stringResource(R.string.child_detail_screening_button),
                        enabled = !isInactive,
                        onClick = { onStartScreeningClick(child.childId) },
                    )

                    if (isInactive) {
                        StatureBanner(
                            message = stringResource(R.string.child_detail_inactive_banner),
                            type = StatureBannerType.Warning,
                        )
                    }

                    EditDataButton(onClick = { onEditClick(child.childId) })

                    Spacer(Modifier.height(12.dp))

                    // Riwayat skrining
                    Text(
                        text = stringResource(R.string.child_detail_history_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        modifier = Modifier.semantics { heading() },
                    )

                    EmptyScreeningHistory()
                }
            }
        }
    }
}

/** Top bar Hi-Fi: panah kembali dan nama anak sebagai judul, tanpa garis pemisah. */
@Composable
private fun ChildDetailTopBar(
    title: String,
    onBackClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(OffWhite)
            .statusBarsPadding()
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
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
    }
}

/** Avatar inisial, nama, serta umur dan jenis kelamin; semuanya rata tengah. */
@Composable
private fun ProfileHeader(
    name: String,
    subtitle: String,
    isInactive: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(if (isInactive) InactiveAvatarBackground else SoftMint),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = getInitials(name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (isInactive) TextSecondary else DeepTeal,
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = name,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
            )
            if (isInactive) {
                StatureBadge(text = "Nonaktif")
            }
        }
    }
}

@Composable
private fun DetailItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
            color = TextPrimary,
        )
    }
}

@Composable
private fun ItemDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(ItemDividerColor),
    )
}

/** Tombol utama dengan ikon. Saat nonaktif tampil abu-abu dengan ikon gembok. */
@Composable
private fun StartScreeningButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = DeepTeal,
            contentColor = Color.White,
            disabledContainerColor = DisabledButtonBackground,
            disabledContentColor = DisabledButtonContent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        Icon(
            painter = painterResource(if (enabled) R.drawable.ic_ruler_measure else R.drawable.ic_lock),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Tombol outline "Ubah Data" dengan ikon pensil. */
@Composable
private fun EditDataButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, OutlineTeal),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = DeepTeal),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_edit),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "Ubah Data",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Keadaan kosong riwayat: kartu garis putus-putus dengan ikon, judul, dan petunjuk. */
@Composable
private fun EmptyScreeningHistory(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind {
                val strokeWidth = 1.dp.toPx()
                drawRoundRect(
                    color = DashedBorderColor,
                    topLeft = Offset(strokeWidth / 2, strokeWidth / 2),
                    size = Size(size.width - strokeWidth, size.height - strokeWidth),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
                        ),
                    ),
                )
            }
            .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(SoftMint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ruler_measure),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = DeepTeal,
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = "Belum ada skrining untuk anak ini.",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(4.dp))

        Text(
            text = "Tekan tombol Mulai Skrining di atas untuk mencatat pengukuran pertama.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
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
