package com.stature.app.feature.child.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.common.util.DateTimeUtils
import com.stature.app.core.ui.components.badge.StatureBadge
import com.stature.app.core.ui.components.banner.StatureSessionExpiredBanner
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.components.search.StatureSearchBar
import com.stature.app.core.ui.components.skeleton.ChildListSkeleton
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.Charcoal
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.core.ui.theme.WarmOrange
import com.stature.app.domain.model.Child

/**
 * Layar Daftar Profil Anak (Child List Screen).
 * Disesuaikan dengan referensi Hi-Fi docs/design/child management.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildListScreen(
    onAddChildClick: () -> Unit,
    onChildClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onReLoginClick: () -> Unit = {},
    viewModel: ChildListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSessionStatus()
    }

    val hasError = uiState.errorMessageRes != null
    val isDataEmpty = !uiState.isLoading && !hasError && uiState.children.isEmpty() && uiState.searchQuery.isBlank()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            StatureTopAppBar(
                title = stringResource(R.string.child_list_title),
            )
        },
        floatingActionButton = {
            if (!isDataEmpty && !uiState.isLoading && !hasError) {
                val addEnabled = !uiState.isSessionExpired
                ExtendedFloatingActionButton(
                    onClick = { if (addEnabled) onAddChildClick() },
                    containerColor = if (addEnabled) WarmOrange else DividerColor,
                    contentColor = if (addEnabled) Charcoal else TextDisabled,
                    icon = {
                        Icon(
                            painter = painterResource(if (addEnabled) R.drawable.ic_plus else R.drawable.ic_lock),
                            contentDescription = null,
                            modifier = Modifier.size(if (addEnabled) 12.dp else 18.dp),
                            tint = if (addEnabled) Charcoal else TextDisabled,
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.child_list_add_button),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (addEnabled) Charcoal else TextDisabled,
                        )
                    },
                )
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            if (uiState.isSessionExpired && !uiState.isLoading) {
                StatureSessionExpiredBanner(
                    onReLoginClick = onReLoginClick,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            val errorMessageRes = uiState.errorMessageRes
            when {
                uiState.isLoading -> {
                    ChildListSkeleton()
                }
                errorMessageRes != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        StatureEmptyState(
                            title = stringResource(R.string.child_list_load_error_title),
                            description = stringResource(errorMessageRes),
                            actionButtonText = stringResource(R.string.sync_sheet_retry),
                            onActionClick = viewModel::observeChildren,
                        )
                    }
                }
                isDataEmpty -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        StatureEmptyState(
                            title = stringResource(R.string.child_list_empty_title),
                            description = stringResource(R.string.child_list_empty_desc),
                            illustrationRes = R.drawable.ic_ilustrasi_laporan_anak,
                            actionButtonText = if (uiState.isSessionExpired) null else stringResource(R.string.child_list_add_button),
                            actionIconRes = if (uiState.isSessionExpired) null else R.drawable.ic_plus,
                            onActionClick = if (uiState.isSessionExpired) null else onAddChildClick,
                        )
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                    ) {
                        StatureSearchBar(
                            query = uiState.searchQuery,
                            onQueryChange = viewModel::onSearchQueryChanged,
                            placeholder = stringResource(R.string.child_list_search_hint),
                            onClearClick = { viewModel.onSearchQueryChanged("") },
                        )
                        Spacer(Modifier.height(16.dp))

                        if (uiState.children.isEmpty() && uiState.searchQuery.isNotBlank()) {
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
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 26.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(uiState.children, key = { it.childId }) { child ->
                                    ChildListItemCard(
                                        child = child,
                                        todayDate = uiState.todayDate,
                                        onClick = { onChildClick(child.childId) },
                                    )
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
private fun ChildListItemCard(
    child: Child,
    todayDate: java.time.LocalDate?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInactive = child.recordStatus.equals("INACTIVE", ignoreCase = true)
    val isMale = child.gender.name == "MALE"
    val initials = getInitials(child.name)
    val ageText = todayDate?.let { DateTimeUtils.calculateAgeText(child.dateOfBirth, it) } ?: "-"
    val genderText = if (isMale) "Laki-laki" else "Perempuan"

    val cardContainerColor = if (isInactive) OffWhite else MaterialTheme.colorScheme.surface

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = cardContainerColor,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (isInactive) Color(0xFFE5ECEB) else SoftMint),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isInactive) TextDisabled else DeepTeal,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = child.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isInactive) TextSecondary else MaterialTheme.colorScheme.onSurface,
                    )
                    if (isInactive) {
                        StatureBadge(text = "Nonaktif")
                    }
                }
                Text(
                    text = "$ageText • $genderText",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }

            Icon(
                painter = painterResource(R.drawable.ic_arrow_right),
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = TextSecondary,
            )
        }
    }
}

private fun getInitials(name: String): String {
    val parts = name.trim().split("\\s+".toRegex())
    return when {
        parts.isEmpty() -> ""
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}

@Preview(showBackground = true, showSystemUi = true, name = "Child List - Search No Results")
@Composable
private fun ChildListSearchNoResultsPreview() {
    StatureTheme {
        Scaffold(
            containerColor = OffWhite,
            topBar = {
                StatureTopAppBar(title = stringResource(R.string.child_list_title))
            },
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 16.dp),
            ) {
                StatureSearchBar(
                    query = "Zzz",
                    onQueryChange = {},
                    placeholder = stringResource(R.string.child_list_search_hint),
                    onClearClick = {},
                )
                Spacer(Modifier.height(16.dp))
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
            }
        }
    }
}


