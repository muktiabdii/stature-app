package com.stature.app.feature.screening.form.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Enum mode lokasi yang didukung saat skrining.
 */
enum class LocationMode {
    GPS,
    MANUAL,
}

private val TextPrimary = Color(0xFF263B43)
private val IconTeal = Color(0xFF267C78)
private val MintSurface = Color(0xFFDCEFEB)
private val InfoBackground = Color(0xFFE4ECF6)
private val InfoText = Color(0xFF2F4B73)
private val InfoAccent = Color(0xFF4A6E9E)
private val LockedBackground = Color(0xFFEBF0EE)
private val LockedContent = Color(0xFFBFC8CA)
private val SheetHandleColor = Color(0xFFC5D3D0)

/**
 * Baris status lokasi pemeriksaan, sesuai Hi-Fi:
 * - GPS berhasil / sedang dicari: "Lokasi pemeriksaan: otomatis".
 * - GPS gagal: baris biru "Lokasi otomatis belum tersedia." dengan tautan "Pilih Wilayah".
 * - Wilayah manual terpilih: "Lokasi pemeriksaan: <nama desa>" (ketuk untuk mengubah).
 * - [enabled] = false: "Lokasi pemeriksaan: terkunci".
 */
@Composable
fun LocationSelectorCard(
    locationMode: LocationMode,
    latitude: Double?,
    longitude: Double?,
    isFetchingGps: Boolean,
    workRegionText: String,
    onPickRegionClick: () -> Unit,
    modifier: Modifier = Modifier,
    gpsErrorText: String? = null,
    onRetryGpsClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val gpsReady = latitude != null && longitude != null

    when {
        !enabled -> LocationRow(
            prefix = "Lokasi pemeriksaan: ",
            value = "terkunci",
            locked = true,
            modifier = modifier,
        )

        locationMode == LocationMode.MANUAL -> LocationRow(
            prefix = "Lokasi pemeriksaan: ",
            value = workRegionText.substringBefore(",").trim().ifBlank { "wilayah manual" },
            onClick = onPickRegionClick,
            modifier = modifier,
        )

        isFetchingGps && !gpsReady -> LocationRow(
            prefix = "Lokasi pemeriksaan: ",
            value = "mencari…",
            showProgress = true,
            modifier = modifier,
        )

        gpsReady -> LocationRow(
            prefix = "Lokasi pemeriksaan: ",
            value = "otomatis",
            modifier = modifier,
        )

        else -> GpsUnavailableRow(
            gpsErrorText = gpsErrorText,
            onRetryGpsClick = onRetryGpsClick,
            onPickRegionClick = onPickRegionClick,
            modifier = modifier,
        )
    }
}

@Composable
private fun LocationRow(
    prefix: String,
    value: String,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    showProgress: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (locked) LockedBackground else MaterialTheme.colorScheme.surface,
        border = if (locked) null else BorderStroke(1.dp, DividerColor),
        modifier = modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else it },
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = IconTeal,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_my_location),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (locked) LockedContent else IconTeal,
                )
            }
            Text(
                text = buildAnnotatedString {
                    append(prefix)
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = if (locked) LockedContent else DeepTeal)) {
                        append(value)
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (locked) LockedContent else TextPrimary,
            )
        }
    }
}

@Composable
private fun GpsUnavailableRow(
    gpsErrorText: String?,
    onRetryGpsClick: (() -> Unit)?,
    onPickRegionClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = InfoBackground,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info_circle),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(18.dp),
                    tint = InfoAccent,
                )
                Text(
                    text = gpsErrorText?.takeIf { it.isNotBlank() } ?: "Lokasi otomatis belum tersedia.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InfoText,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onRetryGpsClick != null) {
                    Text(
                        text = stringResource(R.string.screening_gps_retry),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                        color = InfoAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onRetryGpsClick)
                            .padding(vertical = 4.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.screening_gps_pick_region),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline,
                    color = InfoAccent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onPickRegionClick)
                        .padding(vertical = 4.dp),
                )
            }
        }
    }
}

/**
 * Bottom sheet "Pilih wilayah": nakes hanya bisa memakai wilayah kerjanya sendiri,
 * jadi hanya ada satu opsi (terkunci) yang sudah terpilih.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionPickerSheet(
    regionText: String,
    canConfirm: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val village = regionText.substringBefore(",").trim().ifBlank { "Wilayah kerja Anda" }
    val parent = if (regionText.contains(",")) regionText.substringAfter(",").trim() else ""

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = SheetHandleColor) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        ) {
            Text(
                text = "Pilih wilayah",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Anda hanya dapat memilih wilayah kerja Anda.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(Modifier.height(16.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MintSurface,
                border = BorderStroke(1.dp, IconTeal),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lock),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = TextPrimary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = village,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = DeepTeal,
                        )
                        if (parent.isNotBlank()) {
                            Text(
                                text = parent,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(DeepTeal),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check_mark),
                            contentDescription = "Terpilih",
                            modifier = Modifier.size(14.dp),
                            tint = Color.White,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            StaturePrimaryButton(
                text = "Gunakan Wilayah Ini",
                enabled = canConfirm,
                onClick = onConfirm,
            )

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Batal",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = IconTeal,
                )
            }
        }
    }
}
