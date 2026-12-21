package com.stature.app.core.ui.components.search

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.stature.app.R
import com.stature.app.core.ui.components.textfield.statureTextFieldColors
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.TextDisabled

/**
 * Search Bar standar Stature.
 */
@Composable
fun StatureSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Cari nama anak...",
    onClearClick: () -> Unit = {},
) {
    val isActive = query.isNotEmpty()

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = TextDisabled,
            )
        },
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = if (isActive) DeepTeal else TextDisabled,
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = onClearClick) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close_x),
                        contentDescription = "Hapus pencarian",
                        tint = Color.Unspecified,
                    )
                }
            }
        } else null,
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        colors = statureTextFieldColors(),
    )
}
