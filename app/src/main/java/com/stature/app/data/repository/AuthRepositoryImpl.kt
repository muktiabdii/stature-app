package com.stature.app.data.repository

import android.util.Log
import com.stature.app.core.common.result.AppResult
import com.stature.app.data.mapper.toAuthResult
import com.stature.app.data.remote.api.AuthApiService
import com.stature.app.data.remote.api.NetworkErrorMapper
import com.stature.app.data.remote.dto.LoginRequestDto
import com.stature.app.data.session.SecureTokenStorage
import com.stature.app.domain.model.AuthResult
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.model.toLoginError
import com.stature.app.domain.repository.AuthRepository
import com.stature.app.domain.repository.LocalUserRepository
import java.time.Instant

private const val TAG = "StatureAuthNav"

/**
 * Implementasi [AuthRepository].
 *
 * Urutan operasi login:
 * 1. Kirim kredensial ke API; tangkap error jaringan.
 * 2. Periksa role dan workRegionCode — tolak jika bukan NAKES atau workRegionCode null.
 * 3. Simpan token dan expires_at ke [SecureTokenStorage].
 * 4. Simpan data pengguna ke Room via [LocalUserRepository].
 * 5. Kembalikan [AppResult.Success] berisi [AuthResult].
 *
 * Jika salah satu langkah 3–4 gagal, kembalikan [AppResult.Failure].
 * Password tidak disimpan di langkah manapun.
 *
 * Constructor menerima dependensi langsung (bukan @Inject) agar modul Hilt
 * mengontrol instansiasi — konsisten dengan pola RepositoryImpl lain di proyek.
 */
internal class AuthRepositoryImpl(
    private val authApiService: AuthApiService,
    private val tokenStorage: SecureTokenStorage,
    private val localUserRepository: LocalUserRepository,
) : AuthRepository {

    override suspend fun login(email: String, password: String): AppResult<AuthResult, LoginError> {
        // 1. Panggil API
        val networkResult = NetworkErrorMapper.safeCall {
            authApiService.login(LoginRequestDto(email = email, password = password))
        }

        if (networkResult is AppResult.Failure) {
            Log.d(TAG, "AuthRepositoryImpl: login API network call failed: ${networkResult.error}")
            return AppResult.Failure(networkResult.error.toLoginError())
        }

        val responseDto = (networkResult as AppResult.Success).value
        Log.d(TAG, "AuthRepositoryImpl: login API call succeeded")

        // 2. Tolak akun yang bukan NAKES.
        val user = responseDto.data.user
        if (user.role != ROLE_NAKES || user.workRegionCode == null) {
            Log.d(TAG, "AuthRepositoryImpl: user rejected, role=${user.role}, workRegionCode=${user.workRegionCode}")
            return AppResult.Failure(LoginError.AccountNotAllowed)
        }

        Log.d(TAG, "AuthRepositoryImpl: user validation passed, role=NAKES")
        val authResult = responseDto.toAuthResult()

        // 3. Simpan token dan expires_at ke secure storage
        return try {
            Log.d(TAG, "AuthRepositoryImpl: saving token and expiresAt to SecureTokenStorage")
            tokenStorage.saveToken(authResult.accessToken)
            tokenStorage.saveExpiresAt(authResult.expiresAt)
            Log.d(TAG, "AuthRepositoryImpl: token and expiresAt saved successfully")

            // 4. Simpan data pengguna ke Room
            Log.d(TAG, "AuthRepositoryImpl: starting local_user persistence...")
            localUserRepository.upsertLocalUser(
                userId = authResult.user.userId,
                workRegionCode = authResult.user.workRegionCode,
                lastLoginAt = Instant.now().toString(),
            )
            Log.d(TAG, "AuthRepositoryImpl: local_user persistence succeeded")

            AppResult.Success(authResult)
        } catch (e: Exception) {
            Log.e(TAG, "AuthRepositoryImpl: persistence failed with exception: ${e.javaClass.simpleName} - ${e.message}", e)
            tokenStorage.clearAll()
            AppResult.Failure(LoginError.Unknown(e))
        }
    }

    companion object {
        /** Nilai role Nakes sesuai api-contract.md. */
        private const val ROLE_NAKES = "NAKES"
    }
}
