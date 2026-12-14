package com.stature.app.data.repository

import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.entity.LocalUserEntity
import com.stature.app.data.mapper.toDomain
import com.stature.app.domain.model.LocalUser
import com.stature.app.domain.repository.LocalUserRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Implementasi [LocalUserRepository] menggunakan DAO dan mapper.
 *
 * Repository menyediakan abstraksi akses data pengguna lokal dengan domain model.
 * Hanya satu pengguna (Nakes) aktif per perangkat pada satu waktu.
 */
internal class LocalUserRepositoryImpl(
    private val localUserDao: LocalUserDao,
) : LocalUserRepository {

    override suspend fun upsertLocalUser(
        userId: String,
        workRegionCode: String,
        lastLoginAt: String,
    ) {
        val entity = LocalUserEntity(
            userId = userId,
            workRegionCode = workRegionCode,
            lastLoginAt = lastLoginAt,
        )
        localUserDao.upsert(entity)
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

