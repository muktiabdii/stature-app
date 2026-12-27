# Data Model — Stature (Room)

Sumber: Bab 5.3.1. Aturan perilaku: `docs/domain-rules.md`. Payload: `docs/api-contract.md`.
**[Usulan]** = tambahan di luar Bab 5, perlu disetujui.

## Konvensi
- UUID, waktu (ISO 8601 UTC), tanggal (`YYYY-MM-DD`), dan enum disimpan sebagai `TEXT`.
- Semua foreign key `ON DELETE RESTRICT`; penegakan FK aktif.
- Tidak ada hapus fisik profil atau skrining.
- Jangan memakai migrasi destruktif; data yang belum tersinkron bisa hilang.

## Enum
| Nama | Nilai |
|---|---|
| gender | `MALE`, `FEMALE` |
| classification | `SEVERELY_STUNTED`, `STUNTED`, `NORMAL`, `TALL` |
| location_source | `GPS`, `MANUAL` |
| record_status | `ACTIVE`, `INACTIVE` |
| sync_status | `PENDING`, `SYNCING`, `SYNCED`, `FAILED`, `CONFLICT` |
| region_level | `PROVINCE`, `REGENCY`, `DISTRICT`, `VILLAGE` |

## children
| Kolom | Tipe | Constraint |
|---|---|---|
| child_id | TEXT | PK |
| name | TEXT | NOT NULL |
| date_of_birth | TEXT | NOT NULL |
| gender | TEXT | NOT NULL |
| address | TEXT | NOT NULL |
| assigned_region_code | TEXT | NOT NULL, FK administrative_regions |
| record_status | TEXT | NOT NULL |
| created_by_user_id | TEXT | NOT NULL (lihat Celah 2) |
| updated_by_user_id | TEXT | NULL |
| created_at | TEXT | NOT NULL |
| updated_at | TEXT | NOT NULL |
| sync_status | TEXT | NOT NULL |
| sync_attempt_count | INTEGER | NOT NULL DEFAULT 0 |
| last_sync_error | TEXT | NULL |
| synced_at | TEXT | NULL |
| pending_change_id | TEXT | NULL |
| server_version | INTEGER | NULL DEFAULT NULL (0L: baru lokal; >=1L: versi server; null: data lama) |

Indeks: `sync_status`, `assigned_region_code`.

## screenings
| Kolom | Tipe | Constraint |
|---|---|---|
| screening_id | TEXT | PK |
| child_id | TEXT | NOT NULL, FK children |
| created_by_user_id | TEXT | NOT NULL |
| age_months | INTEGER | NOT NULL, 0–60 |
| gender | TEXT | NOT NULL (snapshot) |
| height_cm | REAL | NOT NULL, > 0 |
| classification | TEXT | NOT NULL |
| screened_at | TEXT | NOT NULL |
| location_source | TEXT | NOT NULL |
| latitude | REAL | NULL, wajib jika GPS |
| longitude | REAL | NULL, wajib jika GPS |
| manual_region_code | TEXT | NULL, FK, wajib jika MANUAL |
| created_at | TEXT | NOT NULL |
| sync_status | TEXT | NOT NULL |
| sync_attempt_count | INTEGER | NOT NULL DEFAULT 0 |
| last_sync_error | TEXT | NULL |
| synced_at | TEXT | NULL |

Indeks: `child_id`, `screened_at`, `sync_status`. Tidak ada operasi update selain kolom sinkronisasi.
Validasi rentang dan kombinasi lokasi dilakukan di domain layer.

## administrative_regions
| Kolom | Tipe | Constraint |
|---|---|---|
| region_code | TEXT | PK |
| region_name | TEXT | NOT NULL |
| region_level | TEXT | NOT NULL |
| parent_code | TEXT | NULL (provinsi), FK ke tabel ini |

Indeks: `parent_code`, `region_level`. Tanpa geometri. Simpan induk lebih dulu.

## local_user
| Kolom | Tipe | Constraint |
|---|---|---|
| user_id | TEXT | PK |
| work_region_code | TEXT | NOT NULL, FK |
| last_login_at | TEXT | NULL |
| name | TEXT | NULL (nama Nakes dari respons login; ditambahkan di skema v3, NULL untuk sesi lama sampai login ulang) |
| email | TEXT | NULL (email Nakes dari respons login; ditambahkan di skema v4, NULL untuk sesi lama sampai login ulang) |

Token dan `expires_at` tidak disimpan di tabel ini; pakai penyimpanan aman.

## sync_state
| Kolom | Tipe | Constraint |
|---|---|---|
| sync_key | TEXT | PK: `CHILDREN`, `ADMINISTRATIVE_REGIONS` |
| pull_cursor | TEXT | NULL (cursor atau versi wilayah) |
| last_successful_sync_at | TEXT | NULL |

## pending_server_changes
| Kolom | Tipe | Constraint |
|---|---|---|
| child_id | TEXT | PK, FK children |
| name, date_of_birth, gender, address | TEXT | NOT NULL |
| record_status | TEXT | NOT NULL |
| server_updated_at | TEXT | NOT NULL |
| received_at | TEXT | NOT NULL |
| server_version | INTEGER | NULL DEFAULT NULL (positif Long versi snapshot server) |

## Migrasi Database Room (v1 → v2)
Database `StatureDatabase` ditingkatkan dari versi 1 ke versi 2 menggunakan migrasi eksplisit non-destruktif `MIGRATION_1_2`:
- `ALTER TABLE children ADD COLUMN server_version INTEGER DEFAULT NULL`
- `ALTER TABLE pending_server_changes ADD COLUMN server_version INTEGER DEFAULT NULL`

Migrasi ini mempertahankan seluruh data lokal dan menjamin data yang belum tersinkronisasi tidak hilang.

## last_sync_error
Berlaku untuk `children` dan `screenings`. Simpan kode, bukan pesan: `error_code` server, `CONFLICT`, `VERSION_CONFLICT`, `BASE_VERSION_REQUIRED`, `IDEMPOTENCY_CONFLICT`, `FORBIDDEN_REGION`, atau `RETRY_EXHAUSTED` (percobaan otomatis habis). Teks untuk pengguna dipetakan di UI. Persetujuan privasi disimpan di DataStore, bukan Room.

## Relasi
- `children` 1 — N `screenings`
- `children` 1 — 0..1 `pending_server_changes`
- `administrative_regions` 1 — N dirinya sendiri, `children`, `local_user`, `screenings`
- `created_by_user_id` dan `updated_by_user_id` bukan FK.

## Celah yang Harus Diputuskan Sebelum Implementasi
Respons pull hanya berisi `child_id, name, date_of_birth, gender, address, record_status, updated_at`, sedangkan `children` mewajibkan kolom lain.

1. `assigned_region_code`: isi dari `local_user.work_region_code`.
2. `created_by_user_id`: tidak bisa diketahui. jadikan NULL, atau backend menambahkannya di respons pull.
3. `created_at`: isi dengan `updated_at` dari server saat pertama diterima.

Kolom sinkron untuk profil hasil pull: `SYNCED`, `synced_at` = waktu diterima, `pending_change_id` = NULL.
`synced_at` harus terisi karena menjadi syarat pengiriman skrining.
