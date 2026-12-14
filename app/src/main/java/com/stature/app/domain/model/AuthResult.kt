package com.stature.app.domain.model

/**
 * Hasil sukses operasi login.
 *
 * Token dan expiresAt diteruskan ke caller agar dapat disimpan di secure storage.
 * Keduanya tidak disimpan di sini sebagai state; domain layer tidak memegang token.
 *
 * [user] berisi informasi Nakes yang perlu disimpan ke local_user (Room).
 */
data class AuthResult(
    val accessToken: String,
    val expiresAt: String,
    val user: AuthenticatedUser,
)

/**
 * Informasi pengguna yang dikembalikan server setelah login berhasil.
 *
 * Memetakan field dari [com.stature.app.data.remote.dto.AuthUserDto].
 * [workRegionCode] dijamin non-null pada titik ini karena akun ADMIN
 * (workRegionCode = null) ditolak sebelum objek ini dibuat.
 */
data class AuthenticatedUser(
    val userId: String,
    val name: String,
    val email: String,
    val role: String,
    val workRegionCode: String,
)
