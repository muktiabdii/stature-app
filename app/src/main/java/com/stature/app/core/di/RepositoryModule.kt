package com.stature.app.core.di

import com.stature.app.data.local.dao.AdministrativeRegionDao
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.dao.PendingServerChangeDao
import com.stature.app.data.local.dao.ScreeningDao
import com.stature.app.data.local.preferences.UserPreferencesStorage
import com.stature.app.data.remote.api.AuthApiService
import com.stature.app.data.repository.AdministrativeRegionRepositoryImpl
import com.stature.app.data.repository.AuthRepositoryImpl
import com.stature.app.data.repository.ChildRepositoryImpl
import com.stature.app.data.repository.LocalUserRepositoryImpl
import com.stature.app.data.repository.PendingServerChangeRepositoryImpl
import com.stature.app.data.repository.ScreeningRepositoryImpl
import com.stature.app.data.repository.SessionRepositoryImpl
import com.stature.app.data.repository.UserPreferencesRepositoryImpl
import com.stature.app.data.session.SecureTokenStorage
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.repository.PendingServerChangeRepository
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.repository.UserPreferencesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module untuk repository layer.
 *
 * Menyediakan binding antara interface repository (domain layer)
 * dan implementasi (data layer). Semua repository disediakan sebagai Singleton
 * karena tidak memiliki state mutable — setiap call bekerja langsung dengan DAO.
 *
 * Repository menerima DAO yang sudah disediakan oleh [DatabaseModule].
 * [AuthRepository] juga menerima [AuthApiService] dan [SecureTokenStorage]
 * yang disediakan oleh [NetworkModule].
 */
@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideAuthRepository(
        authApiService: AuthApiService,
        tokenStorage: SecureTokenStorage,
        localUserRepository: LocalUserRepository,
    ): AuthRepository = AuthRepositoryImpl(authApiService, tokenStorage, localUserRepository)

    @Provides
    @Singleton
    fun provideChildRepository(
        childDao: ChildDao,
        pendingChangeDao: PendingServerChangeDao,
        database: com.stature.app.data.local.database.StatureDatabase,
    ): ChildRepository =
        ChildRepositoryImpl(childDao, pendingChangeDao, database)

    @Provides
    @Singleton
    fun provideSessionRepository(tokenStorage: SecureTokenStorage): SessionRepository =
        SessionRepositoryImpl(tokenStorage)

    @Provides
    @Singleton
    fun provideScreeningRepository(screeningDao: ScreeningDao): ScreeningRepository =
        ScreeningRepositoryImpl(screeningDao)

    @Provides
    @Singleton
    fun provideAdministrativeRegionRepository(
        regionDao: AdministrativeRegionDao,
    ): AdministrativeRegionRepository =
        AdministrativeRegionRepositoryImpl(regionDao)

    @Provides
    @Singleton
    fun provideLocalUserRepository(
        localUserDao: LocalUserDao,
        regionDao: AdministrativeRegionDao,
        syncScheduler: com.stature.app.data.sync.SyncScheduler,
    ): LocalUserRepository =
        LocalUserRepositoryImpl(localUserDao, regionDao, syncScheduler)

    @Provides
    @Singleton
    fun providePendingServerChangeRepository(
        pendingChangeDao: PendingServerChangeDao,
    ): PendingServerChangeRepository =
        PendingServerChangeRepositoryImpl(pendingChangeDao)

    @Provides
    @Singleton
    fun provideUserPreferencesRepository(
        preferencesStorage: UserPreferencesStorage,
    ): UserPreferencesRepository =
        UserPreferencesRepositoryImpl(preferencesStorage)
}
