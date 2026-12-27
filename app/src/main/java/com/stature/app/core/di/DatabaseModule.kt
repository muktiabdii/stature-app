package com.stature.app.core.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

    /**
     * Migrasi v1 -> v2:
     * Menambahkan kolom `server_version` pada tabel `children` dan `pending_server_changes`
     * untuk mendukung Optimistic Concurrency Control (OCC).
     * Nilai default `NULL` mempertahankan kompatibilitas data lama tanpa merusak data pengguna.
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE children ADD COLUMN server_version INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE pending_server_changes ADD COLUMN server_version INTEGER DEFAULT NULL")
        }
    }

    /**
     * Migrasi v2 -> v3:
     * Menambahkan kolom `name` (nullable) pada tabel `local_user` untuk sapaan Nakes di Beranda.
     * Data lama dipertahankan; nama terisi saat Nakes login berikutnya.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE local_user ADD COLUMN name TEXT DEFAULT NULL")
        }
    }

    /**
     * Migrasi v3 -> v4:
     * Menambahkan kolom `email` (nullable) pada tabel `local_user` untuk ditampilkan di layar Akun.
     * Data lama dipertahankan; email terisi saat Nakes login berikutnya.
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE local_user ADD COLUMN email TEXT DEFAULT NULL")
        }
    }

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
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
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
