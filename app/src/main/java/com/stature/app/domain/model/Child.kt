package com.stature.app.domain.model

/**
 * Profil anak di domain layer.
 *
 * Mewakili anak yang diskrining. Field ini adalah representasi logis untuk business logic,
 * tanpa detail Room seperti index, foreign key, atau konfigurasi database.
 *
 * sync_* fields dimasukkan karena sinkronisasi adalah bagian dari domain logic (docs/domain-rules.md §6).
 * pending_change_id disertakan karena perlu untuk mencocokkan respons server saat push (docs/domain-rules.md §7).
 *
 * Null pada created_by_user_id untuk profil yang diterima via pull (tidak ada nilai dari server).
 * updated_by_user_id null sebelum edit pertama. Keduanya adalah logical reference, bukan FK.
 */
data class Child(
    val childId: String,
    val name: String,
    val dateOfBirth: String,
    val gender: Gender,
    val address: String,
    val assignedRegionCode: String,
    val recordStatus: String, // "ACTIVE" atau "INACTIVE" — domain tidak perlu enum terpisah
    val createdByUserId: String?,
    val updatedByUserId: String?,
    val createdAt: String,
    val updatedAt: String,
    val syncStatus: String, // "PENDING", "SYNCING", "SYNCED", "FAILED"
    val syncAttemptCount: Int,
    val lastSyncError: String?,
    val syncedAt: String?,
    val pendingChangeId: String?,
    val serverVersion: Long? = null,
)
