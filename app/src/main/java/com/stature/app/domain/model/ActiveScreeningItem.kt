package com.stature.app.domain.model

/**
 * Model domain item riwayat skrining global yang dilengkapi nama anak.
 */
data class ActiveScreeningItem(
    val screening: Screening,
    val childName: String,
)
