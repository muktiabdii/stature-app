package com.stature.app.feature.screening.form.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.NumericInputStyle
import com.stature.app.core.ui.theme.OutlineColor
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary

private val DisabledFieldColor = Color(0xFFE3EAE8)
private val DisabledContentColor = Color(0xFF9AA8AC)
private val DefaultLabelColor = Color(0xFF263B43)

/**
 * Field input tinggi badan khusus skrining (cm).
 *
 * Menggunakan gaya [NumericInputStyle] dan keyboard desimal. Menerima titik maupun koma
 * sebagai pemisah desimal (Hi-Fi menampilkan "72,0").
 * - [readOnly]: dipakai saat proses hitung berjalan (tampilan tetap normal, tidak bisa diubah).
 * - [enabled] = false: tampilan abu-abu terkunci (mis. sesi habis).
 * - [helperText]: keterangan di bawah field, disembunyikan saat error.
 */
@Composable
fun HeightInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Tinggi badan",
    placeholder: String = "0,0",
    helperText: String? = null,
    labelColor: Color = DefaultLabelColor,
    isError: Boolean = false,
    errorMessage: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = when {
                !enabled -> DisabledContentColor
                isError -> ErrorStrong
                else -> labelColor
            },
        )
        Spacer(Modifier.height(6.dp))

        OutlinedTextField(
            value = value,
            onValueChange = { newValue ->
                // Hanya angka dan satu pemisah desimal (titik atau koma).
                if (newValue.isEmpty() || newValue.matches(Regex("^\\d*[.,]?\\d*$"))) {
                    onValueChange(newValue)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            textStyle = NumericInputStyle.copy(
                color = when {
                    !enabled -> DisabledContentColor
                    isError -> ErrorStrong
                    else -> MaterialTheme.colorScheme.onSurface
                },
            ),
            placeholder = {
                Text(
                    text = placeholder,
                    style = NumericInputStyle.copy(color = if (enabled) TextDisabled else DisabledContentColor),
                )
            },
            trailingIcon = {
                Text(
                    text = "cm",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) TextSecondary else DisabledContentColor,
                    modifier = Modifier.padding(end = 8.dp),
                )
            },
            singleLine = true,
            enabled = enabled,
            readOnly = readOnly,
            isError = isError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = MaterialTheme.shapes.small,
            colors = heightFieldColors(),
        )

        if (isError && errorMessage != null) {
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
private fun heightFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DeepTeal,
    unfocusedBorderColor = OutlineColor,
    errorBorderColor = ErrorStrong,
    disabledBorderColor = DisabledFieldColor,
    cursorColor = DeepTeal,
    errorCursorColor = ErrorStrong,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    errorTextColor = ErrorStrong,
    disabledTextColor = DisabledContentColor,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    errorContainerColor = MaterialTheme.colorScheme.surface,
    disabledContainerColor = DisabledFieldColor,
)
