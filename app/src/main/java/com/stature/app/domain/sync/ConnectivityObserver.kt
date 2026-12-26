package com.stature.app.domain.sync

import kotlinx.coroutines.flow.Flow

/**
 * Abstraksi pemantau status konektivitas jaringan perangkat.
 */
interface ConnectivityObserver {

    /**
     * Memancarkan `true` ketika perangkat memiliki koneksi internet yang tervalidasi,
     * dan `false` ketika offline.
     */
    val isOnline: Flow<Boolean>
}
