package com.stature.app.domain.model

/**
 * Status gizi hasil skrining stunting.
 *
 * Urutan dan pemetaan dari label output model (int64):
 *   0 = SEVERELY_STUNTED
 *   1 = STUNTED
 *   2 = NORMAL
 *   3 = TALL
 *
 * Pemetaan label ke enum dilakukan di data/ml layer menggunakan nilai
 * eksplisit [modelLabel], bukan ordinal(), sesuai model-contract.md.
 */
enum class NutritionalStatus(val modelLabel: Int) {
    SEVERELY_STUNTED(0),
    STUNTED(1),
    NORMAL(2),
    TALL(3),
}
