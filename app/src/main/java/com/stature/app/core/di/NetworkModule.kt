package com.stature.app.core.di

import com.stature.app.BuildConfig
import com.stature.app.data.remote.api.AuthApiService
import com.stature.app.data.remote.api.RegionApiService
import com.stature.app.data.remote.api.SyncApiService
import com.stature.app.data.remote.interceptor.SecureTokenProvider
import com.stature.app.data.remote.interceptor.TokenInterceptor
import com.stature.app.data.remote.interceptor.TokenProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Hilt module untuk networking layer.
 *
 * Base URL dibaca dari [BuildConfig.BASE_URL] yang dikonfigurasi per build type
 * di `app/build.gradle.kts`. Debug menggunakan emulator loopback (10.0.2.2),
 * release menggunakan URL produksi. Jangan menggunakan hardcode URL di kode ini.
 *
 * [TokenProvider] di-bind ke [SecureTokenProvider] yang membaca token terenkripsi
 * dari SharedPreferences via Android Keystore (AES/GCM). Lihat [com.stature.app.data.session.SecureTokenStorage].
 *
 * Timeout:
 * - Connect: 15 detik
 * - Read: 30 detik
 * - Write: 30 detik
 *
 * Logging hanya aktif pada build debug.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideTokenProvider(secureTokenProvider: SecureTokenProvider): TokenProvider =
        secureTokenProvider

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(tokenInterceptor: TokenInterceptor): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(tokenInterceptor)
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            // HEADERS memberikan visibilitas URL, method, dan status code
                            // tanpa mencetak request/response body. Body login mengandung
                            // password dan body response mengandung access_token — keduanya
                            // tidak boleh masuk log.
                            level = HttpLoggingInterceptor.Level.HEADERS
                            // Redact nilai header Authorization agar Bearer token tidak
                            // tercetak bahkan saat level HEADERS aktif.
                            redactHeader("Authorization")
                        },
                    )
                }
            }
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, json: Json): Retrofit {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
    }

    @Provides
    @Singleton
    fun provideAuthApiService(retrofit: Retrofit): AuthApiService =
        retrofit.create(AuthApiService::class.java)

    @Provides
    @Singleton
    fun provideRegionApiService(retrofit: Retrofit): RegionApiService =
        retrofit.create(RegionApiService::class.java)

    @Provides
    @Singleton
    fun provideSyncApiService(retrofit: Retrofit): SyncApiService =
        retrofit.create(SyncApiService::class.java)
}
