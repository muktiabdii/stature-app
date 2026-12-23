package com.stature.app.core.di

import android.content.Context
import androidx.work.WorkManager
import com.stature.app.data.sync.SyncScheduler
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

    companion object {
        @Provides
        @Singleton
        fun provideWorkManager(
            @ApplicationContext context: Context,
        ): WorkManager = WorkManager.getInstance(context)
    }
}
