# API Contract — Stature (Android)

Hanya endpoint yang dipakai aplikasi Nakes. Aturan perilaku: `docs/domain-rules.md`. Sumber: kontrak backend. Jika berubah, perbarui keduanya bersamaan.

## Konvensi

| Hal | Ketentuan |
|---|---|
| Prefiks | `/api/v1` (base URL dari konfigurasi build) |
| Format | JSON, `Content-Type: application/json` |
| Auth | `Authorization: Bearer <access_token>`, kecuali login |
| ID | UUID |
| Field | `snake_case` |
| Waktu | ISO 8601 UTC; tanggal lahir `YYYY-MM-DD` |

Enum: `gender` = `MALE|FEMALE`; `classification` = `SEVERELY_STUNTED|STUNTED|NORMAL|TALL`; `location_source` = `GPS|MANUAL`; `record_status` = `ACTIVE|INACTIVE`; `region_level` = `PROVINCE|REGENCY|DISTRICT|VILLAGE`; `receipt_status` = `ACCEPTED|ALREADY_RECEIVED|REJECTED|CONFLICT`; `processing_status` = `NOT_REQUIRED|PENDING|PROCESSING|COMPLETED|FAILED`.

Error tingkat permintaan:

```json
{ "message": "Pesan error", "statusCode": 401 }
```

| HTTP | Kondisi | Penanganan aplikasi |
|---|---|---|
| `200` | Sukses | Proses respons |
| `400` | Struktur salah / batas batch | Jangan kirim ulang apa adanya |
| `401` | Token tidak ada / kedaluwarsa (pada login: kredensial salah) | Minta login ulang |
| `403` | Akun nonaktif / tidak berwenang | Hentikan sync, tampilkan info akses |
| `5xx` | Gangguan server | Pertahankan data, retry (maks 5) |

## POST `/auth/login`

```json
{ "email": "nakes@example.com", "password": "..." }
```

`200`:

```json
{
  "data": {
    "access_token": "<jwt>",
    "expires_at": "2026-11-12T13:30:00Z",
    "user": {
      "user_id": "uuid",
      "name": "Siti Rahma",
      "email": "nakes@example.com",
      "role": "NAKES",
      "work_region_code": "3573010001"
    }
  },
  "message": "OK",
  "statusCode": 200
}
```

- Akun `ADMIN` (`work_region_code = null`) tidak boleh masuk ke aplikasi.
- Masa berlaku token dan ada refresh token.

## POST `/sync/push`

Maks 50 profil, 100 skrining. Server memproses profil dulu, tiap entitas independen.

```json
{
  "children": [
    {
      "child_id": "uuid",
      "change_id": "uuid",
      "name": "Budi",
      "date_of_birth": "2024-03-15",
      "gender": "MALE",
      "address": "Jl. Melati No. 3",
      "base_version": 2
    }
  ],
  "screenings": [
    {
      "screening_id": "uuid",
      "child_id": "uuid",
      "age_months": 20,
      "gender": "MALE",
      "height_cm": 78.5,
      "classification": "NORMAL",
      "screened_at": "2026-11-12T03:15:00Z",
      "location_source": "GPS",
      "location": { "latitude": -7.9797, "longitude": 112.6304 }
    }
  ]
}
```

- `base_version`: `0` untuk profil baru lokal, positif untuk versi server yang diketahui, dihilangkan/null untuk data lama.
- `GPS`: kirim `location`, tanpa `manual_region_code`.
- `MANUAL`: kirim `manual_region_code`, tanpa `location`.
- Jangan kirim `created_by_user_id`, `updated_by_user_id`, `assigned_region_code`.

`200`:

```json
{
  "results": {
    "children": [
      {
        "entity_id": "uuid",
        "change_id": "uuid",
        "receipt_status": "ACCEPTED",
        "processing_status": "NOT_REQUIRED",
        "error_code": null,
        "error_message": null,
        "server_version": 3,
        "server_record": null
      }
    ],
    "screenings": [
      {
        "entity_id": "uuid",
        "receipt_status": "ACCEPTED",
        "processing_status": "PENDING",
        "error_code": null,
        "error_message": null
      }
    ]
  }
}
```

- Respons ini **tidak** dibungkus `data`.
- Urutan hasil sama dengan urutan request. `entity_id` bisa `null`, jadi cocokkan juga berdasarkan urutan.
- `change_id` hanya ada pada hasil `children`.
- Respons tidak diterima = belum tersinkron; kirim ulang dengan ID yang sama.

| `error_code` | `receipt_status` | Keterangan & Penanganan Aplikasi |
|---|---|---|
| `VERSION_CONFLICT` | `CONFLICT` | `base_version` tidak cocok dengan versi server. Membawa `server_version` & `server_record`. Disimpan ke `pending_server_changes` dan status lokal menjadi `CONFLICT`. |
| `BASE_VERSION_REQUIRED` | `REJECTED` | Server mewajibkan `base_version`. Membawa `server_record`. Disimpan ke `pending_server_changes` dan status lokal menjadi `CONFLICT`. |
| `IDEMPOTENCY_CONFLICT` | `CONFLICT` | `change_id` sama tetapi isi payload berbeda. Ditolak sebagai `FAILED`. |
| `FORBIDDEN_REGION` | `REJECTED` | Wilayah kerja tidak berwenang. Ditolak sebagai `FAILED`. |
| `CHILD_INACTIVE` | `REJECTED` | Profil anak nonaktif di server. Ditolak sebagai `FAILED`. |
| `CHILD_NOT_FOUND` | `REJECTED` | Profil anak tidak ditemukan di server. Ditolak sebagai `FAILED`. |
| `WORK_REGION_NOT_FOUND` | `REJECTED` | Wilayah kerja tidak ditemukan. Ditolak sebagai `FAILED`. |
| `MANUAL_REGION_MISMATCH` | `REJECTED` | Wilayah manual tidak sesuai wilayah Nakes. |
| `VALIDATION_ERROR` | `REJECTED` | Validasi payload gagal. Ditolak sebagai `FAILED`. |
| `SERVER_ERROR` | `REJECTED` | Kesalahan internal server. Ditangani sebagai gagal sementara (retry maks 5x). |
| `QUEUE_ENQUEUE_FAILED` | `ACCEPTED` | Antrean server gagal enqueue, tetapi penerimaan data diterima (`receipt_status = ACCEPTED`). Skrining tetap ditandai `SYNCED`. |

## GET `/sync/pull?cursor={cursor}`

Tanpa `cursor` = dari awal. Hanya profil di wilayah kerja Nakes.

```json
{
  "data": [
    {
      "child_id": "uuid",
      "name": "Budi",
      "date_of_birth": "2024-03-15",
      "gender": "MALE",
      "address": "Jl. Melati No. 3",
      "record_status": "ACTIVE",
      "updated_at": "2026-11-12T03:10:00Z",
      "server_version": 3
    }
  ],
  "next_cursor": "opaque-string",
  "has_more": false
}
```

`next_cursor` bersifat opak; simpan di `sync_state` setelah halaman diterapkan.

## GET `/reference/regions?version={version}`

Dipanggil saat login pertama dan saat memeriksa pembaruan.

```json
{
  "data": {
    "version": "2026-11-01",
    "regions": [
      { "region_code": "35", "region_name": "Jawa Timur", "region_level": "PROVINCE", "parent_code": null }
    ]
  },
  "message": "OK",
  "statusCode": 200
}
```

- Berisi wilayah kerja Nakes dan wilayah induknya, tanpa geometri.
- `regions: null` = versi sudah terbaru; jangan hapus data lokal.

## Urutan Sinkronisasi

1. Push data yang menunggu.
2. Perbarui status lokal per entitas.
3. Pull profil.
4. Simpan cursor setelah data diterapkan ke Room.
