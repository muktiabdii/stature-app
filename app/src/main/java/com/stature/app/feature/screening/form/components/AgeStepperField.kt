package com.stature.app.feature.screening.form.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.OutlineColor
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary

private val LabelColor = Color(0xFF263B43)
private val ValueColor = Color(0xFF263B43)
private val FocusBorderColor = Color(0xFF267C78)
private val DisabledFieldColor = Color(0xFFE3EAE8)
private val DisabledContentColor = Color(0xFF9AA8AC)

/**
 * Input usia (bulan) dengan tombol − dan + di kedua sisi, sesuai Hi-Fi.
 *
 * Angka bisa diketik langsung atau diubah lewat tombol. Tombol − nonaktif saat kosong atau 0.
 * - [readOnly]: dipakai saat proses hitung berjalan.
 * - [enabled] = false: tampilan abu-abu terkunci (mis. sesi habis).
 */
@Composable
fun AgeStepperField(
    value: String,
    onValueChange: (String) -> Unit,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Usia (bulan)",
    placeholder: String = "Isi usia",
    helperText: String? = "Usia anak hari ini, dalam bulan.",
    errorMessage: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
) {
    val isError = errorMessage != null
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val interactive = enabled && !readOnly
    val ageValue = value.toIntOrNull()

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = when {
                !enabled -> DisabledContentColor
                isError -> ErrorStrong
                else -> LabelColor
            },
        )
        Spacer(Modifier.height(6.dp))

        Surface(
            shape = MaterialTheme.shapes.small,
            color = if (enabled) MaterialTheme.colorScheme.surface else DisabledFieldColor,
            border = BorderStroke(
                width = if (isError || isFocused) 2.dp else 1.dp,
                color = when {
                    !enabled -> DisabledFieldColor
                    isError -> ErrorStrong
                    isFocused -> FocusBorderColor
                    else -> OutlineColor
                },
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .height(52.dp)
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepperButton(
                    iconRes = R.drawable.ic_stepper_minus,
                    contentDescription = "Kurangi usia",
                    enabled = interactive && ageValue != null && ageValue > 0,
                    onClick = onDecrement,
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        enabled = enabled,
                        readOnly = readOnly,
                        singleLine = true,
                        interactionSource = interactionSource,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        cursorBrush = SolidColor(DeepTeal),
                        textStyle = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            color = when {
                                !enabled -> DisabledContentColor
                                isError -> ErrorStrong
                                else -> ValueColor
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.Center) {
                                if (value.isEmpty()) {
                                    Text(
                                        text = placeholder,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (enabled) TextDisabled else DisabledContentColor,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                }

                StepperButton(
                    iconRes = R.drawable.ic_stepper_plus,
                    contentDescription = "Tambah usia",
                    enabled = interactive,
                    onClick = onIncrement,
                )
            }
        }

        if (errorMessage != null) {
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_error),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = ErrorStrong,
                )
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = ErrorStrong,
                )
            }
        } else if (helperText != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = helperText,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) TextSecondary else DisabledContentColor,
            )
        }
    }
}

@Composable
private fun StepperButton(
    iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (enabled) OffWhite else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp),
            tint = if (enabled) DeepTeal else DisabledContentColor,
        )
    }
}
