# Architecture — Stature (Android)

Sumber: Bab 5.1.2. Aturan perilaku: `domain-rules.md`; skema: `data-model.md`; endpoint: `api-contract.md`; model: `model-contract.md`.
**[Usulan]** = pilihan di luar Bab 5, boleh diubah sebelum implementasi.

## Prinsip
- Clean Architecture + MVVM, satu modul `:app`, DI dengan Hilt.
- Offline-first: Room adalah sumber data utama. UI membaca dari Room, tidak langsung dari API.
- Skrining tidak pernah bergantung pada jaringan.

## Stack
| Bagian | Pilihan |
|---|---|
| UI | Kotlin, Jetpack Compose, Material 3 |
| State | ViewModel, Coroutines, StateFlow |
| Navigasi | Navigation Compose **[Usulan]** |
| DI | Hilt (KSP) |
| Database | Room |
| Jaringan | Retrofit, OkHttp, kotlinx.serialization **[Usulan]** |
| Latar belakang | WorkManager |
| Lokasi | Fused Location Provider |
| Inferensi | ONNX Runtime Android |
| Sesi | DataStore, token dienkripsi dengan Android Keystore **[Usulan]** |
| Test | JUnit, MockK, Turbine, Compose UI Test **[Usulan]** |

Versi dikelola di `gradle/libs.versions.toml`. **[Terbuka]** `minSdk`.

## Struktur Package
```
stature/
├── core/            (util, dispatcher, tipe hasil, waktu)
├── domain/
│   ├── model/
│   ├── repository/  (interface)
│   ├── inference/   (interface StuntingClassifier)
│   ├── location/    (interface LocationProvider)
│   └── usecase/
├── data/
│   ├── local/       (database, dao, entity)
│   ├── remote/      (api, dto, interceptor)
│   ├── session/
│   ├── inference/   (implementasi ONNX)
│   ├── location/
│   ├── sync/        (SyncManager, SyncWorker)
│   ├── mapper/
│   └── repository/
├── presentation/
│   ├── theme/
│   ├── component/
│   ├── navigation/
│   └── auth/ children/ screening/ history/ sync/
└── di/
```

## Aturan Dependensi
`presentation → domain ← data`
- `domain` Kotlin murni: tanpa Android, Compose, Room, Retrofit, ONNX. Hanya `javax.inject` yang boleh.
- `presentation` tidak mengimpor apa pun dari `data`.
- Entity Room dan DTO tidak keluar dari `data`; petakan ke model domain.
- `di/` menghubungkan interface dengan implementasi.

## Presentasi
- Per layar: `XxxScreen`, `XxxViewModel`, `XxxUiState`.
- State satu arah: `StateFlow<UiState>` ke UI, aksi dari UI ke ViewModel.
- Composable tidak memanggil use case, DAO, atau API.
- Teks di `strings.xml`, bahasa Indonesia awam.

## Domain
- Satu use case satu tugas, mis. `PerformScreeningUseCase`, `SaveChildUseCase`, `CheckSessionUseCase`.
- Validasi bisnis (profil `ACTIVE`, rentang umur, sumber lokasi, sesi) ada di sini, bukan hanya di UI.
- Kegagalan yang diperkirakan dikembalikan sebagai tipe hasil (sealed), bukan exception ke UI.

## Data
- Operasi yang menyentuh beberapa tulisan (edit profil, terapkan halaman pull) memakai transaksi Room.
- Tidak ada panggilan jaringan di dalam transaksi.
- Interceptor menambahkan token. `401`/`403` diteruskan sebagai status sesi, tidak menghapus data lokal.

## Alur Skrining
1. Cek sesi lokal dan status profil.
2. Validasi input.
3. Inferensi ONNX.
4. Ambil GPS; jika gagal, minta pilihan wilayah manual.
5. Simpan ke Room dengan `PENDING`.
6. Tampilkan hasil setelah simpan berhasil.
7. Jadwalkan sinkronisasi.

## Sinkronisasi
- `SyncWorker` (`@HiltWorker`) hanya memanggil `SyncManager`.
- Unique work agar tidak ada dua sinkronisasi bersamaan, termasuk antara otomatis dan manual.
- Syarat: ada jaringan. Pemicu: data baru atau diubah, aplikasi dibuka, tombol manual.
- Urutan: reset `SYNCING` tertinggal **[Usulan]** → push per batch → perbarui status → pull → terapkan data tertunda → simpan cursor.
- Retry dihitung per data lewat `sync_attempt_count` (maks 5), dengan backoff eksponensial WorkManager. Jangan hanya mengandalkan `runAttemptCount`.

## Pengujian
- Unit test: use case, `SyncManager`, mapper.
- Instrumentasi: DAO, konsistensi ONNX.
- UI test: alur skrining.
- Skenario wajib ada di `domain-rules.md` bagian 10.
