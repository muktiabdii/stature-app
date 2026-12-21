package com.stature.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded

/**
 * Projection Room yang menggabungkan [ScreeningEntity] dengan nama anak (`c.name`).
 */
data class ScreeningWithChildEntity(
    @Embedded val screening: ScreeningEntity,
    @ColumnInfo(name = "child_name") val childName: String,
)
