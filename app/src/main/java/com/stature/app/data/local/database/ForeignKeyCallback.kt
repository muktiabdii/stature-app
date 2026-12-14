package com.stature.app.data.local.database

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * RoomDatabase.Callback yang mengaktifkan penegakan foreign key SQLite.
 *
 * SQLite menonaktifkan FK secara default pada setiap koneksi baru.
 * Room 2.8.5 (Android target) tidak mengaktifkannya secara otomatis,
 * sehingga callback ini diperlukan dan harus terdaftar melalui
 * RoomDatabase.Builder.addCallback() di DatabaseModule.
 *
 * Callback dipanggil pada onOpen (setiap kali koneksi database dibuka),
 * bukan hanya saat pertama kali database dibuat, sehingga PRAGMA ini
 * aktif pada setiap sesi koneksi.
 */
class ForeignKeyCallback : RoomDatabase.Callback() {

    override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("PRAGMA foreign_keys = ON")
    }
}
