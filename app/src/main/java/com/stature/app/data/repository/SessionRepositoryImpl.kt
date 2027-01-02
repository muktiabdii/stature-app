package com.stature.app.data.repository

import com.stature.app.data.session.SessionStorage
import com.stature.app.domain.model.SessionSnapshot
import com.stature.app.domain.repository.SessionRepository

/**
 * Implementasi [SessionRepository] yang mendelegasikan ke [SessionStorage].
 *
 * Constructor menerima dependensi langsung konsisten dengan pola RepositoryImpl
 * lain di proyek; Hilt mengontrol instansiasi via [com.stature.app.core.di.RepositoryModule].
 */
internal class SessionRepositoryImpl(
    private val sessionStorage: SessionStorage,
) : SessionRepository {

    override fun readToken(): String? = sessionStorage.readToken()

    override fun readExpiresAt(): String? = sessionStorage.readExpiresAt()

    override fun readSessionSnapshot(): SessionSnapshot = sessionStorage.readSessionSnapshot()
}
