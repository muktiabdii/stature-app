package com.stature.app.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.stature.app.data.local.dao.AdministrativeRegionDao
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.dao.PendingServerChangeDao
import com.stature.app.data.local.dao.ScreeningDao
import com.stature.app.data.local.dao.SyncStateDao
import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.ChildEntity
import com.stature.app.data.local.entity.LocalUserEntity
import com.stature.app.data.local.entity.PendingServerChangeEntity
import com.stature.app.data.local.entity.ScreeningEntity
import com.stature.app.data.local.entity.SyncStateEntity

/**
 * Room database utama aplikasi Stature.
 *
 * Versi saat ini: 1 (Fase 3.3 — DAO dan database integration).
 *
 * Jangan gunakan migrasi destruktif (fallbackToDestructiveMigration).
 * Setiap perubahan skema wajib disertai Migration eksplisit dan kenaikan versi.
 *
 * FK enforcement diaktifkan melalui [ForeignKeyCallback] di [DatabaseModule].
 * SQLite menonaktifkan FK secara default; callback diperlukan pada setiap koneksi baru.
 */
@Database(
    entities = [
        AdministrativeRegionEntity::class,
        LocalUserEntity::class,
        ChildEntity::class,
        ScreeningEntity::class,
        SyncStateEntity::class,
        PendingServerChangeEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(RoomTypeConverters::class)
abstract class StatureDatabase : RoomDatabase() {

    abstract fun administrativeRegionDao(): AdministrativeRegionDao
    abstract fun localUserDao(): LocalUserDao
    abstract fun childDao(): ChildDao
    abstract fun screeningDao(): ScreeningDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun pendingServerChangeDao(): PendingServerChangeDao
}
