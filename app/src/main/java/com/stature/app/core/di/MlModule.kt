package com.stature.app.core.di

import com.stature.app.data.ml.OnnxStuntingClassifier
import com.stature.app.domain.inference.StuntingClassifier
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MlModule {

    @Binds
    @Singleton
    abstract fun bindStuntingClassifier(
        impl: OnnxStuntingClassifier,
    ): StuntingClassifier
}
