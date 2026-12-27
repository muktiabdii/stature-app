package com.stature.app.feature.profile.privacy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stature.app.BuildConfig
import com.stature.app.R
import com.stature.app.core.ui.components.topbar.StatureTopAppBar
import com.stature.app.core.ui.theme.DividerColor
import com.stature.app.core.ui.theme.OffWhite
import com.stature.app.core.ui.theme.StatureTheme
import com.stature.app.core.ui.theme.SurfaceWhite

/**
 * Layar **Privasi dan Data** (`PrivacyScreen`).
 *
 * Menjelaskan dengan bahasa yang sederhana bagi tenaga kesehatan mengenai data apa saja
 * yang dicatat aplikasi dan bagaimana data tersebut diproses.
 */
@Composable
fun PrivacyScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expandedSectionKey by rememberSaveable { mutableStateOf<String?>("child") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = OffWhite,
        topBar = {
            StatureTopAppBar(
                title = stringResource(R.string.privacy_info_title),
                onBackClick = onBackClick,
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrivacySummaryCard()

            PrivacySectionHeader(title = stringResource(R.string.privacy_section_managed_data))

            PrivacyExpandableDataCard(
                iconRes = R.drawable.ic_nav_child,
                title = stringResource(R.string.privacy_data_child_title),
                description = stringResource(R.string.privacy_data_child_desc),
                items = listOf(
                    stringResource(R.string.privacy_data_child_item_1),
                    stringResource(R.string.privacy_data_child_item_2),
                    stringResource(R.string.privacy_data_child_item_3),
                    stringResource(R.string.privacy_data_child_item_4),
                    stringResource(R.string.privacy_data_child_item_5),
                ),
                expanded = expandedSectionKey == "child",
                onToggle = {
                    expandedSectionKey = if (expandedSectionKey == "child") null else "child"
                },
            )

            PrivacyExpandableDataCard(
                iconRes = R.drawable.ic_detail_clipboard,
                title = stringResource(R.string.privacy_data_screening_title),
                description = stringResource(R.string.privacy_data_screening_desc),
                items = listOf(
                    stringResource(R.string.privacy_data_screening_item_1),
                    stringResource(R.string.privacy_data_screening_item_2),
                    stringResource(R.string.privacy_data_screening_item_3),
                    stringResource(R.string.privacy_data_screening_item_4),
                ),
                expanded = expandedSectionKey == "screening",
                onToggle = {
                    expandedSectionKey = if (expandedSectionKey == "screening") null else "screening"
                },
            )

            PrivacyExpandableDataCard(
                iconRes = R.drawable.ic_nav_profile,
                title = stringResource(R.string.privacy_data_account_title),
                description = stringResource(R.string.privacy_data_account_desc),
                items = listOf(
                    stringResource(R.string.privacy_data_account_item_1),
                    stringResource(R.string.privacy_data_account_item_2),
                    stringResource(R.string.privacy_data_account_item_3),
                ),
                expanded = expandedSectionKey == "account",
                onToggle = {
                    expandedSectionKey = if (expandedSectionKey == "account") null else "account"
                },
            )

            PrivacySectionHeader(title = stringResource(R.string.privacy_section_processing))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = SurfaceWhite,
                border = BorderStroke(1.dp, DividerColor),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PrivacyInfoRow(
                        iconRes = R.drawable.ic_detail_shield,
                        title = stringResource(R.string.privacy_process_ai_title),
                        description = stringResource(R.string.privacy_process_ai_desc),
                    )
                    HorizontalDivider(
                        color = DividerColor,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    PrivacyInfoRow(
                        iconRes = R.drawable.ic_detail_offline,
                        title = stringResource(R.string.privacy_process_local_title),
                        description = stringResource(R.string.privacy_process_local_desc),
                    )
                    HorizontalDivider(
                        color = DividerColor,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    PrivacyInfoRow(
                        iconRes = R.drawable.ic_send_data,
                        title = stringResource(R.string.privacy_process_sync_title),
                        description = stringResource(R.string.privacy_process_sync_desc),
                    )
                }
            }

            PrivacyAppInfoFooter(versionName = BuildConfig.VERSION_NAME)
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun PrivacyScreenPreview() {
    StatureTheme {
        PrivacyScreen(onBackClick = {})
    }
}
