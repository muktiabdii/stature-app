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
import androidx.compose.foundation.layout.navigationBarsPadding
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
    val statusColors = LocalStatusColors.current
    val displayName = childName.trim().ifBlank { stringResource(R.string.conflict_value_unavailable) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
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
                        .background(color = statusColors.warningContainer, shape = CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_warning_triangle),
                        contentDescription = null,
                        tint = statusColors.onWarningContainer,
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
                        containerColor = statusColors.warningContainer,
                        contentColor = statusColors.onWarningContainer,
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
 * Kartu satu field yang berbeda antara data perangkat dan server.
 *
 * Nilai disusun vertikal dalam dua blok tonal (perangkat dan server) agar tetap terbaca
 * pada layar kecil maupun saat ukuran font sistem diperbesar (Design System §3, §10).
 */
@Composable
fun ConflictFieldComparisonCard(
    comparison: ConflictFieldComparison,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val statusColors = LocalStatusColors.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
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
                text = stringResource(comparison.labelRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurfaceVariant,
            )
            ConflictValueBlock(
                sourceLabel = stringResource(R.string.conflict_source_local),
                containerColor = colorScheme.primaryContainer,
                contentColor = colorScheme.onPrimaryContainer,
                value = comparison.localValue,
            )
            ConflictValueBlock(
                sourceLabel = stringResource(R.string.conflict_source_server),
                containerColor = statusColors.infoContainer,
                contentColor = statusColors.onInfoContainer,
                value = comparison.serverValue,
            )
        }
    }
}

@Composable
private fun ConflictValueBlock(
    sourceLabel: String,
    containerColor: Color,
    contentColor: Color,
    value: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(containerColor)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = sourceLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}

/**
 * Kartu ringkas untuk field yang nilainya sama di perangkat dan server.
 */
@Composable
fun ConflictSameFieldsCard(
    comparisons: List<ConflictFieldComparison>,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            comparisons.forEachIndexed { index, comparison ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(comparison.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = comparison.localValue,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colorScheme.onSurface,
                    )
                }
                if (index < comparisons.lastIndex) {
                    HorizontalDivider(color = colorScheme.outlineVariant)
                }
            }
        }
    }
}

/**
 * Penjelasan singkat dua pilihan penyelesaian konflik (tombol aksi ada di bottom bar).
 */
@Composable
fun ConflictOptionsGuide(
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(colorScheme.primaryContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ConflictOptionGuideItem(
            title = stringResource(R.string.conflict_option_server_button),
            description = stringResource(R.string.conflict_option_server_desc),
        )
        ConflictOptionGuideItem(
            title = stringResource(R.string.conflict_option_local_button),
            description = stringResource(R.string.conflict_option_local_desc),
        )
    }
}

@Composable
private fun ConflictOptionGuideItem(
    title: String,
    description: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onPrimaryContainer,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onPrimaryContainer,
        )
    }
}

/**
 * Bottom bar berisi aksi resolusi: Opsi A (Gunakan Data Server) sebagai tombol utama
 * dan Opsi B (Pertahankan Data Lokal) sebagai tombol outline.
 */
@Composable
fun ConflictResolutionBottomBar(
    resolvingOption: ConflictResolutionOption?,
    onSelectServer: () -> Unit,
    onSelectLocal: () -> Unit,
    modifier: Modifier = Modifier,
    actionsEnabled: Boolean = true,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isResolving = resolvingOption != null
    val buttonsEnabled = actionsEnabled && !isResolving

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colorScheme.background),
    ) {
        HorizontalDivider(color = colorScheme.outlineVariant)
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StaturePrimaryButton(
                text = stringResource(R.string.conflict_option_server_button),
                loadingText = stringResource(R.string.conflict_option_server_loading),
                isLoading = resolvingOption == ConflictResolutionOption.USE_SERVER,
                enabled = buttonsEnabled,
                onClick = onSelectServer,
            )
            KeepLocalOutlinedButton(
                isLoading = resolvingOption == ConflictResolutionOption.KEEP_LOCAL,
                enabled = buttonsEnabled,
                onClick = onSelectLocal,
            )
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
        ConflictResolutionError.SessionInvalid ->
            R.string.conflict_error_session_invalid_title to R.string.conflict_error_session_invalid_message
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
        else -> fallback
    }

private fun areTimestampsEquivalent(first: String?, second: String?): Boolean {
    val firstTrimmed = first?.trim().orEmpty()
    val secondTrimmed = second?.trim().orEmpty()
    if (firstTrimmed == secondTrimmed) return true
    val firstInstant = runCatching { Instant.parse(firstTrimmed) }.getOrNull()
    val secondInstant = runCatching { Instant.parse(secondTrimmed) }.getOrNull()
    return firstInstant != null && secondInstant != null && firstInstant == secondInstant
}
