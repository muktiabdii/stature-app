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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.components.textfield.statureTextFieldColors
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.NumericInputStyle
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Field input tinggi badan khusus skrining (cm).
 *
 * Menggunakan gaya [NumericInputStyle] (32sp SemiBold "tnum") dan keyboard desimal.
 * Design System §8.2 & §12.5.
 */
@Composable
fun HeightInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Tinggi badan (cm)",
    placeholder: String = "0.0",
    isError: Boolean = false,
    errorMessage: String? = null,
    enabled: Boolean = true,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isError) ErrorStrong else TextSecondary,
        )
        Spacer(Modifier.height(6.dp))

        OutlinedTextField(
            value = value,
            onValueChange = { newValue ->
                // Filter hanya mengizinkan angka dan satu titik desimal
                if (newValue.isEmpty() || newValue.matches(Regex("^\\d*\\.?\\d*$"))) {
                    onValueChange(newValue)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            textStyle = NumericInputStyle.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            placeholder = {
                Text(
                    text = placeholder,
                    style = NumericInputStyle.copy(color = TextDisabled),
                )
            },
            trailingIcon = {
                Text(
                    text = "cm",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(end = 8.dp),
                )
            },
            singleLine = true,
            enabled = enabled,
            isError = isError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = MaterialTheme.shapes.small,
            colors = statureTextFieldColors(),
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
        }
    }
}
