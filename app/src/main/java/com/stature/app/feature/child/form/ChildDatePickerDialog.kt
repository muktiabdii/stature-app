package com.stature.app.feature.child.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.TextSecondary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val DialogTextPrimary = Color(0xFF263B43)

/** Lebar rancangan DatePicker Material 3; di bawah ini dialog diskalakan, bukan dipotong. */
private val DatePickerDesignWidth = 360.dp

/**
 * Dialog pemilih tanggal lahir.
 *
 * - Selalu punya margin 24dp di kiri-kanan layar. DatePicker Material 3 lebarnya minimal 360dp,
 *   jadi pada layar sempit dialog diperkecil secara proporsional agar tidak mepet atau terpotong.
 * - Warna mengikuti tema Stature (teal), sudut 24dp, judul, dan tombol aksi yang rapi.
 * - Tanggal yang sudah tersimpan (mode ubah) otomatis terpilih saat dialog dibuka.
 *
 * @param initialDateIso tanggal lahir saat ini dalam format `yyyy-MM-dd`, boleh kosong.
 * @param onConfirm dipanggil dengan tanggal terpilih dalam format `yyyy-MM-dd`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildDatePickerDialog(
    initialDateIso: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = remember(initialDateIso) { parseIsoToUtcMillis(initialDateIso) },
        selectableDates = remember {
            object : SelectableDates {
                // Tanggal lahir tidak boleh di masa depan.
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    utcTimeMillis <= System.currentTimeMillis()
            }
        },
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            ScaleDownToFit(designWidth = DatePickerDesignWidth) {
                Surface(
                    modifier = Modifier.width(DatePickerDesignWidth),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                ) {
                    Column {
                        DatePicker(
                            state = datePickerState,
                            title = {
                                Text(
                                    text = "Pilih tanggal lahir",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 20.dp),
                                )
                            },
                            colors = DatePickerDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = TextSecondary,
                                headlineContentColor = DialogTextPrimary,
                                weekdayContentColor = TextSecondary,
                                subheadContentColor = TextSecondary,
                                navigationContentColor = DialogTextPrimary,
                                dayContentColor = DialogTextPrimary,
                                selectedDayContainerColor = DeepTeal,
                                selectedDayContentColor = Color.White,
                                todayContentColor = DeepTeal,
                                todayDateBorderColor = DeepTeal,
                                currentYearContentColor = DeepTeal,
                                selectedYearContainerColor = DeepTeal,
                                selectedYearContentColor = Color.White,
                            ),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(
                                8.dp,
                                Alignment.End,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onDismiss) {
                                Text(
                                    text = "Batal",
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            TextButton(
                                enabled = datePickerState.selectedDateMillis != null,
                                onClick = {
                                    datePickerState.selectedDateMillis?.let { millis ->
                                        onConfirm(utcMillisToIso(millis))
                                    }
                                },
                            ) {
                                Text(
                                    text = "Pilih",
                                    color = if (datePickerState.selectedDateMillis != null) {
                                        DeepTeal
                                    } else {
                                        TextSecondary.copy(alpha = 0.5f)
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Mengukur [content] pada [designWidth] tetap, lalu memperkecilnya secara proporsional
 * (lebar dan tinggi) bila ruang yang tersedia lebih sempit. Ukuran layout dan area sentuh
 * ikut mengecil, jadi tidak ada bagian yang terpotong.
 */
@Composable
private fun ScaleDownToFit(
    designWidth: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val designWidthPx = designWidth.roundToPx()
        val placeable = measurables.first().measure(
            Constraints(
                minWidth = designWidthPx,
                maxWidth = designWidthPx,
                minHeight = 0,
                maxHeight = Constraints.Infinity,
            ),
        )

        val widthScale = if (constraints.hasBoundedWidth) {
            constraints.maxWidth.toFloat() / placeable.width
        } else {
            1f
        }
        val heightScale = if (constraints.hasBoundedHeight) {
            constraints.maxHeight.toFloat() / placeable.height
        } else {
            1f
        }
        val scale = minOf(1f, widthScale, heightScale)

        val width = (placeable.width * scale).roundToInt()
        val height = (placeable.height * scale).roundToInt()

        layout(width, height) {
            placeable.placeWithLayer(
                x = (width - placeable.width) / 2,
                y = (height - placeable.height) / 2,
            ) {
                scaleX = scale
                scaleY = scale
            }
        }
    }
}

private fun parseIsoToUtcMillis(iso: String): Long? =
    runCatching {
        LocalDate.parse(iso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }.getOrNull()

private fun utcMillisToIso(millis: Long): String =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .format(DateTimeFormatter.ISO_LOCAL_DATE)
