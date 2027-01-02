package com.stature.app.data.remote.api

import com.stature.app.data.remote.dto.RegionResponseDto
import com.stature.app.data.remote.interceptor.SessionRequestTag
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Tag

/**
 * Retrofit API service untuk endpoint data wilayah referensi.
 */
interface RegionApiService {

    /**
     * Ambil data wilayah administratif.
     *
     * @param version versi data wilayah lokal yang tersimpan di sync_state.
     *                Jika null atau tidak dikirim, server mengembalikan seluruh data wilayah.
     *                Jika versi lokal cocok dengan server, server mengembalikan regions = null.
     * @param expectedSession Metadata sesi in-memory (opsional, tidak dikirim ke wire)
     *                        agar request wilayah lama tidak memakai token sesi baru.
     */
    @GET("reference/regions")
    suspend fun getRegions(
        @Query("version") version: String? = null,
        @Tag expectedSession: SessionRequestTag? = null,
    ): Response<RegionResponseDto>
}
