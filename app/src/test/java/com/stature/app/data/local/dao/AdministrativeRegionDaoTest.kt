package com.stature.app.data.local.dao

import com.stature.app.data.local.dao.DaoFixtures.district
import com.stature.app.data.local.dao.DaoFixtures.province
import com.stature.app.data.local.dao.DaoFixtures.regency
import com.stature.app.data.local.dao.DaoFixtures.village
import com.stature.app.data.local.dao.DaoFixtures.village2
import com.stature.app.data.local.entity.RegionLevel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class AdministrativeRegionDaoTest : BaseDaoTest() {

    private val dao get() = db.administrativeRegionDao()

    // -------------------------------------------------------------------------
    // CRUD
    // -------------------------------------------------------------------------

    @Test
    fun upsertSingleRegionAndReadItBack() = runTest {
        dao.upsert(province)
        val result = dao.getByCode(province.regionCode)
        assertNotNull(result)
        assertEquals(province.regionName, result!!.regionName)
        assertEquals(RegionLevel.PROVINCE, result.regionLevel)
        assertNull(result.parentCode)
    }

    @Test
    fun upsertAllInsertsFullHierarchy() = runTest {
        dao.upsertAll(listOf(province, regency, district, village, village2))
        assertEquals(5, dao.count())
    }

    @Test
    fun getByCodeReturnsNullForMissingRegion() = runTest {
        assertNull(dao.getByCode("99.99"))
    }

    @Test
    fun getByLevelReturnsOnlyMatchingLevel() = runTest {
        dao.upsertAll(listOf(province, regency, district, village, village2))
        val villages = dao.getByLevel(RegionLevel.VILLAGE)
        assertEquals(2, villages.size)
        assertTrue(villages.all { it.regionLevel == RegionLevel.VILLAGE })
    }

    @Test
    fun getByLevelReturnsEmptyWhenNoMatch() = runTest {
        dao.upsert(province)
        assertTrue(dao.getByLevel(RegionLevel.VILLAGE).isEmpty())
    }

    @Test
    fun getChildrenReturnsDirectChildrenOnly() = runTest {
        dao.upsertAll(listOf(province, regency, district, village, village2))
        val children = dao.getChildren(district.regionCode)
        assertEquals(2, children.size)
        assertTrue(children.all { it.parentCode == district.regionCode })
    }

    // -------------------------------------------------------------------------
    // FK — self-referencing parent_code
    // -------------------------------------------------------------------------

    @Test(expected = android.database.sqlite.SQLiteConstraintException::class)
    fun insertChildRegionWithoutParentViolatesFK() = runTest {
        // regency references province which does not exist yet
        dao.upsert(regency)
    }

    @Test
    fun insertingParentBeforeChildSatisfiesFK() = runTest {
        dao.upsert(province)
        dao.upsert(regency)
        assertNotNull(dao.getByCode(regency.regionCode))
    }

    // -------------------------------------------------------------------------
    // Upsert — UPDATE path must not DELETE+INSERT (FK safety)
    // -------------------------------------------------------------------------

    @Test
    fun upsertExistingRegionUpdatesWithoutDeletingChildren() = runTest {
        dao.upsertAll(listOf(province, regency))
        // Update province name via upsert — must use UPDATE, not DELETE+INSERT
        dao.upsert(province.copy(regionName = "Aceh (Updated)"))
        // Child regency must still exist (FK RESTRICT would fire on DELETE)
        assertNotNull(dao.getByCode(regency.regionCode))
        assertEquals("Aceh (Updated)", dao.getByCode(province.regionCode)!!.regionName)
    }

    // -------------------------------------------------------------------------
    // Reactive Flow — observeByLevel
    // -------------------------------------------------------------------------

    @Test
    fun observeByLevelEmitsUpdatedListAfterUpsert() = runTest {
        dao.upsertAll(listOf(province, regency, district, village))

        val before = dao.observeByLevel(RegionLevel.VILLAGE).first()
        assertEquals(1, before.size)

        dao.upsert(village2)

        val after = dao.observeByLevel(RegionLevel.VILLAGE).first()
        assertEquals(2, after.size)
    }

    @Test
    fun observeVillagesUnderEmitsOnlyVillagesUnderDistrict() = runTest {
        dao.upsertAll(listOf(province, regency, district, village, village2))
        val result = dao.observeVillagesUnder(district.regionCode).first()
        assertEquals(2, result.size)
        assertTrue(result.all { it.parentCode == district.regionCode })
    }

    // -------------------------------------------------------------------------
    // count
    // -------------------------------------------------------------------------

    @Test
    fun countReturnsZeroOnEmptyTable() = runTest {
        assertEquals(0, dao.count())
    }

    @Test
    fun countMatchesInsertedRegions() = runTest {
        dao.upsertAll(listOf(province, regency, district, village))
        assertEquals(4, dao.count())
    }
}
