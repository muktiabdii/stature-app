package com.stature.app.data.local.entity

/**
 * Klasifikasi status gizi hasil skrining stunting.
 *
 * Nilai ini adalah snapshot yang disimpan bersama data skrining dan bersifat
 * immutable setelah skrining tersimpan.
 *
 * Pemetaan dari label output model ONNX (Int) ke enum ini dilakukan
 * di data/ml layer menggunakan NutritionalStatus.modelLabel, kemudian
 * dikonversi ke Classification oleh mapper sebelum disimpan ke Room.
 *
 * Aturan detail di docs/domain-rules.md §3 dan §4.
 */
enum class Classification {
    SEVERELY_STUNTED,
    STUNTED,
    NORMAL,
    TALL,
}
