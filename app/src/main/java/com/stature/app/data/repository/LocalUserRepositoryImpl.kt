package com.stature.app.data.repository

import android.util.Log
import com.stature.app.data.local.dao.AdministrativeRegionDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.LocalUserEntity
import com.stature.app.data.local.entity.RegionLevel
import com.stature.app.data.mapper.toDomain
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.repository.LocalUserRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val TAG = "StatureAuthNav"

/**
 * Implementasi [LocalUserRepository] menggunakan DAO dan mapper.
 *
 * Repository menyediakan abstraksi akses data pengguna lokal dengan domain model.
 * Hanya satu pengguna (Nakes) aktif per perangkat pada satu waktu.
 */
internal class LocalUserRepositoryImpl(
    private val localUserDao: LocalUserDao,
    private val regionDao: AdministrativeRegionDao,
) : LocalUserRepository {

    override suspend fun upsertLocalUser(
        userId: String,
        workRegionCode: String,
        lastLoginAt: String,
    ) {
        Log.d(TAG, "LocalUserRepositoryImpl: upsertLocalUser called for userId=$userId, workRegionCode=$workRegionCode")
        try {
            // Foreign Key constraint: local_user.work_region_code -> administrative_regions.region_code (RESTRICT).
            // Pada login pertama, tabel administrative_regions belum terisi data wilayah penuh (diunduh di Fase 4.4.2).
            // Pastikan baris parent di administrative_regions ada terlebih dahulu agar FK constraint SQLite tidak gagal.
            if (regionDao.getByCode(workRegionCode) == null) {
                Log.d(TAG, "LocalUserRepositoryImpl: region_code $workRegionCode not found in administrative_regions, inserting region placeholder")
                regionDao.upsert(
                    AdministrativeRegionEntity(
                        regionCode = workRegionCode,
                        regionName = workRegionCode,
                        regionLevel = RegionLevel.VILLAGE,
                        parentCode = null,
                    ),
                )
                Log.d(TAG, "LocalUserRepositoryImpl: region placeholder inserted for $workRegionCode")
            }

            val entity = LocalUserEntity(
                userId = userId,
                workRegionCode = workRegionCode,
                lastLoginAt = lastLoginAt,
            )
            localUserDao.upsert(entity)
            Log.d(TAG, "LocalUserRepositoryImpl: local_user upsert successful for $userId")
        } catch (e: Exception) {
            Log.e(TAG, "LocalUserRepositoryImpl: failed to upsert local_user for $userId", e)
            throw e
        }
    }

    override suspend fun getLocalUser(): LocalUser? {
        return localUserDao.getActiveUser()?.toDomain()
    }

    override fun observeLocalUser(): Flow<LocalUser?> {
        return localUserDao.observeActiveUser().map { it?.toDomain() }
    }

    override suspend fun updateLastLoginAt(lastLoginAt: String) {
        val user = localUserDao.getActiveUser()
        if (user != null) {
            localUserDao.updateLastLoginAt(user.userId, lastLoginAt)
        }
    }

    override suspend fun deleteLocalUser() {
        localUserDao.deleteAll()
    }

    override suspend fun getWorkRegionCode(): String? {
        return localUserDao.getActiveUser()?.workRegionCode
    }

    override suspend fun isLoggedIn(): Boolean {
        return localUserDao.getActiveUser() != null
    }
}
