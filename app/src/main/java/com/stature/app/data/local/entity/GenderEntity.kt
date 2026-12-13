package com.stature.app.data.local.entity

/**
 * Representasi jenis kelamin untuk layer data (Room).
 *
 * Enum ini paralel dengan domain model [com.stature.app.domain.model.Gender]
 * dan dijaga tetap terpisah agar domain layer tidak bergantung pada Room.
 * Konversi antara keduanya dilakukan di mapper layer.
 *
 * Nilai string yang disimpan ke kolom Room: "MALE" / "FEMALE".
 */
enum class GenderEntity {
    MALE,
    FEMALE,
}
