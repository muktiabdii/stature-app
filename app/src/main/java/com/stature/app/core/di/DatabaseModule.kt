package com.stature.app.core.di

import android.content.Context
import androidx.room.Room
import com.stature.app.data.local.dao.AdministrativeRegionDao
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.dao.PendingServerChangeDao
import com.stature.app.data.local.dao.ScreeningDao
import com.stature.app.data.local.dao.SyncStateDao
import com.stature.app.data.local.database.ForeignKeyCallback
import com.stature.app.data.local.database.StatureDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module untuk Room database.
 *
 * [StatureDatabase] disediakan sebagai Singleton karena Room mengelola
 * connection pool-nya sendiri. DAO diturunkan langsung dari instance database
 * dan tidak perlu scope terpisah.
 *
 * Jangan gunakan fallbackToDestructiveMigration. Setiap perubahan skema
 * wajib disertai Migration eksplisit (docs/architecture.md §11).
 *
 * [ForeignKeyCallback] mengaktifkan `PRAGMA foreign_keys = ON` pada setiap
 * koneksi baru. SQLite menonaktifkan FK secara default.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideStatureDatabase(
        @ApplicationContext context: Context,
    ): StatureDatabase =
        Room.databaseBuilder(
            context,
            StatureDatabase::class.java,
            "stature.db",
        )
            .addCallback(ForeignKeyCallback())
            .build()

    @Provides
    fun provideAdministrativeRegionDao(db: StatureDatabase): AdministrativeRegionDao =
        db.administrativeRegionDao()

    @Provides
    fun provideLocalUserDao(db: StatureDatabase): LocalUserDao =
        db.localUserDao()

    @Provides
    fun provideChildDao(db: StatureDatabase): ChildDao =
        db.childDao()

    @Provides
    fun provideScreeningDao(db: StatureDatabase): ScreeningDao =
        db.screeningDao()

    @Provides
    fun provideSyncStateDao(db: StatureDatabase): SyncStateDao =
        db.syncStateDao()

    @Provides
    fun providePendingServerChangeDao(db: StatureDatabase): PendingServerChangeDao =
        db.pendingServerChangeDao()
}
