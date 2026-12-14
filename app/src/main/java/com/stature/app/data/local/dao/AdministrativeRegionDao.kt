package com.stature.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.RegionLevel
import kotlinx.coroutines.flow.Flow

/**
 * DAO untuk tabel administrative_regions.
 *
 * Data wilayah bersifat read-heavy setelah inisialisasi awal.
 * Pembaruan dilakukan secara batch saat login pertama atau saat versi berubah.
 *
 * Self-referencing FK (parent_code → region_code) mengharuskan induk disisipkan
 * sebelum anak. Urutan insert diatur oleh caller (mis. RegionRepository).
 *
 * administrative_regions adalah tabel parent dari local_user, children, dan screenings
 * (semua FK ON DELETE RESTRICT). Menggunakan @Upsert (UPDATE saat konflik PK) alih-alih
 * @Insert(REPLACE) untuk mencegah SQLite menghapus lalu menyisipkan ulang baris yang
 * ada — skenario DELETE+INSERT pada REPLACE akan memicu FK RESTRICT di tabel anak.
 */
@Dao
interface AdministrativeRegionDao {

    /**
     * Sisipkan atau perbarui satu wilayah.
     *
     * @Upsert menyelesaikan konflik primary key melalui UPDATE, bukan DELETE + INSERT,
     * sehingga aman terhadap FK RESTRICT yang dimiliki local_user, children, dan
     * screenings yang mereferensikan tabel ini.
     */
    @Upsert
    suspend fun upsert(region: AdministrativeRegionEntity)

    /**
     * Sisipkan atau perbarui batch wilayah.
     * Caller bertanggung jawab memastikan urutan insert: induk sebelum anak,
     * agar self-referencing FK tidak dilanggar saat baris baru pertama kali disisipkan.
     */
    @Upsert
    suspend fun upsertAll(regions: List<AdministrativeRegionEntity>)

    /** Ambil satu wilayah berdasarkan kode, atau null jika tidak ditemukan. */
    @Query("SELECT * FROM administrative_regions WHERE region_code = :regionCode")
    suspend fun getByCode(regionCode: String): AdministrativeRegionEntity?

    /** Ambil semua wilayah dengan tingkat tertentu. */
    @Query("SELECT * FROM administrative_regions WHERE region_level = :level ORDER BY region_name ASC")
    suspend fun getByLevel(level: RegionLevel): List<AdministrativeRegionEntity>

    /**
     * Observasi reaktif semua wilayah dengan tingkat tertentu, diurutkan alfabetis.
     * Berbeda dari [getByLevel] yang suspend — ini mengembalikan Flow yang
     * akan emit ulang setiap kali data di tabel berubah.
     */
    @Query("SELECT * FROM administrative_regions WHERE region_level = :level ORDER BY region_name ASC")
    fun observeByLevel(level: RegionLevel): Flow<List<AdministrativeRegionEntity>>

    /**
     * Ambil semua wilayah langsung di bawah induk tertentu, diurutkan alfabetis.
     * Digunakan untuk membangun hierarki pemilihan wilayah manual.
     */
    @Query("SELECT * FROM administrative_regions WHERE parent_code = :parentCode ORDER BY region_name ASC")
    suspend fun getChildren(parentCode: String): List<AdministrativeRegionEntity>

    /**
     * Observasi reaktif semua wilayah dengan tingkat VILLAGE di bawah induk tertentu.
     * Digunakan pada layar pemilihan wilayah manual saat skrining.
     */
    @Query(
        """
        SELECT * FROM administrative_regions
        WHERE region_level = 'VILLAGE' AND parent_code = :districtCode
        ORDER BY region_name ASC
        """
    )
    fun observeVillagesUnder(districtCode: String): Flow<List<AdministrativeRegionEntity>>

    /** Periksa apakah ada data wilayah yang sudah tersimpan. */
    @Query("SELECT COUNT(*) FROM administrative_regions")
    suspend fun count(): Int

    /**
     * Observasi reaktif semua wilayah (untuk debugging/admin).
     */
    @Query("SELECT * FROM administrative_regions ORDER BY region_name ASC")
    fun observeAllRegions(): kotlinx.coroutines.flow.Flow<List<AdministrativeRegionEntity>>

    /**
     * Ambil semua wilayah (untuk debugging/admin).
     */
    @Query("SELECT * FROM administrative_regions ORDER BY region_name ASC")
    suspend fun getAll(): List<AdministrativeRegionEntity>
}
