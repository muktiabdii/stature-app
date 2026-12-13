package com.stature.app.data.local.entity

/**
 * Tingkat hierarki wilayah administratif.
 *
 * Urutan hierarki: PROVINCE → REGENCY → DISTRICT → VILLAGE.
 * Wilayah kerja Nakes selalu VILLAGE.
 * Pemilihan wilayah manual pada skrining hanya diizinkan untuk VILLAGE
 * yang berada di bawah wilayah kerja Nakes.
 *
 * Aturan detail di docs/domain-rules.md §5.
 */
enum class RegionLevel {
    PROVINCE,
    REGENCY,
    DISTRICT,
    VILLAGE,
}
