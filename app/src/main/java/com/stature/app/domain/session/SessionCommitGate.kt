package com.stature.app.domain.session

/**
 * Kontrak abstrak di domain layer untuk shared non-network DB-commit barrier
 * (Level 3 pada lock hierarchy).
 *
 * Implementasi produksi: [com.stature.app.data.session.SessionCommitBarrier].
 * Tidak pernah ditahan selama HTTP request, ONNX inference, atau pengambilan GPS.
 */
interface SessionCommitGate {
    suspend fun <T> withLock(block: suspend () -> T): T
}

/**
 * Implementasi default tanpa lock untuk konstruktor uji/fake non-konkuren.
 */
object NoOpSessionCommitGate : SessionCommitGate {
    override suspend fun <T> withLock(block: suspend () -> T): T = block()
}
