package com.stature.app.core.di

import com.stature.app.data.location.PlayServicesLocationProvider
import com.stature.app.domain.location.LocationProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class LocationModule {

    @Binds
    @Singleton
    abstract fun bindLocationProvider(
        impl: PlayServicesLocationProvider,
    ): LocationProvider
}
