package com.stature.app.core.ui.components.skeleton

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.stature.app.core.ui.theme.DividerColor

/**
 * Skeleton untuk `HomeScreen` (sapaan, tombol utama, kartu sinkronisasi, dan 3 riwayat terakhir).
 */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.45f).height(28.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth(0.32f).height(14.dp))
        }

        Spacer(Modifier.height(4.dp))
        SkeletonBox(brush, Modifier.fillMaxWidth().height(52.dp), MaterialTheme.shapes.medium)

        Spacer(Modifier.height(8.dp))
        SkeletonCard(shape = MaterialTheme.shapes.large, verticalSpacing = 16.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SkeletonBox(brush, Modifier.size(40.dp), RoundedCornerShape(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.6f).height(16.dp))
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.45f).height(12.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonBox(brush, Modifier.fillMaxWidth(0.48f).height(38.dp), MaterialTheme.shapes.medium)
                SkeletonBox(brush, Modifier.fillMaxWidth(0.38f).height(14.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.38f).height(18.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth(0.28f).height(14.dp))
        }

        repeat(3) {
            RecentScreeningSkeletonCard(brush)
        }
    }
}

/**
 * Skeleton untuk `ChildListScreen` (search bar dan 5 kartu anak).
 */
@Composable
fun ChildListSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SkeletonBox(brush, Modifier.fillMaxWidth().height(56.dp), MaterialTheme.shapes.medium)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(5) {
                AvatarRowSkeletonCard(brush = brush, avatarSize = 44, showTrailingCircle = false)
            }
        }
    }
}

/**
 * Skeleton untuk `SelectChildScreen` (search bar, header daftar, dan 4 kartu radio anak).
 */
@Composable
fun SelectChildSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SkeletonBox(brush, Modifier.fillMaxWidth().height(56.dp), MaterialTheme.shapes.medium)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.36f).height(12.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth(0.26f).height(12.dp))
        }
        repeat(4) {
            AvatarRowSkeletonCard(brush = brush, avatarSize = 48, showTrailingCircle = true)
        }
    }
}

/**
 * Skeleton untuk `HistoryScreen` (header tanggal dan 4 kartu riwayat).
 */
@Composable
fun HistorySkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SkeletonBox(brush, Modifier.fillMaxWidth(0.25f).height(12.dp))
        repeat(4) {
            SkeletonCard(verticalSpacing = 10.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.5f).height(16.dp))
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.22f).height(12.dp))
                }
                SkeletonBox(brush, Modifier.fillMaxWidth(0.62f).height(13.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.28f).height(24.dp), CircleShape)
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.45f).height(24.dp), CircleShape)
                }
            }
        }
    }
}

/**
 * Skeleton untuk `ChildDetailScreen` (avatar tengah, kartu info, 2 tombol, dan riwayat).
 */
@Composable
fun ChildDetailSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SkeletonBox(brush, Modifier.size(72.dp), CircleShape)
        SkeletonBox(brush, Modifier.fillMaxWidth(0.48f).height(22.dp))
        SkeletonBox(brush, Modifier.fillMaxWidth(0.36f).height(14.dp))

        SkeletonCard(verticalSpacing = 12.dp) {
            repeat(3) { index ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.28f).height(12.dp))
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.65f).height(16.dp))
                }
                if (index < 2) HorizontalDivider(color = DividerColor)
            }
        }

        SkeletonBox(brush, Modifier.fillMaxWidth().height(52.dp), MaterialTheme.shapes.medium)
        SkeletonBox(brush, Modifier.fillMaxWidth().height(52.dp), MaterialTheme.shapes.medium)

        Spacer(Modifier.height(4.dp))
        SkeletonBox(
            brush,
            Modifier.align(Alignment.Start).fillMaxWidth(0.5f).height(18.dp),
        )
        repeat(2) {
            RecentScreeningSkeletonCard(brush)
        }
    }
}

/**
 * Skeleton untuk `ChildFormScreen` (field nama, tanggal lahir, jenis kelamin, alamat).
 */
@Composable
fun ChildFormSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(brush, Modifier.fillMaxWidth(0.3f).height(13.dp))
                SkeletonBox(brush, Modifier.fillMaxWidth().height(56.dp), MaterialTheme.shapes.small)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.32f).height(13.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(brush, Modifier.weight(1f).height(48.dp), MaterialTheme.shapes.small)
                SkeletonBox(brush, Modifier.weight(1f).height(48.dp), MaterialTheme.shapes.small)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.24f).height(13.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth().height(96.dp), MaterialTheme.shapes.small)
        }
    }
}

/**
 * Skeleton untuk `ProfileScreen` (header akun, kartu info wilayah, dan kartu menu).
 */
@Composable
fun ProfileSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(vertical = 4.dp),
        ) {
            SkeletonBox(brush, Modifier.size(64.dp), CircleShape)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(brush, Modifier.fillMaxWidth(0.55f).height(20.dp))
                SkeletonBox(brush, Modifier.fillMaxWidth(0.68f).height(14.dp))
            }
        }

        SkeletonCard(shape = MaterialTheme.shapes.large, verticalSpacing = 14.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonBox(brush, Modifier.fillMaxWidth(0.28f).height(12.dp))
                SkeletonBox(brush, Modifier.fillMaxWidth(0.85f).height(16.dp))
            }
            HorizontalDivider(color = DividerColor)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonBox(brush, Modifier.fillMaxWidth(0.36f).height(12.dp))
                SkeletonBox(brush, Modifier.fillMaxWidth(0.58f).height(16.dp))
            }
        }

        SkeletonCard(shape = MaterialTheme.shapes.large, verticalSpacing = 14.dp) {
            repeat(2) { index ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SkeletonBox(brush, Modifier.size(40.dp), RoundedCornerShape(10.dp))
                    SkeletonBox(brush, Modifier.weight(1f).height(16.dp))
                    SkeletonBox(brush, Modifier.size(18.dp), CircleShape)
                }
                if (index == 0) HorizontalDivider(color = DividerColor)
            }
        }
    }
}

/**
 * Skeleton untuk `ScreeningFormScreen` (chip anak, usia, jenis kelamin, tinggi, lokasi).
 */
@Composable
fun ScreeningFormSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SkeletonBox(brush, Modifier.fillMaxWidth().height(52.dp), MaterialTheme.shapes.medium)
        SkeletonCard(verticalSpacing = 12.dp) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.35f).height(14.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth().height(56.dp), MaterialTheme.shapes.small)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.32f).height(13.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(brush, Modifier.weight(1f).height(48.dp), MaterialTheme.shapes.small)
                SkeletonBox(brush, Modifier.weight(1f).height(48.dp), MaterialTheme.shapes.small)
            }
        }
        SkeletonCard(verticalSpacing = 12.dp) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.42f).height(14.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth().height(64.dp), MaterialTheme.shapes.small)
        }
        SkeletonCard(verticalSpacing = 10.dp) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.36f).height(14.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth(0.75f).height(13.dp))
        }
    }
}

/**
 * Skeleton untuk `ScreeningResultScreen` (chip anak, kartu hasil, disclaimer, metadata).
 */
@Composable
fun ScreeningResultSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SkeletonBox(brush, Modifier.fillMaxWidth().height(48.dp), MaterialTheme.shapes.medium)
        SkeletonCard(shape = MaterialTheme.shapes.large, contentPadding = 20.dp, verticalSpacing = 12.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(brush, Modifier.size(36.dp), CircleShape)
                SkeletonBox(brush, Modifier.fillMaxWidth(0.34f).height(12.dp))
            }
            SkeletonBox(brush, Modifier.fillMaxWidth(0.45f).height(30.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth(0.85f).height(14.dp))
        }
        SkeletonBox(brush, Modifier.fillMaxWidth().height(68.dp), MaterialTheme.shapes.medium)
        SkeletonCard(verticalSpacing = 14.dp) {
            repeat(2) { index ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.28f).height(14.dp))
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.42f).height(14.dp))
                }
                if (index == 0) HorizontalDivider(color = DividerColor)
            }
        }
    }
}

/**
 * Skeleton untuk `ScreeningDetailScreen` (kartu hasil, kartu 7 baris detail, dan notice).
 */
@Composable
fun ScreeningDetailSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SkeletonCard(verticalSpacing = 0.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.48f).height(12.dp))
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.55f).height(24.dp))
                }
                SkeletonBox(brush, Modifier.size(48.dp), CircleShape)
            }
        }
        SkeletonCard(verticalSpacing = 12.dp) {
            repeat(7) { index ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.32f).height(14.dp))
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.38f).height(14.dp))
                }
                if (index < 6) HorizontalDivider(color = DividerColor)
            }
        }
        SkeletonBox(brush, Modifier.fillMaxWidth().height(64.dp), MaterialTheme.shapes.small)
    }
}

/**
 * Skeleton untuk `SyncScreen` (kartu ringkasan 4 counter + tombol, header, dan 2 item antrean).
 */
@Composable
fun SyncSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SkeletonCard(shape = MaterialTheme.shapes.large, verticalSpacing = 16.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(4) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SkeletonBox(brush, Modifier.size(40.dp), CircleShape)
                        SkeletonBox(brush, Modifier.size(width = 24.dp, height = 22.dp))
                        SkeletonBox(brush, Modifier.fillMaxWidth(0.7f).height(12.dp))
                    }
                }
            }
            SkeletonBox(brush, Modifier.fillMaxWidth().height(52.dp), MaterialTheme.shapes.medium)
        }

        SkeletonBox(
            brush,
            Modifier.padding(top = 8.dp).fillMaxWidth(0.36f).height(14.dp),
        )
        repeat(2) {
            SkeletonCard(shape = MaterialTheme.shapes.large, verticalSpacing = 0.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SkeletonBox(brush, Modifier.size(44.dp), CircleShape)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkeletonBox(brush, Modifier.fillMaxWidth(0.68f).height(16.dp))
                        SkeletonBox(brush, Modifier.fillMaxWidth(0.45f).height(13.dp))
                        SkeletonBox(brush, Modifier.fillMaxWidth(0.42f).height(22.dp), CircleShape)
                    }
                }
            }
        }
    }
}

/**
 * Skeleton untuk `ConflictResolutionScreen` (kartu identitas, kartu perbedaan, dan data sama).
 */
@Composable
fun ConflictResolutionSkeleton(modifier: Modifier = Modifier) {
    val brush = rememberSkeletonBrush()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SkeletonCard(shape = MaterialTheme.shapes.large, verticalSpacing = 10.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SkeletonBox(brush, Modifier.size(44.dp), CircleShape)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.55f).height(16.dp))
                    SkeletonBox(brush, Modifier.fillMaxWidth(0.34f).height(22.dp), CircleShape)
                }
            }
            SkeletonBox(brush, Modifier.fillMaxWidth(0.92f).height(14.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth(0.68f).height(14.dp))
        }

        SkeletonBox(
            brush,
            Modifier.padding(top = 8.dp).fillMaxWidth(0.44f).height(16.dp),
        )
        repeat(2) {
            SkeletonCard(verticalSpacing = 12.dp) {
                SkeletonBox(brush, Modifier.fillMaxWidth(0.32f).height(14.dp))
                SkeletonBox(brush, Modifier.fillMaxWidth().height(54.dp), MaterialTheme.shapes.small)
                SkeletonBox(brush, Modifier.fillMaxWidth().height(54.dp), MaterialTheme.shapes.small)
            }
        }
    }
}

@Composable
private fun AvatarRowSkeletonCard(
    brush: Brush,
    avatarSize: Int,
    showTrailingCircle: Boolean,
) {
    SkeletonCard(verticalSpacing = 0.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SkeletonBox(brush, Modifier.size(avatarSize.dp), CircleShape)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(brush, Modifier.fillMaxWidth(0.5f).height(16.dp))
                SkeletonBox(brush, Modifier.fillMaxWidth(0.35f).height(12.dp))
            }
            if (showTrailingCircle) {
                SkeletonBox(brush, Modifier.size(24.dp), CircleShape)
            }
        }
    }
}

@Composable
private fun RecentScreeningSkeletonCard(brush: Brush) {
    SkeletonCard(verticalSpacing = 0.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.46f).height(16.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth(0.42f).height(24.dp), CircleShape)
        }
        Spacer(Modifier.height(6.dp))
        SkeletonBox(brush, Modifier.fillMaxWidth(0.62f).height(13.dp))
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = DividerColor)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SkeletonBox(brush, Modifier.fillMaxWidth(0.3f).height(12.dp))
            SkeletonBox(brush, Modifier.fillMaxWidth(0.38f).height(12.dp))
        }
    }
}
