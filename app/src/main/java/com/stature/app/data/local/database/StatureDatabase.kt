package com.stature.app.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.ChildEntity
import com.stature.app.data.local.entity.PendingServerChangeEntity
import com.stature.app.data.local.entity.ScreeningEntity
import com.stature.app.data.local.entity.SyncStateEntity
import com.stature.app.data.local.entity.LocalUserEntity

/**
 * Room database utama aplikasi Stature.
 *
 * Versi saat ini: 1 (Fase 3.2 — entity foundation).
 * DAO dan instance provider akan ditambahkan di Fase 3.3.
 *
 * Jangan gunakan migrasi destruktif (fallbackToDestructiveMigration).
 * Setiap perubahan skema wajib disertai Migration eksplisit.
 *
 * FK enforcement aktif; pastikan RoomDatabase.Builder memanggil
 * .addCallback dengan enableForeignKeyConstraints atau diaktifkan
 * melalui SupportSQLiteOpenHelper.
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
abstract class StatureDatabase : RoomDatabase()
