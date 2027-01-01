package com.stature.app.sync

import com.stature.app.R
import com.stature.app.core.ui.components.sync.SYNC_ERROR_CHILD_INACTIVE
import com.stature.app.core.ui.components.sync.SYNC_ERROR_RETRY_EXHAUSTED
import com.stature.app.core.ui.components.sync.SyncErrorEntityType
import com.stature.app.core.ui.components.sync.SyncStatusTone
import com.stature.app.core.ui.components.sync.resolveAttentionTone
import com.stature.app.core.ui.components.sync.resolveScreeningMetadataHelperRes
import com.stature.app.core.ui.components.sync.resolveScreeningSyncNotice
import com.stature.app.core.ui.components.sync.resolveSyncErrorPresentation
import com.stature.app.core.ui.components.sync.resolveSyncStatusVisual
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated unit test deterministik untuk TC-7.1B-12:
 * - Mapping visual status sinkronisasi (`resolveSyncStatusVisual`)
 * - Mapping alasan kegagalan dan kelayakan retry (`resolveSyncErrorPresentation`)
 * - Konsistensi notice `PENDING` vs `SYNCING` dan helper text metadata
 * - Warna agregasi `conflict-only` vs `failed + conflict`
 */
class SyncStatusPresentationTest {

    @Test
    fun `resolveSyncStatusVisual maps all standard statuses consistently`() {
        val pending = resolveSyncStatusVisual("pending")
        assertEquals(R.string.sync_pill_pending, pending.labelRes)
        assertEquals(SyncStatusTone.WARNING, pending.tone)
        assertEquals(R.drawable.ic_clock, pending.iconRes)

        val syncing = resolveSyncStatusVisual("SYNCING")
        assertEquals(R.string.sync_pill_syncing, syncing.labelRes)
        assertEquals(SyncStatusTone.INFO, syncing.tone)
        assertEquals(R.drawable.ic_history_sync, syncing.iconRes)

        val synced = resolveSyncStatusVisual("SYNCED")
        assertEquals(R.string.sync_pill_synced, synced.labelRes)
        assertEquals(SyncStatusTone.SUCCESS, synced.tone)
        assertEquals(R.drawable.ic_cloud_done, synced.iconRes)

        val failed = resolveSyncStatusVisual("FAILED")
        assertEquals(R.string.sync_pill_failed, failed.labelRes)
        assertEquals(SyncStatusTone.ERROR, failed.tone)
        assertEquals(R.drawable.ic_error_circle, failed.iconRes)

        val conflictChild = resolveSyncStatusVisual("CONFLICT", SyncErrorEntityType.CHILD)
        assertEquals(R.string.sync_pill_conflict, conflictChild.labelRes)
        assertEquals(SyncStatusTone.WARNING, conflictChild.tone)
        assertEquals(R.drawable.ic_warning_triangle, conflictChild.iconRes)
    }

    @Test
    fun `resolveSyncStatusVisual distinguishes entity context and CHILD_INACTIVE`() {
        val inactiveScreening = resolveSyncStatusVisual(
            rawStatus = "FAILED",
            entityType = SyncErrorEntityType.SCREENING,
            lastSyncError = SYNC_ERROR_CHILD_INACTIVE,
        )
        assertEquals(R.string.sync_pill_rejected_child_inactive, inactiveScreening.labelRes)
        assertEquals(SyncStatusTone.ERROR, inactiveScreening.tone)
        assertEquals(R.drawable.ic_close_circle, inactiveScreening.iconRes)

        // Child FAILED keeps standard FAILED pill/icon
        val inactiveChild = resolveSyncStatusVisual(
            rawStatus = "FAILED",
            entityType = SyncErrorEntityType.CHILD,
            lastSyncError = SYNC_ERROR_CHILD_INACTIVE,
        )
        assertEquals(R.string.sync_pill_failed, inactiveChild.labelRes)
        assertEquals(R.drawable.ic_error_circle, inactiveChild.iconRes)

        // CONFLICT is only valid for Child, never mapped as normal Screening status or PENDING
        val conflictScreening = resolveSyncStatusVisual("CONFLICT", SyncErrorEntityType.SCREENING)
        assertEquals(R.string.status_unknown, conflictScreening.labelRes)
        assertNotEquals(R.string.sync_pill_pending, conflictScreening.labelRes)
    }

    @Test
    fun `resolveSyncStatusVisual maps unknown blank and null explicitly without defaulting to PENDING`() {
        listOf(null, "", "   ", "PARTIAL", "ACCEPTED").forEach { raw ->
            val visual = resolveSyncStatusVisual(raw)
            assertEquals(R.string.status_unknown, visual.labelRes)
            assertEquals(SyncStatusTone.WARNING, visual.tone)
            assertNotEquals(R.string.sync_pill_pending, visual.labelRes)
        }
    }

    @Test
    fun `resolveSyncErrorPresentation allows retry only for RETRY_EXHAUSTED`() {
        val retryable = resolveSyncErrorPresentation(SyncErrorEntityType.SCREENING, SYNC_ERROR_RETRY_EXHAUSTED)
        assertEquals(R.string.sync_sheet_retryable_title, retryable.titleRes)
        assertEquals(R.string.sync_sheet_retryable_message, retryable.messageRes)
        assertTrue(retryable.canRetry)

        val childInactiveScreening = resolveSyncErrorPresentation(SyncErrorEntityType.SCREENING, SYNC_ERROR_CHILD_INACTIVE)
        assertEquals(R.string.sync_sheet_child_inactive_screening_message, childInactiveScreening.messageRes)
        assertFalse(childInactiveScreening.canRetry)

        val childInactiveChild = resolveSyncErrorPresentation(SyncErrorEntityType.CHILD, SYNC_ERROR_CHILD_INACTIVE)
        assertEquals(R.string.sync_sheet_child_inactive_child_message, childInactiveChild.messageRes)
        assertFalse(childInactiveChild.canRetry)

        val expectedNonRetryable = mapOf(
            "IDEMPOTENCY_CONFLICT" to R.string.sync_sheet_idempotency_conflict_message,
            "FORBIDDEN_REGION" to R.string.sync_sheet_forbidden_region_message,
            "CHILD_NOT_FOUND" to R.string.sync_sheet_child_not_found_message,
            "WORK_REGION_NOT_FOUND" to R.string.sync_sheet_region_mismatch_message,
            "MANUAL_REGION_MISMATCH" to R.string.sync_sheet_region_mismatch_message,
            "VALIDATION_ERROR" to R.string.sync_sheet_validation_error_message,
            "VALIDATION_FAILED" to R.string.sync_sheet_validation_error_message,
            "QUEUE_ENQUEUE_FAILED" to R.string.sync_sheet_queue_enqueue_failed_message,
            "UNKNOWN_ERROR_CODE" to R.string.sync_sheet_generic_rejected_message,
        )

        expectedNonRetryable.forEach { (code, expectedMessageRes) ->
            val presentation = resolveSyncErrorPresentation(SyncErrorEntityType.SCREENING, code)
            assertEquals("Unexpected message for $code", expectedMessageRes, presentation.messageRes)
            assertFalse("Code $code must not be retryable", presentation.canRetry)
        }

        val queueEnqueueFailed = resolveSyncErrorPresentation(SyncErrorEntityType.SCREENING, "QUEUE_ENQUEUE_FAILED")
        assertEquals(R.string.sync_sheet_queue_enqueue_failed_title, queueEnqueueFailed.titleRes)

        val nullError = resolveSyncErrorPresentation(SyncErrorEntityType.SCREENING, null)
        assertEquals(R.string.sync_sheet_generic_rejected_message, nullError.messageRes)
        assertFalse(nullError.canRetry)
    }

    @Test
    fun `screening notices and metadata helper texts stay distinct and accurate`() {
        val pendingNotice = resolveScreeningSyncNotice("PENDING")
        val syncingNotice = resolveScreeningSyncNotice("SYNCING")
        assertNotNull(pendingNotice)
        assertNotNull(syncingNotice)
        assertEquals(R.string.sync_notice_pending_title, pendingNotice!!.titleRes)
        assertEquals(R.string.sync_notice_syncing_title, syncingNotice!!.titleRes)
        assertNotEquals(pendingNotice.titleRes, syncingNotice.titleRes)
        assertNotEquals(pendingNotice.messageRes, syncingNotice.messageRes)
        assertNotEquals(pendingNotice.tone, syncingNotice.tone)
        assertNotEquals(pendingNotice.iconRes, syncingNotice.iconRes)
        assertNull(resolveScreeningSyncNotice("SYNCED"))
        assertNull(resolveScreeningSyncNotice("FAILED"))

        assertEquals(R.string.screening_detail_synced_note, resolveScreeningMetadataHelperRes("SYNCED"))
        assertEquals(R.string.sync_notice_pending_message, resolveScreeningMetadataHelperRes("PENDING"))
        assertEquals(R.string.sync_notice_syncing_message, resolveScreeningMetadataHelperRes("SYNCING"))
        assertEquals(R.string.screening_result_failed_generic_note, resolveScreeningMetadataHelperRes("FAILED", null))
        assertEquals(
            R.string.sync_sheet_child_inactive_screening_message,
            resolveScreeningMetadataHelperRes("FAILED", SYNC_ERROR_CHILD_INACTIVE),
        )
        assertEquals(R.string.status_unknown, resolveScreeningMetadataHelperRes("SOMETHING_ELSE"))
        assertNotEquals(R.string.sync_notice_pending_message, resolveScreeningMetadataHelperRes(null))
    }

    @Test
    fun `resolveAttentionTone uses warning for conflict-only and error when failed exists`() {
        assertNull(resolveAttentionTone(failedCount = 0, conflictCount = 0))
        assertEquals(SyncStatusTone.WARNING, resolveAttentionTone(failedCount = 0, conflictCount = 2))
        assertEquals(SyncStatusTone.ERROR, resolveAttentionTone(failedCount = 1, conflictCount = 0))
        assertEquals(SyncStatusTone.ERROR, resolveAttentionTone(failedCount = 1, conflictCount = 3))
    }
}
