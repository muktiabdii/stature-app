package com.stature.app.domain.usecase

import com.stature.app.core.common.result.AppResult
import com.stature.app.domain.model.AuthResult
import com.stature.app.domain.model.LoginError
import com.stature.app.domain.repository.AuthRepository
import javax.inject.Inject

/**
 * Use case untuk proses login Nakes.
 *
 * Meneruskan permintaan login ke [AuthRepository] dan mengembalikan hasilnya
 * tanpa transformasi tambahan — validasi format email/password dan logika
 * presentasi adalah tanggung jawab layer di atasnya (ViewModel/UI).
 *
 * Dijalankan pada dispatcher yang diinjeksi oleh ViewModel pemanggil;
 * use case ini tidak menetapkan dispatcher sendiri.
 */
class LoginUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(
        email: String,
        password: String,
    ): AppResult<AuthResult, LoginError> = authRepository.login(email, password)
}
