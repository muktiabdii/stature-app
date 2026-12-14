package com.stature.app.data.mapper

import com.stature.app.data.remote.dto.LoginResponseDto
import com.stature.app.domain.model.AuthResult
import com.stature.app.domain.model.AuthenticatedUser

/**
 * Mapper dari [LoginResponseDto] ke [AuthResult] (domain model).
 *
 * Fungsi ini hanya boleh dipanggil setelah validasi bahwa
 * [LoginResponseDto.data.user.workRegionCode] tidak null, karena
 * [AuthenticatedUser.workRegionCode] bersifat non-null.
 * Validasi tersebut dilakukan di [com.stature.app.data.repository.AuthRepositoryImpl].
 */
fun LoginResponseDto.toAuthResult(): AuthResult = AuthResult(
    accessToken = data.accessToken,
    expiresAt = data.expiresAt,
    user = AuthenticatedUser(
        userId = data.user.userId,
        name = data.user.name,
        email = data.user.email,
        role = data.user.role,
        workRegionCode = requireNotNull(data.user.workRegionCode) {
            "workRegionCode null setelah validasi — ini seharusnya tidak terjadi"
        },
    ),
)
