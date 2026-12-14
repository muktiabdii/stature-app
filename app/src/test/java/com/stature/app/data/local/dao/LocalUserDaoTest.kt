package com.stature.app.data.local.dao

import com.stature.app.data.local.dao.DaoFixtures.localUser
import com.stature.app.data.local.dao.DaoFixtures.village
import com.stature.app.data.local.dao.DaoFixtures.province
import com.stature.app.data.local.dao.DaoFixtures.regency
import com.stature.app.data.local.dao.DaoFixtures.district
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class LocalUserDaoTest : BaseDaoTest() {

    private val dao get() = db.localUserDao()

    /** Inserts the full region hierarchy required by the local_user FK. */
    private suspend fun insertRegionHierarchy() {
        val regionDao = db.administrativeRegionDao()
        regionDao.upsertAll(listOf(province, regency, district, village))
    }

    // -------------------------------------------------------------------------
    // CRUD
    // -------------------------------------------------------------------------

    @Test
    fun upsertAndReadLocalUser() = runTest {
        insertRegionHierarchy()
        dao.upsert(localUser)
        val result = dao.getActiveUser()
        assertNotNull(result)
        assertEquals(localUser.userId, result!!.userId)
        assertEquals(localUser.workRegionCode, result.workRegionCode)
        assertEquals(localUser.lastLoginAt, result.lastLoginAt)
    }

    @Test
    fun getActiveUserReturnsNullWhenEmpty() = runTest {
        assertNull(dao.getActiveUser())
    }

    @Test
    fun upsertOverwritesExistingUser() = runTest {
        insertRegionHierarchy()
        dao.upsert(localUser)
        // Upsert same userId with different lastLoginAt
        dao.upsert(localUser.copy(lastLoginAt = "2025-06-01T08:00:00Z"))
        assertEquals("2025-06-01T08:00:00Z", dao.getActiveUser()!!.lastLoginAt)
    }

    @Test
    fun updateLastLoginAt() = runTest {
        insertRegionHierarchy()
        dao.upsert(localUser)
        dao.updateLastLoginAt(localUser.userId, "2025-12-31T23:59:00Z")
        assertEquals("2025-12-31T23:59:00Z", dao.getActiveUser()!!.lastLoginAt)
    }

    @Test
    fun deleteAllRemovesUser() = runTest {
        insertRegionHierarchy()
        dao.upsert(localUser)
        dao.deleteAll()
        assertNull(dao.getActiveUser())
    }

    // -------------------------------------------------------------------------
    // FK — work_region_code must reference administrative_regions
    // -------------------------------------------------------------------------

    @Test(expected = android.database.sqlite.SQLiteConstraintException::class)
    fun insertUserWithNonExistentRegionViolatesFK() = runTest {
        // No region inserted — FK must reject this
        dao.upsert(localUser)
    }

    // -------------------------------------------------------------------------
    // Reactive Flow
    // -------------------------------------------------------------------------

    @Test
    fun observeActiveUserEmitsNullThenUserAfterInsert() = runTest {
        insertRegionHierarchy()

        // Before insert: should emit null
        val before = dao.observeActiveUser().first()
        assertNull(before)

        dao.upsert(localUser)

        // After insert: should emit the user
        val after = dao.observeActiveUser().first()
        assertNotNull(after)
        assertEquals(localUser.userId, after!!.userId)
    }

    @Test
    fun observeActiveUserEmitsUpdatedLoginAt() = runTest {
        insertRegionHierarchy()
        dao.upsert(localUser)
        dao.updateLastLoginAt(localUser.userId, "2025-06-15T12:00:00Z")
        val result = dao.observeActiveUser().first()
        assertEquals("2025-06-15T12:00:00Z", result!!.lastLoginAt)
    }
}
