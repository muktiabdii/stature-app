package com.stature.app.core.di

import com.stature.app.core.common.clock.AppClock
import com.stature.app.core.common.clock.SessionClock
import com.stature.app.core.common.clock.SystemAppClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ClockModule {

    @Provides
    @Singleton
    fun provideAppClock(impl: SystemAppClock): AppClock = impl

    @Provides
    @Singleton
    @SessionClock
    fun provideSessionClock(impl: SystemAppClock): AppClock = impl
}
