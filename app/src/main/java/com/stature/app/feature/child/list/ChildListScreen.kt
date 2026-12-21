package com.stature.app.feature.child.list

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stature.app.R
import com.stature.app.core.ui.components.badge.StatureBadge
import com.stature.app.core.ui.components.empty.StatureEmptyState
import com.stature.app.core.ui.components.search.StatureSearchBar
import com.stature.app.core.ui.theme.Charcoal
import com.stature.app.core.ui.theme.DeepTeal
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.SoftMint
import com.stature.app.core.ui.theme.TextDisabled
import com.stature.app.core.ui.theme.TextSecondary
import com.stature.app.core.ui.theme.WarmOrange
import com.stature.app.domain.model.Child
import java.time.LocalDate
import java.time.Period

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
    viewModel: ChildListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isDataEmpty = !uiState.isLoading && uiState.children.isEmpty() && uiState.searchQuery.isBlank()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.child_list_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = OffWhite,
                    scrolledContainerColor = OffWhite,
                ),
            )
        },
        floatingActionButton = {
            if (!isDataEmpty && !uiState.isLoading) {
                ExtendedFloatingActionButton(
                    onClick = onAddChildClick,
                    containerColor = WarmOrange,
                    contentColor = Charcoal,
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_plus),
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = Charcoal,
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.child_list_add_button),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Charcoal,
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
            when {
                uiState.isLoading -> {
                    ChildListLoadingSkeleton()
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
                            actionButtonText = stringResource(R.string.child_list_add_button),
                            actionIconRes = R.drawable.ic_plus,
                            onActionClick = onAddChildClick,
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
                                    .fillMaxSize()
                                    .padding(top = 48.dp),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Text(
                                    text = "Tidak ada anak bernama itu.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextDisabled,
                                )
                            }
                        } else {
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
    }
}

@Composable
private fun ChildListLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(Color(0xFFE5ECEB)),
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(4) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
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
                                .background(Color(0xFFE5ECEB)),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.5f)
                                    .height(16.dp)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(Color(0xFFE5ECEB)),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.35f)
                                    .height(12.dp)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(Color(0xFFE5ECEB)),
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
    val initials = getInitials(child.name)
    val ageText = calculateAgeText(child.dateOfBirth)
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

private fun calculateAgeText(dobString: String): String {
    return try {
        val dob = LocalDate.parse(dobString)
        val today = LocalDate.now()
        val period = Period.between(dob, today)
        val years = period.years
        val months = period.months
        when {
            years > 0 && months > 0 -> "$years tahun $months bulan"
            years > 0 -> "$years tahun"
            months > 0 -> "$months bulan"
            else -> "0 bulan"
        }
    } catch (_: Exception) {
        "-"
    }
}
