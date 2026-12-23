package com.stature.app.domain.repository

import com.stature.app.domain.model.AdministrativeRegion
import kotlinx.coroutines.flow.Flow

/**
 * Repository untuk akses data wilayah administratif (AdministrativeRegion).
 *
 * Menyediakan abstraksi akses data dengan domain model sebagai tipe data.
 * Implementasi menggunakan DAO dan mapper di data layer.
 *
 * Data wilayah ditarik dari server dan disimpan sebagai referensi readonly.
 * Aplikasi tidak membuat atau mengedit wilayah.
 */
interface AdministrativeRegionRepository {

    /**
     * Sisipkan atau perbarui wilayah administratif.
     *
     * Gunakan untuk batch insert/upsert saat pull data dari server.
     * Pastikan induk (parent) disimpan terlebih dahulu agar FK tidak terkena
     * ON DELETE RESTRICT saat insert anak.
     */
    suspend fun upsertRegion(
        regionCode: String,
        regionName: String,
        regionLevel: String,
        parentCode: String?,
    )

    /**
     * Sisipkan atau perbarui batch wilayah.
     * Wrapper untuk multiple upsertRegion dalam satu operasi.
     */
    suspend fun upsertRegions(regions: List<AdministrativeRegion>)

    /**
     * Ambil wilayah berdasarkan kode, atau null jika tidak ditemukan.
     */
    suspend fun getRegionByCode(regionCode: String): AdministrativeRegion?

    /**
     * Ambil semua wilayah dengan tingkat tertentu (PROVINCE, REGENCY, DISTRICT, VILLAGE).
     * Diurutkan berdasarkan nama.
     */
    suspend fun getRegionsByLevel(regionLevel: String): List<AdministrativeRegion>

    /**
     * Ambil semua wilayah anak dari parent tertentu.
     * Diurutkan berdasarkan nama.
     */
    suspend fun getChildRegions(parentCode: String): List<AdministrativeRegion>

    /**
     * Observasi reaktif semua wilayah dengan tingkat tertentu.
     */
    fun observeRegionsByLevel(regionLevel: String): Flow<List<AdministrativeRegion>>

    /**
     * Observasi reaktif semua wilayah anak dari parent tertentu.
     */
    fun observeChildRegions(parentCode: String): Flow<List<AdministrativeRegion>>

    /**
     * Ambil semua wilayah yang tersimpan (untuk debugging/admin).
     */
    suspend fun getAllRegions(): List<AdministrativeRegion>

    /**
     * Jumlah total wilayah yang tersimpan.
     */
    suspend fun countRegions(): Int

    /**
     * Jumlah wilayah dengan tingkat tertentu.
     */
    suspend fun countRegionsByLevel(regionLevel: String): Int

    /**
     * Resolusi hierarki 3 tingkat wilayah (Kelurahan/Desa, Kecamatan, Kab/Kota)
     * berdasarkan kode desa/kelurahan.
     * Hasil diformat sebagai "Kel. X, Kec. Y, Z".
     * Mengembalikan fallback [villageCode] jika data wilayah tidak ditemukan.
     */
    suspend fun resolveRegionHierarchy(villageCode: String): String
}

