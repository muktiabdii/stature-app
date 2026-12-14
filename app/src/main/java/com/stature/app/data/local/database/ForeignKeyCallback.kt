package com.stature.app.data.local.database

import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * RoomDatabase.Callback yang mengaktifkan penegakan foreign key SQLite.
 *
 * SQLite menonaktifkan FK secara default pada setiap koneksi baru.
 * Room 2.8.5 menggunakan API KMP-based [RoomDatabase.Callback] yang menerima
 * [SQLiteConnection] — bukan [androidx.sqlite.db.SupportSQLiteDatabase].
 *
 * PRAGMA dieksekusi melalui [execSQL], extension function dari `androidx.sqlite`
 * (androidx.sqlite.SQLite.kt) yang melakukan `prepare(sql).use { it.step() }` secara
 * idiomatis. Ini adalah cara yang direkomendasikan untuk pernyataan tanpa return value
 * pada [SQLiteConnection].
 *
 * [onOpen] dipanggil setiap kali database dibuka (setiap sesi koneksi), sehingga FK
 * aktif secara konsisten di seluruh lifecycle aplikasi.
 *
 * Catatan desain:
 * - [SupportSQLiteDatabase.setForeignKeyConstraintsEnabled] tidak dapat digunakan
 *   karena [RoomDatabase.Callback] di Room 2.8.5 hanya mengekspos [SQLiteConnection].
 * - [onConfigure] tidak ada di [RoomDatabase.Callback]; hanya tersedia di
 *   [androidx.sqlite.db.SupportSQLiteOpenHelper.Callback] yang merupakan API lama.
 */
class ForeignKeyCallback : RoomDatabase.Callback() {

    override fun onOpen(connection: SQLiteConnection) {
        connection.execSQL("PRAGMA foreign_keys = ON")
    }
}
