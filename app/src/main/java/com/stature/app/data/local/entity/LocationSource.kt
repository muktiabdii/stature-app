package com.stature.app.data.local.entity

/**
 * Sumber data lokasi pada skrining.
 *
 * GPS  : latitude dan longitude wajib diisi; manual_region_code null.
 * MANUAL: manual_region_code wajib diisi; latitude dan longitude null.
 *
 * Kombinasi yang sah ditegakkan di domain layer sebelum penyimpanan.
 * Aturan detail di docs/domain-rules.md §5.
 */
enum class LocationSource {
    GPS,
    MANUAL,
}
