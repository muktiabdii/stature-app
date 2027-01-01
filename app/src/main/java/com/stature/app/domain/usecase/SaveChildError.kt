package com.stature.app.domain.usecase

/**
 * Representasi kegagalan domain untuk operasi tambah dan edit profil anak.
 */
sealed class SaveChildError {
    /** Sesi pengguna tidak aktif, berada di luar masa tenggang 7 hari, atau identitas tidak cocok. */
    data object UserNotAuthenticated : SaveChildError()
}
