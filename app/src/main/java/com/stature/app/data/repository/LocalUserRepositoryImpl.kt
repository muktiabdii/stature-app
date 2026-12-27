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

private const val TAG = "LocalUserRepository"

/**
 * Implementasi [LocalUserRepository] menggunakan DAO dan mapper.
 *
 * Repository menyediakan abstraksi akses data pengguna lokal dengan domain model.
 * Hanya satu pengguna (Nakes) aktif per perangkat pada satu waktu.
 */
internal class LocalUserRepositoryImpl(
    private val localUserDao: LocalUserDao,
    private val regionDao: AdministrativeRegionDao,
    private val syncScheduler: com.stature.app.data.sync.SyncScheduler,
) : LocalUserRepository {

    override suspend fun upsertLocalUser(
        userId: String,
        workRegionCode: String,
        lastLoginAt: String,
        name: String?,
        email: String?,
    ) {
        try {
            // Foreign Key constraint: local_user.work_region_code -> administrative_regions.region_code (RESTRICT).
            // Pada login pertama, tabel administrative_regions belum terisi data wilayah penuh (diunduh di Fase 4.4.2).
            // Pastikan baris parent di administrative_regions ada terlebih dahulu agar FK constraint SQLite tidak gagal.
            if (regionDao.getByCode(workRegionCode) == null) {
                regionDao.upsert(
                    AdministrativeRegionEntity(
                        regionCode = workRegionCode,
                        regionName = workRegionCode,
                        regionLevel = RegionLevel.VILLAGE,
                        parentCode = null,
                    ),
                )
            }

            val entity = LocalUserEntity(
                userId = userId,
                workRegionCode = workRegionCode,
                lastLoginAt = lastLoginAt,
                name = name?.trim()?.takeIf { it.isNotEmpty() },
                email = email?.trim()?.takeIf { it.isNotEmpty() },
            )
            localUserDao.upsert(entity)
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
        // Hapus data pengguna lokal (logout) -> batalkan seluruh background sync
        // Catatan: Data children, screenings, pending_server_changes TETAP TERSIMPAN (domain-rules.md §1)
        syncScheduler.cancelAllSyncWork()
    }

    override suspend fun getWorkRegionCode(): String? {
        return localUserDao.getActiveUser()?.workRegionCode
    }

    override suspend fun isLoggedIn(): Boolean {
        return localUserDao.getActiveUser() != null
    }
}
