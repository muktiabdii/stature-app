package com.stature.app.data.repository

import com.stature.app.data.session.SecureTokenStorage
import com.stature.app.domain.repository.SessionRepository

/**
 * Implementasi [SessionRepository] yang mendelegasikan ke [SecureTokenStorage].
 *
 * Constructor menerima dependensi langsung konsisten dengan pola RepositoryImpl
 * lain di proyek; Hilt mengontrol instansiasi via [com.stature.app.core.di.RepositoryModule].
 */
internal class SessionRepositoryImpl(
    private val tokenStorage: SecureTokenStorage,
) : SessionRepository {

    override fun readToken(): String? = tokenStorage.readToken()

    override fun readExpiresAt(): String? = tokenStorage.readExpiresAt()
}
