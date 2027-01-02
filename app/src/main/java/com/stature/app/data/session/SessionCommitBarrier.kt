package com.stature.app.data.session

import com.stature.app.domain.session.SessionCommitGate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared non-network commit barrier (Level 3 pada lock hierarchy) untuk
 * mengoordinasikan transisi sesi dan bagian commit database lokal maupun sinkronisasi.
 *
 * **Aturan ketat (Checkpoint 7.2B.1 & 7.2C.1):**
 * - TIDAK PERNAH ditahan selama HTTP request, ONNX inference, atau pengambilan GPS.
 * - TIDAK PERNAH ditahan ketika menunggu cancellation WorkManager/coroutine.
 * - Lock order: `transitionMutex` → `syncMutex` → `SessionCommitBarrier` →
 *   `Room transaction` → `SecureTokenStorage.lock`.
 */
@Singleton
class SessionCommitBarrier @Inject constructor() : SessionCommitGate {
    private val mutex = Mutex()

    override suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }
}
