package com.stature.app.feature.sync.conflict.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stature.app.R
import com.stature.app.core.common.util.DateTimeUtils
import com.stature.app.core.ui.components.button.StaturePrimaryButton
import com.stature.app.core.ui.components.button.StatureSecondaryButton
import com.stature.app.core.ui.components.pill.StatureStatusPill
import com.stature.app.core.ui.theme.LocalStatusColors
import com.stature.app.domain.model.Gender
import com.stature.app.feature.sync.conflict.ConflictData
import com.stature.app.feature.sync.conflict.ConflictResolutionError
import com.stature.app.feature.sync.conflict.ConflictResolutionOption
import java.time.Instant

/**
 * Representasi satu baris field yang dibandingkan antara data perangkat dan snapshot server.
 */
data class ConflictFieldComparison(
    @param:StringRes val labelRes: Int,
    val localValue: String,
    val serverValue: String,
    val isDifferent: Boolean,
)

/**
 * Menyusun daftar perbandingan seluruh 7 field wajib antara profil lokal dan snapshot server.
 */
@Composable
fun rememberConflictFieldComparisons(data: ConflictData): List<ConflictFieldComparison> {
    val unavailable = stringResource(R.string.conflict_value_unavailable)
    val local = data.localChild
    val server = data.serverSnapshot

    val localNameDisplay = local.name.trim().ifBlank { unavailable }
    val serverNameDisplay = server.name.trim().ifBlank { unavailable }

    val localDobDisplay = DateTimeUtils.formatIndonesianDate(local.dateOfBirth.trim()).ifBlank { unavailable }
    val serverDobDisplay = DateTimeUtils.formatIndonesianDate(server.dateOfBirth.trim()).ifBlank { unavailable }

    val localGenderDisplay = genderLabel(local.gender)
    val serverGenderDisplay = genderLabel(server.gender)

    val localAddressDisplay = local.address.trim().ifBlank { unavailable }
    val serverAddressDisplay = server.address.trim().ifBlank { unavailable }

    val localStatusDisplay = recordStatusLabel(local.recordStatus, unavailable)
    val serverStatusDisplay = recordStatusLabel(server.recordStatus, unavailable)

    val localUpdatedDisplay = DateTimeUtils.formatIndonesianDateTime(local.updatedAt) ?: unavailable
    val serverUpdatedDisplay = DateTimeUtils.formatIndonesianDateTime(server.serverUpdatedAt) ?: unavailable

    val localVersionDisplay = local.serverVersion?.let {
        stringResource(R.string.conflict_server_version_format, it)
    } ?: unavailable
    val serverVersionDisplay = server.serverVersion?.let {
        stringResource(R.string.conflict_server_version_format, it)
    } ?: unavailable

    val isUpdatedAtDifferent = !areTimestampsEquivalent(local.updatedAt, server.serverUpdatedAt)

    return listOf(
        ConflictFieldComparison(
            labelRes = R.string.conflict_field_name,
            localValue = localNameDisplay,
            serverValue = serverNameDisplay,
            isDifferent = local.name.trim() != server.name.trim(),
        ),
        ConflictFieldComparison(
            labelRes = R.string.conflict_field_dob,
            localValue = localDobDisplay,
            serverValue = serverDobDisplay,
            isDifferent = local.dateOfBirth.trim() != server.dateOfBirth.trim(),
        ),
        ConflictFieldComparison(
            labelRes = R.string.conflict_field_gender,
            localValue = localGenderDisplay,
            serverValue = serverGenderDisplay,
            isDifferent = local.gender != server.gender,
        ),
        ConflictFieldComparison(
            labelRes = R.string.conflict_field_address,
            localValue = localAddressDisplay,
            serverValue = serverAddressDisplay,
            isDifferent = local.address.trim() != server.address.trim(),
        ),
        ConflictFieldComparison(
            labelRes = R.string.conflict_field_record_status,
            localValue = localStatusDisplay,
            serverValue = serverStatusDisplay,
            isDifferent = local.recordStatus.trim().uppercase() != server.recordStatus.trim().uppercase(),
        ),
        ConflictFieldComparison(
            labelRes = R.string.conflict_field_updated_at,
            localValue = localUpdatedDisplay,
            serverValue = serverUpdatedDisplay,
            isDifferent = isUpdatedAtDifferent,
        ),
        ConflictFieldComparison(
            labelRes = R.string.conflict_field_server_version,
            localValue = localVersionDisplay,
            serverValue = serverVersionDisplay,
            isDifferent = local.serverVersion != server.serverVersion,
        ),
    )
}

/**
 * Kartu identitas anak dan ringkasan status konflik di bagian atas layar.
 */
@Composable
fun ConflictIdentityCard(
    childName: String,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val displayName = childName.trim().ifBlank { stringResource(R.string.conflict_value_unavailable) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.tertiary),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(color = colorScheme.tertiaryContainer, shape = CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_warning_triangle),
                        contentDescription = null,
                        tint = colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                    )
                    StatureStatusPill(
                        label = stringResource(R.string.conflict_status_badge),
                        containerColor = colorScheme.tertiaryContainer,
                        contentColor = colorScheme.onTertiaryContainer,
                        iconRes = R.drawable.ic_warning_triangle,
                    )
                }
            }

            Text(
                text = stringResource(R.string.conflict_intro_message),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Kartu perbandingan adaptif (susun vertikal) untuk satu field.
 *
 * Susunan vertikal menjaga keterbacaan pada layar Android berukuran kecil
 * maupun saat ukuran font sistem diperbesar.
 */
@Composable
fun ConflictFieldComparisonCard(
    comparison: ConflictFieldComparison,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val statusColors = LocalStatusColors.current
    val borderColor = if (comparison.isDifferent) {
        colorScheme.tertiary
    } else {
        colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(comparison.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (comparison.isDifferent) {
                    Spacer(modifier = Modifier.width(8.dp))
                    StatureStatusPill(
                        label = stringResource(R.string.conflict_diff_badge),
                        containerColor = colorScheme.tertiaryContainer,
                        contentColor = colorScheme.onTertiaryContainer,
                    )
                }
            }

            ConflictValueRow(
                sourceLabel = stringResource(R.string.conflict_source_local),
                sourceContainerColor = colorScheme.primaryContainer,
                sourceContentColor = colorScheme.onPrimaryContainer,
                value = comparison.localValue,
                highlightValue = comparison.isDifferent,
            )

            HorizontalDivider(color = colorScheme.outlineVariant)

            ConflictValueRow(
                sourceLabel = stringResource(R.string.conflict_source_server),
                sourceContainerColor = statusColors.infoContainer,
                sourceContentColor = statusColors.onInfoContainer,
                value = comparison.serverValue,
                highlightValue = comparison.isDifferent,
            )
        }
    }
}

@Composable
private fun ConflictValueRow(
    sourceLabel: String,
    sourceContainerColor: Color,
    sourceContentColor: Color,
    value: String,
    highlightValue: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = sourceContainerColor,
        ) {
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = sourceContentColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (highlightValue) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Bagian pilihan tindakan resolusi konflik: Opsi A (Data Server) dan Opsi B (Data Lokal).
 */
@Composable
fun ConflictResolutionActionsSection(
    resolvingOption: ConflictResolutionOption?,
    onSelectServer: () -> Unit,
    onSelectLocal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isResolving = resolvingOption != null

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.conflict_options_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface,
            modifier = Modifier
                .padding(top = 4.dp)
                .semantics { heading() },
        )

        // Opsi A — Gunakan Data Server
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.conflict_option_server_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
                StaturePrimaryButton(
                    text = stringResource(R.string.conflict_option_server_button),
                    loadingText = stringResource(R.string.conflict_option_server_loading),
                    isLoading = resolvingOption == ConflictResolutionOption.USE_SERVER,
                    enabled = !isResolving,
                    onClick = onSelectServer,
                )
            }
        }

        // Opsi B — Pertahankan Data Lokal
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.conflict_option_local_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
                KeepLocalOutlinedButton(
                    isLoading = resolvingOption == ConflictResolutionOption.KEEP_LOCAL,
                    enabled = !isResolving,
                    onClick = onSelectLocal,
                )
            }
        }
    }
}

@Composable
private fun KeepLocalOutlinedButton(
    isLoading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled || isLoading) colorScheme.secondary else colorScheme.outlineVariant,
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colorScheme.surface,
            contentColor = colorScheme.primary,
            disabledContainerColor = if (isLoading) colorScheme.surface else colorScheme.outlineVariant,
            disabledContentColor = if (isLoading) colorScheme.primary else colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = colorScheme.primary,
                strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.conflict_option_local_loading),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        } else {
            Text(
                text = stringResource(R.string.conflict_option_local_button),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * Dialog konfirmasi eksplisit sebelum menjalankan Opsi A atau Opsi B.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConflictConfirmationDialog(
    option: ConflictResolutionOption,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val titleRes = when (option) {
        ConflictResolutionOption.USE_SERVER -> R.string.conflict_confirm_server_title
        ConflictResolutionOption.KEEP_LOCAL -> R.string.conflict_confirm_local_title
    }
    val messageRes = when (option) {
        ConflictResolutionOption.USE_SERVER -> R.string.conflict_confirm_server_message
        ConflictResolutionOption.KEEP_LOCAL -> R.string.conflict_confirm_local_message
    }
    val confirmRes = when (option) {
        ConflictResolutionOption.USE_SERVER -> R.string.conflict_confirm_server_action
        ConflictResolutionOption.KEEP_LOCAL -> R.string.conflict_confirm_local_action
    }

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge)
                .background(colorScheme.surface)
                .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.conflict_confirm_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onConfirm,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                    modifier = Modifier.height(44.dp),
                ) {
                    Text(
                        text = stringResource(confirmRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * Tampilan error penuh ketika data konflik tidak tersedia atau tidak lagi valid.
 */
@Composable
fun ConflictErrorState(
    error: ConflictResolutionError,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val (titleRes, messageRes) = resolveConflictErrorText(error)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(color = colorScheme.errorContainer, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error_circle),
                contentDescription = null,
                tint = colorScheme.onErrorContainer,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        StatureSecondaryButton(
            text = stringResource(R.string.conflict_error_back_button),
            onClick = onBackClick,
            contentColor = colorScheme.onSurface,
            borderColor = colorScheme.outline,
        )
    }
}

internal fun resolveConflictErrorText(error: ConflictResolutionError): Pair<Int, Int> =
    when (error) {
        ConflictResolutionError.ChildNotFound ->
            R.string.conflict_error_child_not_found_title to R.string.conflict_error_child_not_found_message
        ConflictResolutionError.NotInConflict ->
            R.string.conflict_error_not_in_conflict_title to R.string.conflict_error_not_in_conflict_message
        ConflictResolutionError.SnapshotNotFound ->
            R.string.conflict_error_snapshot_not_found_title to R.string.conflict_error_snapshot_not_found_message
        is ConflictResolutionError.InvalidSnapshot ->
            R.string.conflict_error_invalid_snapshot_title to R.string.conflict_error_invalid_snapshot_message
        is ConflictResolutionError.UnexpectedError ->
            R.string.conflict_error_unexpected_title to R.string.conflict_error_unexpected_message
    }

@Composable
private fun genderLabel(gender: Gender): String = when (gender) {
    Gender.MALE -> stringResource(R.string.conflict_gender_male)
    Gender.FEMALE -> stringResource(R.string.conflict_gender_female)
}

@Composable
private fun recordStatusLabel(status: String, fallback: String): String =
    when (status.trim().uppercase()) {
        "ACTIVE" -> stringResource(R.string.conflict_record_status_active)
        "INACTIVE" -> stringResource(R.string.conflict_record_status_inactive)
        "" -> fallback
        else -> status.trim()
    }

private fun areTimestampsEquivalent(first: String?, second: String?): Boolean {
    val firstTrimmed = first?.trim().orEmpty()
    val secondTrimmed = second?.trim().orEmpty()
    if (firstTrimmed == secondTrimmed) return true
    val firstInstant = runCatching { Instant.parse(firstTrimmed) }.getOrNull()
    val secondInstant = runCatching { Instant.parse(secondTrimmed) }.getOrNull()
    return firstInstant != null && secondInstant != null && firstInstant == secondInstant
}
