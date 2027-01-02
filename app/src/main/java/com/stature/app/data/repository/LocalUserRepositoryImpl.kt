package com.stature.app.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.stature.app.data.local.dao.AdministrativeRegionDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.entity.AdministrativeRegionEntity
import com.stature.app.data.local.entity.LocalUserEntity
import com.stature.app.data.local.entity.RegionLevel
import com.stature.app.data.mapper.toDomain
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.repository.LocalUserRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val TAG = "LocalUserRepository"

/**
 * Implementasi [LocalUserRepository] menggunakan DAO dan mapper.
 *
 * Menegakkan invariant maksimal satu baris `local_user` aktif melalui transaksi Room
 * dan menolak penimpaan akun yang berbeda agar informasi kepemilikan data tetap aman
 * untuk mekanisme account switching pada Checkpoint 7.2C.
 */
internal class LocalUserRepositoryImpl(
    private val localUserDao: LocalUserDao,
    private val regionDao: AdministrativeRegionDao,
    private val database: StatureDatabase,
    private val syncScheduler: SyncScheduler,
) : LocalUserRepository {

    override suspend fun upsertLocalUser(
        userId: String,
        workRegionCode: String,
        lastLoginAt: String,
        name: String?,
        email: String?,
    ) {
        try {
            database.withTransaction {
                val existingUsers = localUserDao.getAll()
                when {
                    existingUsers.size > 1 -> {
                        throw IllegalStateException(
                            "Multiple local_user rows detected; cannot safely activate user session.",
                        )
                    }
                    existingUsers.size == 1 && existingUsers.single().userId != userId -> {
                        throw IllegalStateException(
                            "Different local_user already exists; explicit logout/migration required.",
                        )
                    }
                }

                // Foreign Key constraint: local_user.work_region_code -> administrative_regions.region_code (RESTRICT).
                // Pada login pertama, tabel administrative_regions belum terisi data wilayah penuh.
                // Pastikan baris parent di administrative_regions ada terlebih dahulu agar FK SQLite tidak gagal.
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
            }
        } catch (e: Exception) {
            Log.e(TAG, "LocalUserRepositoryImpl: failed to upsert local_user", e)
            throw e
        }
    }

    override suspend fun getLocalUser(): LocalUser? {
        return localUserDao.getAll().singleOrNull()?.toDomain()
    }

    override suspend fun getAllLocalUsers(): List<LocalUser> {
        return localUserDao.getAll().map { it.toDomain() }
    }

    override fun observeLocalUser(): Flow<LocalUser?> {
        return localUserDao.observeAll().map { users -> users.singleOrNull()?.toDomain() }
    }

    override suspend fun updateLastLoginAt(lastLoginAt: String) {
        val user = localUserDao.getAll().singleOrNull()
        if (user != null) {
            localUserDao.updateLastLoginAt(user.userId, lastLoginAt)
        }
    }

    override suspend fun deleteLocalUser() {
        // Batalkan background sync terlebih dahulu agar kegagalan Room tidak melewati pembatalan sync.
        // Catatan: Data children, screenings, pending_server_changes TETAP TERSIMPAN (domain-rules.md §1)
        syncScheduler.cancelAllSyncWork()
        localUserDao.deleteAll()
    }

    override suspend fun getWorkRegionCode(): String? {
        return localUserDao.getAll().singleOrNull()?.workRegionCode
    }

    override suspend fun isLoggedIn(): Boolean {
        return localUserDao.getAll().size == 1
    }
}
