package com.stature.app.feature.child.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.badge.StatureBadge
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.components.search.StatureSearchBar
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.domain.model.Child

/**
 * Layar Daftar Profil Anak (Child List Screen).
 * Mendukung variasi state: normal, searching, no search result, empty state, dan loading.
 * Menggunakan aset ilustrasi Stature (ic_ilustrasi_laporan_anak).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildListScreen(
    onAddChildClick: () -> Unit,
    onChildClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ChildListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.child_list_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddChildClick,
                containerColor = DeepTeal,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_badge),
                    contentDescription = stringResource(R.string.child_list_add_button),
                )
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
        ) {
            StatureSearchBar(
                query = uiState.searchQuery,
                onQueryChange = viewModel::onSearchQueryChanged,
                placeholder = stringResource(R.string.child_list_search_hint),
                onClearClick = { viewModel.onSearchQueryChanged("") },
            )
            Spacer(Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilterChip(
                    selected = uiState.statusFilter == ChildStatusFilter.ALL,
                    onClick = { viewModel.onStatusFilterChanged(ChildStatusFilter.ALL) },
                    label = { Text(stringResource(R.string.child_list_filter_all)) },
                )
                FilterChip(
                    selected = uiState.statusFilter == ChildStatusFilter.ACTIVE,
                    onClick = { viewModel.onStatusFilterChanged(ChildStatusFilter.ACTIVE) },
                    label = { Text(stringResource(R.string.child_list_filter_active)) },
                )
                FilterChip(
                    selected = uiState.statusFilter == ChildStatusFilter.INACTIVE,
                    onClick = { viewModel.onStatusFilterChanged(ChildStatusFilter.INACTIVE) },
                    label = { Text(stringResource(R.string.child_list_filter_inactive)) },
                )
            }
            Spacer(Modifier.height(16.dp))

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = DeepTeal)
                    }
                }
                uiState.children.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (uiState.searchQuery.isNotBlank()) {
                            StatureEmptyState(
                                title = stringResource(R.string.child_list_search_empty_title),
                                description = stringResource(R.string.child_list_search_empty_desc),
                                illustrationRes = R.drawable.ic_ilustrasi_laporan_anak,
                            )
                        } else {
                            StatureEmptyState(
                                title = stringResource(R.string.child_list_empty_title),
                                description = stringResource(R.string.child_list_empty_desc),
                                illustrationRes = R.drawable.ic_ilustrasi_laporan_anak,
                                actionButtonText = stringResource(R.string.child_list_add_button),
                                onActionClick = onAddChildClick,
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(uiState.children, key = { it.childId }) { child ->
                            ChildListItemCard(
                                child = child,
                                onClick = { onChildClick(child.childId) },
                            )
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInactive = child.recordStatus.equals("INACTIVE", ignoreCase = true)
    val isMale = child.gender.name == "MALE"

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(if (isMale) R.drawable.ic_boy else R.drawable.ic_girl),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = TextSecondary,
                    )
                    Text(
                        text = child.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (isInactive) {
                    StatureBadge(text = "Nonaktif")
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_date),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = TextSecondary,
                )
                Text(
                    text = "Lahir: ${child.dateOfBirth}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Text(
                    text = if (isMale) "Laki-laki" else "Perempuan",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = child.address,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
            )
        }
    }
}
