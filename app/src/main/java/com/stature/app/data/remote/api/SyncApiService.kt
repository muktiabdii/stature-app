package com.stature.app.data.remote.api

import com.stature.app.data.remote.dto.PullChildrenResponseDto
import com.stature.app.data.remote.dto.PushSyncRequestDto
import com.stature.app.data.remote.dto.PushSyncResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * Retrofit API service untuk endpoint sinkronisasi.
 *
 * Mengembalikan [Response] agar [NetworkErrorMapper] dapat menginspeksi
 * HTTP status code dan error body secara terpusat.
 */
interface SyncApiService {

    /**
     * Mengirim data profil anak dan skrining lokal yang belum tersinkronisasi ke server.
     * Maksimum 50 profil dan 100 skrining per permintaan.
     */
    @POST("sync/push")
    suspend fun pushSync(
        @Body request: PushSyncRequestDto,
    ): Response<PushSyncResponseDto>

    /**
     * Menarik pembaruan data profil anak di wilayah kerja Nakes dari server.
     *
     * @param cursor Opaque string dari [PullChildrenResponseDto.nextCursor] hasil pull sebelumnya.
     *               Null jika memanggil dari awal.
     */
    @GET("sync/pull")
    suspend fun pullChildren(
        @Query("cursor") cursor: String? = null,
    ): Response<PullChildrenResponseDto>
}
