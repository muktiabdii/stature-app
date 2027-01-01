package com.stature.app.core.di

import com.stature.app.data.ml.OnnxStuntingClassifier
import com.stature.app.domain.inference.StuntingClassifier
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object MlModule {

    @Provides
    @Singleton
    fun provideStuntingClassifier(
        impl: OnnxStuntingClassifier,
    ): StuntingClassifier = impl
}
