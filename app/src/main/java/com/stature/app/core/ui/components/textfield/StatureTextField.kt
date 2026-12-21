package com.stature.app.core.ui.components.textfield

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.ErrorStrong
import com.stature.app.core.ui.theme.OutlineColor
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Text Field standar Stature.
 *
 * Mengikuti Design System §8.2.
 * Menangani label di atas field, placeholder, serta pesan error inline di bawah field.
 */
@Composable
fun StatureTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    isError: Boolean = false,
    errorMessage: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    showErrorIcon: Boolean = true,
) {
    Column(modifier = modifier) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isError) ErrorStrong else TextSecondary,
            )
            Spacer(Modifier.height(6.dp))
        }

        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = textStyle,
            placeholder = placeholder?.let {
                {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextDisabled,
                    )
                }
            },
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            enabled = enabled,
            readOnly = readOnly,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            isError = isError,
            shape = MaterialTheme.shapes.small,
            colors = statureTextFieldColors(),
        )

        if (isError && errorMessage != null) {
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showErrorIcon) {
                    Icon(
                        painter = painterResource(R.drawable.ic_error),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = ErrorStrong,
                    )
                }
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = ErrorStrong,
                )
            }
        }
    }
}

@Composable
fun statureTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DeepTeal,
    unfocusedBorderColor = OutlineColor,
    errorBorderColor = ErrorStrong,
    focusedLabelColor = DeepTeal,
    unfocusedLabelColor = TextSecondary,
    cursorColor = DeepTeal,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
)

@Preview(showBackground = true)
@Composable
private fun StatureTextFieldPreview() {
    StatureTheme {
        StatureTextField(
            value = "nama@contoh.id",
            onValueChange = {},
            label = "Email",
            placeholder = "nama@contoh.id",
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun StatureTextFieldErrorPreview() {
    StatureTheme {
        StatureTextField(
            value = "salah",
            onValueChange = {},
            label = "Email",
            isError = true,
            errorMessage = "Format email tidak valid",
        )
    }
}
