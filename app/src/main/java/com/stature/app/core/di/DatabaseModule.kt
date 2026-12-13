package com.stature.app.core.di

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Hilt module for Room database wiring.
 *
 * Database instance, DAO providers, and type converters will be added here
 * in Phase 3.2 once entity and DAO classes are defined.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule
