package com.stature.app.core.ui.components.textfield

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import com.stature.app.R
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.TextSecondary

/**
 * Text Field Kata Sandi Stature.
 *
 * Mengikuti Design System §8.2 dengan toggle tampilkan/sembunyikan kata sandi.
 */
@Composable
fun StaturePasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    isError: Boolean = false,
    errorMessage: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions(
        keyboardType = KeyboardType.Password,
        imeAction = ImeAction.Done,
    ),
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    hidePasswordDescription: String? = null,
    showPasswordDescription: String? = null,
) {
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    StatureTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        placeholder = placeholder,
        isError = isError,
        errorMessage = errorMessage,
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (passwordVisible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        trailingIcon = {
            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                Icon(
                    painter = if (passwordVisible) {
                        painterResource(R.drawable.ic_visibility_off)
                    } else {
                        painterResource(R.drawable.ic_visibility)
                    },
                    contentDescription = if (passwordVisible) {
                        hidePasswordDescription ?: stringResource(R.string.login_hide_password)
                    } else {
                        showPasswordDescription ?: stringResource(R.string.login_show_password)
                    },
                    tint = TextSecondary,
                )
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun StaturePasswordFieldPreview() {
    StatureTheme {
        StaturePasswordField(
            value = "password123",
            onValueChange = {},
            label = "Kata sandi",
            placeholder = "Masukkan kata sandi",
        )
    }
}
