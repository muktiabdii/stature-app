package com.stature.app.domain.sync

/**
 * Abstraksi pemicu sinkronisasi untuk domain layer.
 *
 * Memungkinkan use case di domain layer memicu one-time sync tanpa
 * bergantung langsung pada implementasi data layer.
 */
interface SyncTrigger {

    /**
     * Memicu sinkronisasi satu kali (one-time sync) secara instan di background.
     */
    fun triggerOneTimeSync()
}
