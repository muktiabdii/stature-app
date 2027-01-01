package com.stature.app.core.ui.components.sync

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.stature.app.R
import com.stature.app.core.ui.theme.ErrorContainer
import com.stature.app.core.ui.theme.InfoContainer
import com.stature.app.core.ui.theme.OnErrorContainer
import com.stature.app.core.ui.theme.OnInfoContainer
import com.stature.app.core.ui.theme.OnSuccessContainer
import com.stature.app.core.ui.theme.OnWarningContainer
import com.stature.app.core.ui.theme.SuccessContainer
import com.stature.app.core.ui.theme.WarningContainer

/**
 * Peran warna semantik untuk representasi visual status sinkronisasi.
 * Dipisahkan dari Compose agar dapat diuji secara deterministik di unit test JVM.
 */
enum class SyncStatusTone {
    SUCCESS,
    INFO,
    WARNING,
    ERROR,
}

/**
 * Representasi visual terstandar untuk satu status sinkronisasi (label, peran warna, ikon).
 * Tidak memuat aturan bisnis kelayakan retry maupun validasi sesi.
 */
data class SyncStatusVisual(
    @param:StringRes val labelRes: Int,
    val tone: SyncStatusTone,
    @param:DrawableRes val iconRes: Int,
)

/**
 * Informasi notice kontekstual untuk status non-FAILED pada layar Detail/Hasil Skrining.
 */
data class SyncNoticeSpec(
    @param:StringRes val titleRes: Int,
    @param:StringRes val messageRes: Int,
    val tone: SyncStatusTone,
    @param:DrawableRes val iconRes: Int,
)

private const val STATUS_PENDING = "PENDING"
private const val STATUS_SYNCING = "SYNCING"
private const val STATUS_SYNCED = "SYNCED"
private const val STATUS_FAILED = "FAILED"
private const val STATUS_CONFLICT = "CONFLICT"

/**
 * Memetakan status sinkronisasi mentah ke representasi visual standar aplikasi Stature.
 *
 * - `CONFLICT` hanya valid untuk [SyncErrorEntityType.CHILD]; pada skrining diperlakukan sebagai unknown.
 * - `FAILED` dengan `CHILD_INACTIVE` pada skrining mempertahankan label & ikon penolakan khusus.
 * - Status tak dikenal/null tidak pernah dipetakan menjadi `PENDING`.
 */
fun resolveSyncStatusVisual(
    rawStatus: String?,
    entityType: SyncErrorEntityType = SyncErrorEntityType.SCREENING,
    lastSyncError: String? = null,
): SyncStatusVisual {
    return when (rawStatus?.trim()?.uppercase()) {
        STATUS_PENDING -> SyncStatusVisual(
            labelRes = R.string.sync_pill_pending,
            tone = SyncStatusTone.WARNING,
            iconRes = R.drawable.ic_clock,
        )

        STATUS_SYNCING -> SyncStatusVisual(
            labelRes = R.string.sync_pill_syncing,
            tone = SyncStatusTone.INFO,
            iconRes = R.drawable.ic_history_sync,
        )

        STATUS_SYNCED -> SyncStatusVisual(
            labelRes = R.string.sync_pill_synced,
            tone = SyncStatusTone.SUCCESS,
            iconRes = R.drawable.ic_cloud_done,
        )

        STATUS_FAILED -> {
            val isChildInactiveScreening = entityType == SyncErrorEntityType.SCREENING &&
                lastSyncError?.trim()?.equals(SYNC_ERROR_CHILD_INACTIVE, ignoreCase = true) == true
            if (isChildInactiveScreening) {
                SyncStatusVisual(
                    labelRes = R.string.sync_pill_rejected_child_inactive,
                    tone = SyncStatusTone.ERROR,
                    iconRes = R.drawable.ic_close_circle,
                )
            } else {
                SyncStatusVisual(
                    labelRes = R.string.sync_pill_failed,
                    tone = SyncStatusTone.ERROR,
                    iconRes = R.drawable.ic_error_circle,
                )
            }
        }

        STATUS_CONFLICT -> {
            if (entityType == SyncErrorEntityType.CHILD) {
                SyncStatusVisual(
                    labelRes = R.string.sync_pill_conflict,
                    tone = SyncStatusTone.WARNING,
                    iconRes = R.drawable.ic_warning_triangle,
                )
            } else {
                unknownStatusVisual()
            }
        }

        else -> unknownStatusVisual()
    }
}

private fun unknownStatusVisual(): SyncStatusVisual = SyncStatusVisual(
    labelRes = R.string.status_unknown,
    tone = SyncStatusTone.WARNING,
    iconRes = R.drawable.ic_clock,
)

/**
 * Menentukan notice kontekstual yang terpisah untuk status `PENDING` dan `SYNCING`
 * agar pesan pada layar detail tidak tertukar.
 */
fun resolveScreeningSyncNotice(rawStatus: String?): SyncNoticeSpec? {
    return when (rawStatus?.trim()?.uppercase()) {
        STATUS_PENDING -> SyncNoticeSpec(
            titleRes = R.string.sync_notice_pending_title,
            messageRes = R.string.sync_notice_pending_message,
            tone = SyncStatusTone.WARNING,
            iconRes = R.drawable.ic_clock,
        )

        STATUS_SYNCING -> SyncNoticeSpec(
            titleRes = R.string.sync_notice_syncing_title,
            messageRes = R.string.sync_notice_syncing_message,
            tone = SyncStatusTone.INFO,
            iconRes = R.drawable.ic_history_sync,
        )

        else -> null
    }
}

/**
 * Menentukan teks bantu status sinkronisasi pada metadata hasil skrining.
 *
 * - `SYNCED` hanya menyatakan penerimaan oleh server (bukan klaim e-PPGBM).
 * - `FAILED` tidak pernah menjanjikan retry otomatis.
 * - Status tak dikenal tidak dipetakan ke `PENDING`.
 */
@StringRes
fun resolveScreeningMetadataHelperRes(
    rawStatus: String?,
    lastSyncError: String? = null,
): Int {
    return when (rawStatus?.trim()?.uppercase()) {
        STATUS_SYNCED -> R.string.screening_detail_synced_note
        STATUS_SYNCING -> R.string.sync_notice_syncing_message
        STATUS_PENDING -> R.string.sync_notice_pending_message
        STATUS_FAILED -> {
            if (!lastSyncError.isNullOrBlank()) {
                resolveSyncErrorPresentation(SyncErrorEntityType.SCREENING, lastSyncError).messageRes
            } else {
                R.string.screening_result_failed_generic_note
            }
        }
        else -> R.string.status_unknown
    }
}

/**
 * Menentukan peran warna untuk agregasi `attentionCount` (`failedCount + conflictCount`).
 * Jika hanya terdapat `CONFLICT`, gunakan `WARNING`; jika terdapat `FAILED`, gunakan `ERROR`.
 */
fun resolveAttentionTone(failedCount: Int, conflictCount: Int): SyncStatusTone? = when {
    failedCount > 0 -> SyncStatusTone.ERROR
    conflictCount > 0 -> SyncStatusTone.WARNING
    else -> null
}

/**
 * Mengembalikan pasangan `(containerColor, contentColor)` dari token warna tema existing.
 */
@Composable
fun SyncStatusTone.toThemeColors(): Pair<Color, Color> = when (this) {
    SyncStatusTone.SUCCESS -> SuccessContainer to OnSuccessContainer
    SyncStatusTone.INFO -> InfoContainer to OnInfoContainer
    SyncStatusTone.WARNING -> WarningContainer to OnWarningContainer
    SyncStatusTone.ERROR -> ErrorContainer to OnErrorContainer
}
