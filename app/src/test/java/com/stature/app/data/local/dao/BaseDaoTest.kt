package com.stature.app.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stature.app.data.local.database.StatureDatabase
import org.junit.After
import org.junit.Before
import org.robolectric.annotation.Config

/**
 * Base class for DAO tests using an in-memory Room database.
 *
 * Uses Robolectric so tests run on the JVM without a device or emulator.
 * Foreign keys are enforced via [ForeignKeyCallback] registered in the database builder.
 */
@Config(sdk = [28])
abstract class BaseDaoTest {

    protected lateinit var db: StatureDatabase

    @Before
    fun openDb() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            StatureDatabase::class.java,
        )
            .addCallback(com.stature.app.data.local.database.ForeignKeyCallback())
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDb() {
        db.close()
    }
}
