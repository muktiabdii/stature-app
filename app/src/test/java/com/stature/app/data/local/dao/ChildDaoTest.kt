package com.stature.app.data.local.dao

import com.stature.app.data.local.dao.DaoFixtures.childEntity
import com.stature.app.data.local.dao.DaoFixtures.district
import com.stature.app.data.local.dao.DaoFixtures.localUser
import com.stature.app.data.local.dao.DaoFixtures.province
import com.stature.app.data.local.dao.DaoFixtures.regency
import com.stature.app.data.local.dao.DaoFixtures.village
import com.stature.app.data.local.entity.GenderEntity
import com.stature.app.data.local.entity.RecordStatus
import com.stature.app.data.local.entity.SyncStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ChildDaoTest : BaseDaoTest() {

    private val dao get() = db.childDao()

    private suspend fun insertPrerequisites() {
        db.administrativeRegionDao().upsertAll(listOf(province, regency, district, village))
        db.localUserDao().upsert(localUser)
    }

    // -------------------------------------------------------------------------
    // CRUD
    // -------------------------------------------------------------------------

    @Test
    fun insertAndReadChild() = runTest {
        insertPrerequisites()
        dao.insert(childEntity())
        val result = dao.getById("child-001")
        assertNotNull(result)
        assertEquals("Anak Pertama", result!!.name)
        assertEquals(SyncStatus.PENDING, result.syncStatus)
        assertEquals(RecordStatus.ACTIVE, result.recordStatus)
    }

    @Test
    fun getByIdReturnsNullForMissingChild() = runTest {
        assertNull(dao.getById("not-exist"))
    }

    @Test
    fun updateChildModifiesExistingRow() = runTest {
        insertPrerequisites()
        dao.insert(childEntity())
        val existing = dao.getById("child-001")!!
        dao.update(existing.copy(name = "Nama Baru"))
        assertEquals("Nama Baru", dao.getById("child-001")!!.name)
    }

    @Test
    fun countReturnsCorrectTotal() = runTest {
        insertPrerequisites()
        assertEquals(0, dao.count())
        dao.insert(childEntity("child-001"))
        dao.insert(childEntity("child-002"))
        assertEquals(2, dao.count())
    }

    // -------------------------------------------------------------------------
    // FK — assigned_region_code must reference administrative_regions
    // -------------------------------------------------------------------------

    @Test(expected = android.database.sqlite.SQLiteConstraintException::class)
    fun insertChildWithNonExistentRegionViolatesFK() = runTest {
        // No region inserted — FK must reject
        dao.insert(childEntity())
    }

    // -------------------------------------------------------------------------
    // Upsert (pull path)
    // -------------------------------------------------------------------------

    @Test
    fun upsertInsertsNewChild() = runTest {
        insertPrerequisites()
        dao.upsert(childEntity())
        assertNotNull(dao.getById("child-001"))
    }

    @Test
    fun upsertUpdatesExistingChildWithoutDeleteInsert() = runTest {
        insertPrerequisites()
        dao.upsert(childEntity())
        // Simulate pull: server sends updated name
        dao.upsert(childEntity().copy(name = "Nama Dari Server", syncStatus = SyncStatus.SYNCED))
        val result = dao.getById("child-001")!!
        assertEquals("Nama Dari Server", result.name)
        assertEquals(SyncStatus.SYNCED, result.syncStatus)
    }

    // -------------------------------------------------------------------------
    // Sync status transitions
    // -------------------------------------------------------------------------

    @Test
    fun markSyncedSetsCorrectFields() = runTest {
        insertPrerequisites()
        dao.insert(childEntity(syncStatus = SyncStatus.SYNCING))
        dao.markSynced("child-001", SyncStatus.SYNCED, "2025-01-02T08:00:00Z", 1L)
        val result = dao.getById("child-001")!!
        assertEquals(SyncStatus.SYNCED, result.syncStatus)
        assertEquals("2025-01-02T08:00:00Z", result.syncedAt)
        assertNull(result.lastSyncError)
        assertNull(result.pendingChangeId)
    }

    @Test
    fun markSyncFailedIncrementesAttemptCount() = runTest {
        insertPrerequisites()
        dao.insert(childEntity(syncStatus = SyncStatus.SYNCING))
        dao.markSyncFailed("child-001", SyncStatus.FAILED, "CONFLICT")
        val result = dao.getById("child-001")!!
        assertEquals(SyncStatus.FAILED, result.syncStatus)
        assertEquals("CONFLICT", result.lastSyncError)
        assertEquals(1, result.syncAttemptCount)
    }

    @Test
    fun markSyncFailedAccumulatesAttempts() = runTest {
        insertPrerequisites()
        dao.insert(childEntity(syncStatus = SyncStatus.SYNCING))
        repeat(3) {
            dao.markSyncFailed("child-001", SyncStatus.FAILED, "NET_ERROR")
        }
        assertEquals(3, dao.getById("child-001")!!.syncAttemptCount)
    }

    @Test
    fun resetStuckSyncingResetsAllSyncingToPending() = runTest {
        insertPrerequisites()
        dao.insert(childEntity("child-001", syncStatus = SyncStatus.SYNCING))
        dao.insert(childEntity("child-002", syncStatus = SyncStatus.SYNCING))
        dao.insert(childEntity("child-003", syncStatus = SyncStatus.SYNCED))
        dao.resetStuckSyncing()
        assertEquals(SyncStatus.PENDING, dao.getById("child-001")!!.syncStatus)
        assertEquals(SyncStatus.PENDING, dao.getById("child-002")!!.syncStatus)
        // SYNCED child must not be touched
        assertEquals(SyncStatus.SYNCED, dao.getById("child-003")!!.syncStatus)
    }

    @Test
    fun resetFailedForRetryResetsSyncAttemptCount() = runTest {
        insertPrerequisites()
        dao.insert(childEntity(syncStatus = SyncStatus.SYNCING))
        dao.markSyncFailed("child-001", SyncStatus.FAILED, "RETRY_EXHAUSTED")
        dao.markSyncFailed("child-001", SyncStatus.FAILED, "RETRY_EXHAUSTED")
        dao.resetFailedForRetry("child-001")
        val result = dao.getById("child-001")!!
        assertEquals(SyncStatus.PENDING, result.syncStatus)
        assertEquals(0, result.syncAttemptCount)
        assertNull(result.lastSyncError)
    }

    @Test
    fun resetFailedForRetryDoesNotAffectSyncedChild() = runTest {
        insertPrerequisites()
        dao.insert(childEntity(syncStatus = SyncStatus.SYNCED, pendingChangeId = null))
        dao.markSynced("child-001", SyncStatus.SYNCED, "2025-01-01T10:00:00Z", 1L)
        // resetFailedForRetry only acts on FAILED — SYNCED must not change
        dao.resetFailedForRetry("child-001")
        assertEquals(SyncStatus.SYNCED, dao.getById("child-001")!!.syncStatus)
    }

    @Test
    fun getPendingSyncReturnsOnlyPendingUpToLimit() = runTest {
        insertPrerequisites()
        dao.insert(childEntity("child-001", syncStatus = SyncStatus.PENDING))
        dao.insert(childEntity("child-002", syncStatus = SyncStatus.PENDING))
        dao.insert(childEntity("child-003", syncStatus = SyncStatus.SYNCED))
        val pending = dao.getPendingSync(limit = 10)
        assertEquals(2, pending.size)
        assertTrue(pending.all { it.syncStatus == SyncStatus.PENDING })
    }

    @Test
    fun getPendingSyncRespectsLimit() = runTest {
        insertPrerequisites()
        for (i in 1..5) dao.insert(childEntity("child-00$i", syncStatus = SyncStatus.PENDING))
        assertEquals(3, dao.getPendingSync(limit = 3).size)
    }

    @Test
    fun getSyncingReturnsOnlySyncingChildren() = runTest {
        insertPrerequisites()
        dao.insert(childEntity("child-001", syncStatus = SyncStatus.SYNCING))
        dao.insert(childEntity("child-002", syncStatus = SyncStatus.PENDING))
        val syncing = dao.getSyncing()
        assertEquals(1, syncing.size)
        assertEquals("child-001", syncing.first().childId)
    }

    @Test
    fun updateRecordStatusChangesOnlyRecordStatus() = runTest {
        insertPrerequisites()
        dao.insert(childEntity())
        dao.updateRecordStatus("child-001", "INACTIVE")
        val result = dao.getById("child-001")!!
        assertEquals(RecordStatus.INACTIVE, result.recordStatus)
        // Other fields must be unchanged
        assertEquals("Anak Pertama", result.name)
        assertEquals(SyncStatus.PENDING, result.syncStatus)
    }

    // -------------------------------------------------------------------------
    // updateChildWithSync — @Transaction test
    // -------------------------------------------------------------------------

    @Test
    fun updateChildWithSyncSetsAllFieldsAtomically() = runTest {
        insertPrerequisites()
        dao.insert(childEntity())

        val found = dao.updateChildWithSync(
            childId = "child-001",
            name = "Nama Edit",
            dateOfBirth = "2023-07-01",
            gender = GenderEntity.FEMALE,
            address = "Jl. Edit No. 99",
            updatedByUserId = "user-001",
            updatedAt = "2025-02-01T08:00:00Z",
            pendingChangeId = "new-pci-999",
        )
        assertTrue(found)

        val result = dao.getById("child-001")!!
        assertEquals("Nama Edit", result.name)
        assertEquals("2023-07-01", result.dateOfBirth)
        assertEquals(GenderEntity.FEMALE, result.gender)
        assertEquals("Jl. Edit No. 99", result.address)
        assertEquals("user-001", result.updatedByUserId)
        assertEquals("2025-02-01T08:00:00Z", result.updatedAt)
        assertEquals(SyncStatus.PENDING, result.syncStatus)
        assertEquals("new-pci-999", result.pendingChangeId)
    }

    @Test
    fun updateChildWithSyncPreservesUntouchedFields() = runTest {
        insertPrerequisites()
        // Insert child with SYNCED status and a specific syncedAt
        val original = childEntity().copy(
            syncStatus = SyncStatus.SYNCED,
            syncedAt = "2025-01-01T12:00:00Z",
            syncAttemptCount = 2,
        )
        dao.insert(original)

        dao.updateChildWithSync(
            childId = "child-001",
            name = "Nama Edit",
            dateOfBirth = "2023-07-01",
            gender = GenderEntity.MALE,
            address = "Jl. Edit",
            updatedByUserId = "user-001",
            updatedAt = "2025-02-01T08:00:00Z",
            pendingChangeId = "new-pci-999",
        )

        val result = dao.getById("child-001")!!
        // syncStatus must be reset to PENDING by the transaction
        assertEquals(SyncStatus.PENDING, result.syncStatus)
        // Fields that must NOT be changed by editChild
        assertEquals(RecordStatus.ACTIVE, result.recordStatus)
        assertEquals("11.01.01.001", result.assignedRegionCode)
        assertEquals("user-001", result.createdByUserId)
        assertEquals("2025-01-01T09:00:00Z", result.createdAt)
        // syncAttemptCount: copy() keeps original value (2), not reset by updateChildWithSync
        assertEquals(2, result.syncAttemptCount)
    }

    @Test
    fun updateChildWithSyncReturnsFalseForMissingChild() = runTest {
        insertPrerequisites()
        val found = dao.updateChildWithSync(
            childId = "does-not-exist",
            name = "X",
            dateOfBirth = "2020-01-01",
            gender = GenderEntity.MALE,
            address = "X",
            updatedByUserId = "user-001",
            updatedAt = "2025-01-01T00:00:00Z",
            pendingChangeId = "pci-x",
        )
        assertFalse(found)
    }

    // -------------------------------------------------------------------------
    // Reactive Flow
    // -------------------------------------------------------------------------

    @Test
    fun observeActiveChildrenEmitsOnlyActiveChildren() = runTest {
        insertPrerequisites()
        dao.insert(childEntity("child-001", recordStatus = RecordStatus.ACTIVE))
        dao.insert(childEntity("child-002", recordStatus = RecordStatus.INACTIVE))
        val result = dao.observeActiveChildren().first()
        assertEquals(1, result.size)
        assertEquals("child-001", result.first().childId)
    }

    @Test
    fun observeByIdEmitsNullThenEntityAfterInsert() = runTest {
        insertPrerequisites()
        val before = dao.observeById("child-001").first()
        assertNull(before)
        dao.insert(childEntity())
        val after = dao.observeById("child-001").first()
        assertNotNull(after)
    }

    @Test
    fun observeActiveChildrenEmitsUpdatedListAfterStatusChange() = runTest {
        insertPrerequisites()
        dao.insert(childEntity("child-001", recordStatus = RecordStatus.ACTIVE))
        dao.insert(childEntity("child-002", recordStatus = RecordStatus.ACTIVE))

        val before = dao.observeActiveChildren().first()
        assertEquals(2, before.size)

        dao.updateRecordStatus("child-001", "INACTIVE")

        val after = dao.observeActiveChildren().first()
        assertEquals(1, after.size)
        assertEquals("child-002", after.first().childId)
    }
}
