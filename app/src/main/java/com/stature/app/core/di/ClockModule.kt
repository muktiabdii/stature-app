package com.stature.app.core.di

import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.clock.SystemAppClock
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ClockModule {

    @Binds
    @Singleton
    abstract fun bindAppClock(impl: SystemAppClock): AppClock
}
