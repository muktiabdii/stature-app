package com.stature.app.core.di

import android.content.Context
import androidx.work.WorkManager
import com.stature.app.data.sync.AndroidConnectivityObserver
import com.stature.app.data.sync.SyncScheduler
import com.stature.app.data.sync.WorkManagerSyncStatusObserver
import com.stature.app.domain.sync.ConnectivityObserver
import com.stature.app.domain.sync.SyncStatusObserver
import com.stature.app.domain.sync.SyncTrigger
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module untuk menyediakan instance WorkManager dan mem-bind [SyncTrigger] ke [SyncScheduler].
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class SyncModule {

    @Binds
    @Singleton
    abstract fun bindSyncTrigger(
        syncScheduler: SyncScheduler,
    ): SyncTrigger

    @Binds
    @Singleton
    abstract fun bindConnectivityObserver(
        androidConnectivityObserver: AndroidConnectivityObserver,
    ): ConnectivityObserver

    @Binds
    @Singleton
    abstract fun bindSyncStatusObserver(
        workManagerSyncStatusObserver: WorkManagerSyncStatusObserver,
    ): SyncStatusObserver

    companion object {
        @Provides
        @Singleton
        fun provideWorkManager(
            @ApplicationContext context: Context,
        ): WorkManager = WorkManager.getInstance(context)
    }
}
