package com.stature.app.core.ui.components.button

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.TextDisabled

/**
 * Primary Button Stature.
 *
 * Mengikuti Design System §8.1 & §12.
 * Digunakan untuk aksi utama per layar (mis. Masuk, Mulai Skrining, Simpan).
 */
@Composable
fun StaturePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    loadingText: String? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = enabled && !isLoading,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = DeepTeal,
            contentColor = Color.White,
            // Saat loading tombol tetap berwarna teal (agak redup) dengan teks putih, bukan abu-abu.
            disabledContainerColor = if (isLoading) {
                DeepTeal.copy(alpha = 0.88f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            disabledContentColor = if (isLoading) Color.White else TextDisabled,
        ),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(
                text = loadingText ?: text,
                style = MaterialTheme.typography.labelLarge,
            )
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun StaturePrimaryButtonPreview() {
    StatureTheme {
        StaturePrimaryButton(
            text = "Masuk",
            onClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun StaturePrimaryButtonLoadingPreview() {
    StatureTheme {
        StaturePrimaryButton(
            text = "Masuk",
            loadingText = "Memeriksa…",
            isLoading = true,
            onClick = {},
        )
    }
}
