package com.stature.app.core.ui.components.sync

import androidx.annotation.StringRes
import com.stature.app.R

const val SYNC_ERROR_RETRY_EXHAUSTED = "RETRY_EXHAUSTED"
const val SYNC_ERROR_CHILD_INACTIVE = "CHILD_INACTIVE"
private const val SYNC_ERROR_CHILD_NOT_FOUND = "CHILD_NOT_FOUND"
private const val SYNC_ERROR_WORK_REGION_NOT_FOUND = "WORK_REGION_NOT_FOUND"
private const val SYNC_ERROR_MANUAL_REGION_MISMATCH = "MANUAL_REGION_MISMATCH"
private const val SYNC_ERROR_VALIDATION_ERROR = "VALIDATION_ERROR"
private const val SYNC_ERROR_VALIDATION_FAILED = "VALIDATION_FAILED"
private const val SYNC_ERROR_IDEMPOTENCY_CONFLICT = "IDEMPOTENCY_CONFLICT"
private const val SYNC_ERROR_FORBIDDEN_REGION = "FORBIDDEN_REGION"
private const val SYNC_ERROR_QUEUE_ENQUEUE_FAILED = "QUEUE_ENQUEUE_FAILED"

/**
 * Jenis entitas lokal untuk pemetaan pesan error sinkronisasi ke UI.
 */
enum class SyncErrorEntityType {
    CHILD,
    SCREENING,
}

/**
 * Representasi pesan ramah pengguna dan hak aksi retry untuk item `FAILED`.
 *
 * Hanya `RETRY_EXHAUSTED` yang memiliki [canRetry] = `true`, sesuai kebijakan
 * `resetFailedForRetry` pada repositori lokal dan `docs/domain-rules.md` §6.
 */
data class SyncErrorPresentation(
    @param:StringRes val titleRes: Int,
    @param:StringRes val messageRes: Int,
    val canRetry: Boolean,
)

/**
 * Memetakan `lastSyncError` dan jenis entitas ke pesan pengguna dan aturan retry.
 */
fun resolveSyncErrorPresentation(
    entityType: SyncErrorEntityType,
    lastSyncError: String?,
): SyncErrorPresentation {
    val normalizedError = lastSyncError?.trim()?.uppercase()
    return when (normalizedError) {
        SYNC_ERROR_RETRY_EXHAUSTED -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_retryable_title,
            messageRes = R.string.sync_sheet_retryable_message,
            canRetry = true,
        )

        SYNC_ERROR_CHILD_INACTIVE -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = when (entityType) {
                SyncErrorEntityType.SCREENING -> R.string.sync_sheet_child_inactive_screening_message
                SyncErrorEntityType.CHILD -> R.string.sync_sheet_child_inactive_child_message
            },
            canRetry = false,
        )

        SYNC_ERROR_IDEMPOTENCY_CONFLICT -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_idempotency_conflict_message,
            canRetry = false,
        )

        SYNC_ERROR_FORBIDDEN_REGION -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_forbidden_region_message,
            canRetry = false,
        )

        SYNC_ERROR_CHILD_NOT_FOUND -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_child_not_found_message,
            canRetry = false,
        )

        SYNC_ERROR_WORK_REGION_NOT_FOUND,
        SYNC_ERROR_MANUAL_REGION_MISMATCH,
        -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_region_mismatch_message,
            canRetry = false,
        )

        SYNC_ERROR_VALIDATION_ERROR,
        SYNC_ERROR_VALIDATION_FAILED,
        -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_validation_error_message,
            canRetry = false,
        )

        SYNC_ERROR_QUEUE_ENQUEUE_FAILED -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_queue_enqueue_failed_title,
            messageRes = R.string.sync_sheet_queue_enqueue_failed_message,
            canRetry = false,
        )

        else -> SyncErrorPresentation(
            titleRes = R.string.sync_sheet_permanent_title,
            messageRes = R.string.sync_sheet_generic_rejected_message,
            canRetry = false,
        )
    }
}
