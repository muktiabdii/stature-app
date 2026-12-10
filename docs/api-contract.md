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

- Akun `ADMIN` (`work_region_code = null`) tidak boleh masuk ke aplikasi. **[Usulan]**
- **[Terbuka]** Masa berlaku token dan ada tidaknya refresh token.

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
      "address": "Jl. Melati No. 3"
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
        "error_message": null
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

| `error_code` | `receipt_status` |
|---|---|
| `CHILD_INACTIVE` | `REJECTED` |
| `CHILD_NOT_FOUND` | `REJECTED` |
| `WORK_REGION_NOT_FOUND` | `REJECTED` |
| `MANUAL_REGION_MISMATCH` | `REJECTED` |
| `VALIDATION_ERROR` | `REJECTED` |
| `SERVER_ERROR` | `REJECTED` |
| `QUEUE_ENQUEUE_FAILED` | `ACCEPTED` (tetap `SYNCED`) |

- **[Terbuka]** `SERVER_ERROR` bersifat sementara tetapi berstatus `REJECTED`. Usulan: aplikasi memperlakukannya sebagai gagal sementara dan me-retry.
- **[Terbuka]** Kontrak backend menyebut `VALIDATION_FAILED` di satu tempat dan `VALIDATION_ERROR` di tabel. Cek kode backend.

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
      "updated_at": "2026-11-12T03:10:00Z"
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
- **[Terbuka]** Format `region_code`: contoh backend memakai `3573010001` dan juga `35.07.13.2001`. Perlakukan sebagai string apa adanya.

## Urutan Sinkronisasi

1. Push data yang menunggu.
2. Perbarui status lokal per entitas.
3. Pull profil.
4. Simpan cursor setelah data diterapkan ke Room.
