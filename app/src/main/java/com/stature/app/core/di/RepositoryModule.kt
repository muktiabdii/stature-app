package com.stature.app.core.di

import androidx.room.withTransaction
import com.stature.app.core.common.dispatcher.CoroutineDispatchers
import com.stature.app.data.local.dao.AdministrativeRegionDao
import com.stature.app.data.local.dao.ChildDao
import com.stature.app.data.local.dao.LocalUserDao
import com.stature.app.data.local.dao.PendingServerChangeDao
import com.stature.app.data.local.dao.ScreeningDao
import com.stature.app.data.local.dao.SyncStateDao
import com.stature.app.data.local.database.StatureDatabase
import com.stature.app.data.local.preferences.UserPreferencesStorage
import com.stature.app.data.remote.api.AuthApiService
import com.stature.app.data.repository.AdministrativeRegionRepositoryImpl
import com.stature.app.data.repository.AuthRepositoryImpl
import com.stature.app.data.repository.ChildRepositoryImpl
import com.stature.app.data.repository.LocalUserRepositoryImpl
import com.stature.app.data.repository.PendingServerChangeRepositoryImpl
import com.stature.app.data.repository.ScreeningRepositoryImpl
import com.stature.app.data.repository.SessionRepositoryImpl
import com.stature.app.data.repository.UnsyncedAccountDataSummary
import com.stature.app.data.repository.UserPreferencesRepositoryImpl
import com.stature.app.data.session.SecureTokenStorage
import com.stature.app.data.session.SessionCommitBarrier
import com.stature.app.data.session.SessionStorage
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.domain.repository.AdministrativeRegionRepository
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.repository.ChildRepository
import com.stature.app.domain.repository.LocalUserRepository
import com.stature.app.domain.repository.PendingServerChangeRepository
import com.stature.app.domain.repository.ScreeningRepository
import com.stature.app.domain.repository.SessionRepository
import com.stature.app.domain.repository.UserPreferencesRepository
import com.stature.app.domain.session.SessionCommitGate
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private const val KEY_CHILDREN_SYNC_STATE = "CHILDREN"

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideSessionStorage(tokenStorage: SecureTokenStorage): SessionStorage =
        tokenStorage

    @Provides
    @Singleton
    fun provideSessionCommitGate(commitBarrier: SessionCommitBarrier): SessionCommitGate =
        commitBarrier

    @Provides
    @Singleton
    fun provideAuthRepository(
        authApiService: AuthApiService,
        sessionStorage: SessionStorage,
        localUserRepository: LocalUserRepository,
        localUserDao: LocalUserDao,
        commitBarrier: SessionCommitBarrier,
        dispatchers: CoroutineDispatchers,
        database: StatureDatabase,
        childDao: ChildDao,
        screeningDao: ScreeningDao,
        pendingChangeDao: PendingServerChangeDao,
        syncStateDao: SyncStateDao,
        syncScheduler: SyncScheduler,
    ): AuthRepository = AuthRepositoryImpl(
        authApiService = authApiService,
        sessionStorage = sessionStorage,
        localUserRepository = localUserRepository,
        commitBarrier = commitBarrier,
        dispatchers = dispatchers,
        hasOperationalData = {
            childDao.count() > 0 ||
                screeningDao.count() > 0 ||
                pendingChangeDao.count() > 0 ||
                syncStateDao.getByKey(KEY_CHILDREN_SYNC_STATE) != null
        },
        hasOperationalRows = {
            childDao.count() > 0 ||
                screeningDao.count() > 0 ||
                pendingChangeDao.count() > 0
        },
        readUnsyncedSummary = {
            UnsyncedAccountDataSummary(
                unsyncedChildrenCount = childDao.countUnsynced(),
                unsyncedScreeningsCount = screeningDao.countUnsynced(),
                pendingServerChangesCount = pendingChangeDao.count(),
            )
        },
        resetChildrenSyncState = {
            syncStateDao.deleteByKey(KEY_CHILDREN_SYNC_STATE)
        },
        cleanupAccountScopedCache = {
            // Transaksi Room atomik sesuai urutan FK (OF-07).
            // Referensi global `administrative_regions` & `sync_state("ADMINISTRATIVE_REGIONS")` DIPERTAHANKAN.
            database.withTransaction {
                if (childDao.countUnsynced() > 0 ||
                    screeningDao.countUnsynced() > 0 ||
                    pendingChangeDao.count() > 0
                ) {
                    throw IllegalStateException("Cannot cleanup account cache while unsynced or conflict data exists")
                }
                pendingChangeDao.deleteAll()
                screeningDao.deleteAll()
                childDao.deleteAll()
                syncStateDao.deleteByKey(KEY_CHILDREN_SYNC_STATE)
                localUserDao.deleteAll()
            }
        },
        cleanupRegionScopedCache = {
            // Transaksi Room atomik untuk perubahan wilayah kerja akun sama (OF-19).
            // `local_user`, ownership, consent, `administrative_regions`, dan
            // `sync_state("ADMINISTRATIVE_REGIONS")` DIPERTAHANKAN.
            database.withTransaction {
                if (childDao.countUnsynced() > 0 ||
                    screeningDao.countUnsynced() > 0 ||
                    pendingChangeDao.count() > 0
                ) {
                    throw IllegalStateException("Cannot cleanup region cache while unsynced or conflict data exists")
                }
                pendingChangeDao.deleteAll()
                screeningDao.deleteAll()
                childDao.deleteAll()
                syncStateDao.deleteByKey(KEY_CHILDREN_SYNC_STATE)
            }
        },
        cancelAllSyncWork = syncScheduler::cancelAllSyncWork,
    )

    @Provides
    @Singleton
    fun provideChildRepository(
        childDao: ChildDao,
        pendingChangeDao: PendingServerChangeDao,
        database: StatureDatabase,
    ): ChildRepository = ChildRepositoryImpl(childDao, pendingChangeDao, database)

    @Provides
    @Singleton
    fun provideSessionRepository(sessionStorage: SessionStorage): SessionRepository =
        SessionRepositoryImpl(sessionStorage)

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
        database: StatureDatabase,
        syncScheduler: SyncScheduler,
    ): LocalUserRepository =
        LocalUserRepositoryImpl(localUserDao, regionDao, database, syncScheduler)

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
