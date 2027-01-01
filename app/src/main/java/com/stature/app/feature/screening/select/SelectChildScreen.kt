package com.stature.app.feature.screening.select

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.banner.StatureBanner
import com.stature.app.core.ui.components.banner.StatureBannerType
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.components.search.StatureSearchBar
import com.stature.app.core.ui.components.skeleton.SelectChildSkeleton
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.Charcoal
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.OutlineColor
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.SurfaceWhite
import com.stature.app.core.ui.theme.TealGreen
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.core.ui.theme.WarmOrange
import com.stature.app.domain.model.Child
import com.stature.app.domain.model.Gender
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

/**
 * Layar Pilih Anak sebelum memasuki formulir skrining dari Beranda.
 *
 * Hanya mengizinkan pemilihan 1 profil anak aktif (`ACTIVE`) dalam satu waktu.
 */
@Composable
fun SelectChildScreen(
    onBackClick: () -> Unit,
    onAddChildClick: () -> Unit,
    onProceedClick: (childId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SelectChildViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    SelectChildScreenContent(
        uiState = uiState,
        onBackClick = onBackClick,
        onSearchQueryChange = viewModel::onSearchQueryChanged,
        onChildClick = viewModel::onChildClicked,
        onAddChildClick = onAddChildClick,
        onProceedClick = {
            uiState.selectedChildId?.let(onProceedClick)
        },
        modifier = modifier,
    )
}

@Composable
internal fun SelectChildScreenContent(
    uiState: SelectChildUiState,
    onBackClick: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onChildClick: (String) -> Unit,
    onAddChildClick: () -> Unit,
    onProceedClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = uiState.todayDate ?: LocalDate.now(ZoneId.of("Asia/Jakarta"))

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            StatureTopAppBar(
                title = stringResource(R.string.select_child_title),
                onBackClick = onBackClick,
            )
        },
        bottomBar = {
            SelectChildBottomBar(
                enabled = uiState.canProceed,
                onClick = onProceedClick,
            )
        },
    ) { paddingValues ->
        when {
            uiState.isLoading -> {
                SelectChildSkeleton(modifier = Modifier.padding(paddingValues))
            }
            !uiState.hasAnyActiveChild && uiState.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) {
                    StatureEmptyState(
                        title = stringResource(R.string.select_child_load_error),
                        description = uiState.errorMessage.ifBlank {
                            stringResource(R.string.child_list_load_error_message)
                        },
                    )
                }
            }
            !uiState.hasAnyActiveChild && uiState.errorMessage == null -> {
                SelectChildEmptyState(
                    onAddChildClick = onAddChildClick,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                ) {
                    StatureSearchBar(
                        query = uiState.searchQuery,
                        onQueryChange = onSearchQueryChange,
                        placeholder = stringResource(R.string.select_child_search_placeholder),
                        onClearClick = { onSearchQueryChange("") },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    )

                    if (uiState.errorMessage != null) {
                        StatureBanner(
                            message = uiState.errorMessage.ifBlank {
                                stringResource(R.string.select_child_load_error)
                            },
                            type = StatureBannerType.Error,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.select_child_section_header,
                                uiState.children.size,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary,
                            modifier = Modifier.semantics { heading() },
                        )

                        if (uiState.selectedChildId != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check_mark),
                                    contentDescription = null,
                                    tint = TealGreen,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.select_child_selected_count),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TealGreen,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.select_child_hint_pick_one),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                            )
                        }
                    }

                    val isSearchNoResults = uiState.children.isEmpty() &&
                        uiState.searchQuery.isNotBlank() &&
                        uiState.errorMessage == null
                    if (isSearchNoResults) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.child_search_no_results),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextDisabled,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            AddChildLinkRow(onClick = onAddChildClick)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = uiState.children,
                                key = { it.childId },
                            ) { child ->
                                SelectableChildCard(
                                    child = child,
                                    todayDate = today,
                                    isSelected = child.childId == uiState.selectedChildId,
                                    onClick = { onChildClick(child.childId) },
                                )
                            }

                            item(key = "add_child_link") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AddChildLinkRow(onClick = onAddChildClick)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddChildLinkRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_plus),
            contentDescription = null,
            tint = TealGreen,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = stringResource(R.string.select_child_add_link),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = TealGreen,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SelectableChildCard(
    child: Child,
    todayDate: LocalDate,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (isSelected) SoftMint else SurfaceWhite
    val borderStroke = if (isSelected) {
        BorderStroke(1.5.dp, TealGreen)
    } else {
        BorderStroke(1.dp, DividerColor)
    }
    val avatarColor = if (isSelected) TealGreen else SoftMint
    val avatarTextColor = if (isSelected) Color.White else DeepTeal
    val genderText = if (child.gender == Gender.MALE) {
        stringResource(R.string.select_child_gender_male)
    } else {
        stringResource(R.string.select_child_gender_female)
    }
    val ageMonths = calculateTotalMonths(child.dateOfBirth, todayDate)
    val subtitleText = if (ageMonths != null) {
        stringResource(R.string.select_child_meta_format, ageMonths, genderText)
    } else {
        genderText
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = borderStroke,
        modifier = modifier
            .fillMaxWidth()
            .semantics { selected = isSelected },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(avatarColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = getInitials(child.name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = avatarTextColor,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = child.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DeepTeal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(TealGreen),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_mark),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .border(width = 1.5.dp, color = OutlineColor, shape = CircleShape),
                )
            }
        }
    }
}

@Composable
private fun SelectChildEmptyState(
    onAddChildClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_ilustrasi_laporan_anak),
            contentDescription = null,
            modifier = Modifier.size(112.dp),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.select_child_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = DeepTeal,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.select_child_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onAddChildClick,
            shape = MaterialTheme.shapes.medium,
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
            ),
            colors = ButtonDefaults.buttonColors(
                containerColor = WarmOrange,
                contentColor = Charcoal,
            ),
            modifier = Modifier.height(48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_plus),
                contentDescription = null,
                tint = Charcoal,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.select_child_empty_button),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Charcoal,
            )
        }
    }
}

@Composable
private fun SelectChildBottomBar(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(OffWhite),
    ) {
        HorizontalDivider(color = DividerColor)
        Box(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            Button(
                onClick = onClick,
                enabled = enabled,
                shape = MaterialTheme.shapes.medium,
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    disabledElevation = 0.dp,
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DeepTeal,
                    contentColor = Color.White,
                    disabledContainerColor = DividerColor,
                    disabledContentColor = TextDisabled,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(
                    text = stringResource(R.string.select_child_next_button),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (enabled) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer { rotationZ = 180f },
                    )
                }
            }
        }
    }
}

private fun calculateTotalMonths(dobString: String, todayDate: LocalDate): Int? {
    if (dobString.isBlank()) return null
    return runCatching {
        val dob = LocalDate.parse(dobString.trim())
        if (dob.isAfter(todayDate)) return null
        val period = Period.between(dob, todayDate)
        (period.years * 12 + period.months).coerceAtLeast(0)
    }.getOrNull()
}

private fun getInitials(name: String): String {
    val parts = name.trim().split("\\s+".toRegex()).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> ""
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SelectChildSelectedPreview() {
    StatureTheme {
        SelectChildScreenContent(
            uiState = SelectChildUiState(
                isLoading = false,
                hasAnyActiveChild = true,
                selectedChildId = "1",
                todayDate = LocalDate.of(2026, 11, 10),
                children = listOf(
                    previewChild("1", "Naura Aulia", "2025-05-10", Gender.FEMALE),
                    previewChild("2", "Raka Pratama", "2024-04-10", Gender.MALE),
                    previewChild("3", "Dimas Saputra", "2026-01-10", Gender.MALE),
                ),
            ),
            onBackClick = {},
            onSearchQueryChange = {},
            onChildClick = {},
            onAddChildClick = {},
            onProceedClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun SelectChildEmptyPreview() {
    StatureTheme {
        SelectChildScreenContent(
            uiState = SelectChildUiState(
                isLoading = false,
                hasAnyActiveChild = false,
            ),
            onBackClick = {},
            onSearchQueryChange = {},
            onChildClick = {},
            onAddChildClick = {},
            onProceedClick = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Select Child - Search No Results")
@Composable
private fun SelectChildSearchNoResultsPreview() {
    StatureTheme {
        SelectChildScreenContent(
            uiState = SelectChildUiState(
                isLoading = false,
                hasAnyActiveChild = true,
                searchQuery = "Zzz",
                children = emptyList(),
            ),
            onBackClick = {},
            onSearchQueryChange = {},
            onChildClick = {},
            onAddChildClick = {},
            onProceedClick = {},
        )
    }
}

private fun previewChild(id: String, name: String, dob: String, gender: Gender) = Child(
    childId = id,
    name = name,
    dateOfBirth = dob,
    gender = gender,
    address = "",
    assignedRegionCode = "3573010001",
    recordStatus = "ACTIVE",
    createdByUserId = "user-1",
    updatedByUserId = null,
    createdAt = "",
    updatedAt = "",
    syncStatus = "SYNCED",
    syncAttemptCount = 0,
    lastSyncError = null,
    syncedAt = null,
    pendingChangeId = null,
    serverVersion = 1L,
)
