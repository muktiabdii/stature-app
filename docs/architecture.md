# Architecture — Stature (Android)

**Sumber:** Bab 5.1.2.  
**Aturan perilaku:** `domain-rules.md`  
**Skema data:** `data-model.md`  
**Kontrak API:** `api-contract.md`  
**Kontrak model:** `model-contract.md`

**[Usulan]** menandai keputusan teknis yang merupakan pilihan implementasi di luar ketentuan eksplisit Bab 5.

## 1. Prinsip Arsitektur

- Menggunakan Clean Architecture dan MVVM.
- Project menggunakan satu Gradle module, yaitu `:app`.
- Dependency Injection menggunakan Hilt.
- Offline-first: Room menjadi sumber data utama untuk data operasional aplikasi.
- UI membaca data melalui repository dan tidak mengakses API secara langsung.
- Skrining tidak bergantung pada koneksi internet karena inferensi dilakukan secara lokal.
- Implementasi mengikuti pemisahan tanggung jawab antar-layer meskipun seluruh kode berada dalam satu Gradle module.

## 2. Tech Stack

| Bagian | Teknologi |
|---|---|
| Bahasa | Kotlin |
| UI | Jetpack Compose, Material 3 |
| State management | ViewModel, Coroutines, StateFlow |
| Navigasi | Navigation Compose |
| DI | Hilt dengan KSP |
| Database lokal | Room |
| Jaringan | Retrofit, OkHttp, kotlinx.serialization |
| Background task | WorkManager |
| Lokasi | Fused Location Provider |
| Inferensi | ONNX Runtime Android |
| Penyimpanan sesi | DataStore dan Android Keystore |
| Pengujian | Berdasarkan kebutuhan dan risiko |

Versi dependency dikelola melalui `gradle/libs.versions.toml`.

Namespace dan application ID:

```text
com.stature.app
```

Minimum Android SDK:

```text
minSdk = 26
```

## 3. Struktur Package

Seluruh package berada di bawah `com.stature.app`.

```text
com.stature.app/
├── StatureApplication.kt
├── MainActivity.kt
│
├── core/
│   ├── common/
│   │   ├── result/
│   │   ├── extensions/
│   │   └── dispatcher/
│   ├── di/
│   └── ui/
│       ├── theme/
│       └── components/
│
├── domain/
│   ├── model/
│   ├── repository/
│   ├── inference/
│   ├── location/
│   └── usecase/
│
├── data/
│   ├── local/
│   │   ├── database/
│   │   ├── dao/
│   │   └── entity/
│   ├── remote/
│   │   ├── api/
│   │   ├── dto/
│   │   └── interceptor/
│   ├── session/
│   ├── ml/
│   ├── location/
│   ├── sync/
│   ├── mapper/
│   └── repository/
│
├── feature/
│   ├── auth/
│   ├── home/
│   ├── child/
│   ├── screening/
│   ├── history/
│   ├── sync/
│   └── profile/
│
└── navigation/
```

### 3.1 Tanggung Jawab Package

**`core/`**

Berisi komponen dan utilitas yang digunakan bersama oleh beberapa bagian aplikasi.

- `common/`: tipe hasil, extension, dan dispatcher.
- `di/`: konfigurasi serta dependency injection.
- `ui/`: theme, design tokens, dan reusable UI components.

Tidak menempatkan implementasi database, API, DataStore, atau repository di dalam `core/`.

**`domain/`**

Berisi aturan bisnis dan abstraksi inti aplikasi.

- `model/`: model domain.
- `repository/`: kontrak repository.
- `inference/`: kontrak inferensi, misalnya `StuntingClassifier`.
- `location/`: kontrak penyedia lokasi, misalnya `LocationProvider`.
- `usecase/`: operasi bisnis aplikasi.

Domain harus tetap independen dari Android Framework, Compose, Room, Retrofit, ONNX Runtime, dan Hilt.

**`data/`**

Berisi implementasi akses data dan integrasi teknologi eksternal.

- `local/`: database Room, DAO, dan entity.
- `remote/`: API, DTO, dan interceptor.
- `session/`: penyimpanan serta pengelolaan sesi.
- `ml/`: implementasi inferensi menggunakan ONNX Runtime.
- `location/`: implementasi penyedia lokasi.
- `sync/`: pengelolaan sinkronisasi dan worker.
- `mapper/`: konversi DTO/entity ke model domain dan sebaliknya.
- `repository/`: implementasi kontrak repository dari domain.

**`feature/`**

Berisi implementasi presentation layer berdasarkan fitur.

Setiap fitur dapat memiliki Screen, ViewModel, UiState, dan komponen khusus fitur tersebut.

**`navigation/`**

Berisi konfigurasi navigasi aplikasi, route, dan integrasi antar-screen.

## 4. Aturan Dependensi

Arah dependensi utama:

```text
feature ──────→ domain
   │
   └──────────→ core

data ─────────→ domain
  │
  └───────────→ core

navigation ───→ feature
     │
     └────────→ core
```

Ketentuan:

- `domain` tidak bergantung pada `data`, `feature`, atau Android Framework.
- `feature` tidak mengakses implementasi `data` secara langsung.
- `feature` berinteraksi dengan domain melalui use case atau abstraksi domain.
- `data` mengimplementasikan kontrak repository yang didefinisikan di domain.
- Entity Room dan DTO tidak boleh keluar dari data layer. Gunakan mapper ke model domain.
- `core/di` menjadi tempat wiring interface dan implementasinya.
- Jangan menempatkan business logic di Composable atau ViewModel jika logika tersebut merupakan tanggung jawab domain.

## 5. Presentation Layer

Setiap screen mengikuti pola:

- `XxxScreen`: Composable untuk tampilan.
- `XxxViewModel`: mengelola state dan menerima aksi dari UI.
- `XxxUiState`: merepresentasikan state tampilan.

Ketentuan:

- Gunakan `StateFlow<UiState>` untuk state yang diamati UI.
- Terapkan alur state satu arah: ViewModel mengirim state ke UI, UI mengirim aksi ke ViewModel.
- Composable tidak memanggil use case, DAO, atau API secara langsung.
- Teks UI diletakkan di `strings.xml` menggunakan bahasa Indonesia yang mudah dipahami.
- Gunakan komponen bersama dari `core/ui` apabila sesuai.

## 6. Domain Layer

Use case merepresentasikan satu tanggung jawab bisnis.

Contoh:

- `PerformScreeningUseCase`
- `SaveChildUseCase`
- `CheckSessionUseCase`

Ketentuan:

- Validasi bisnis dilakukan pada domain layer, bukan hanya di UI.
- Contoh validasi: status profil `ACTIVE`, rentang umur, sumber lokasi, dan status sesi.
- Kegagalan yang dapat diperkirakan direpresentasikan menggunakan tipe hasil yang jelas, misalnya sealed result.
- Domain tidak mengetahui detail implementasi database, jaringan, atau platform Android.

## 7. Data Layer

- Operasi yang melibatkan beberapa perubahan data harus menggunakan transaksi Room jika diperlukan.
- Jangan melakukan panggilan jaringan di dalam transaksi database.
- Interceptor menangani penambahan token autentikasi.
- Respons `401` dan `403` harus diterjemahkan menjadi status sesi yang sesuai.
- Kegagalan autentikasi tidak boleh menyebabkan penghapusan data lokal.
- Repository bertanggung jawab mengoordinasikan sumber data lokal dan remote sesuai aturan offline-first.

## 8. Alur Skrining

Alur utama skrining:

1. Memeriksa sesi lokal dan status profil anak.
2. Memvalidasi input skrining.
3. Melakukan inferensi menggunakan ONNX Runtime di perangkat.
4. Mengambil lokasi GPS.
5. Jika GPS gagal, menyediakan mekanisme pemilihan wilayah manual sesuai aturan wilayah kerja.
6. Menyimpan hasil skrining ke Room dengan status `PENDING`.
7. Menampilkan hasil hanya setelah penyimpanan lokal berhasil.
8. Menjadwalkan sinkronisasi.

Hasil skrining tidak boleh ditampilkan seolah berhasil apabila inferensi atau penyimpanan lokal gagal.

## 9. Sinkronisasi

- `SyncWorker` menggunakan `@HiltWorker` dan hanya bertugas memanggil `SyncManager`.
- Gunakan unique work agar sinkronisasi otomatis dan manual tidak berjalan bersamaan.
- Sinkronisasi membutuhkan koneksi jaringan.
- Pemicu sinkronisasi meliputi data baru atau perubahan data, aplikasi dibuka, dan aksi manual pengguna.
- Urutan proses:
    1. Reset status `SYNCING` yang tertinggal.
    2. Push data secara batch.
    3. Memperbarui status data lokal.
    4. Pull data dari server.
    5. Menerapkan data yang diterima.
    6. Menyimpan cursor sinkronisasi.
- Retry dihitung per data melalui `sync_attempt_count`, maksimal 5 percobaan.
- Gunakan exponential backoff WorkManager.
- Jangan hanya mengandalkan `runAttemptCount` untuk menghitung percobaan per data.

Detail perilaku sinkronisasi mengikuti `domain-rules.md` dan `api-contract.md`.

## 10. Pengujian

Pengujian menggunakan pendekatan minimal dan berbasis risiko sesuai `AGENTS.md`.

Prioritas validasi:

- Build dan lint pada setiap perubahan yang relevan.
- Pengujian fungsional manual pada milestone.
- Automated test untuk logika yang kompleks atau berisiko tinggi.
- Pemeriksaan khusus untuk alur skrining, penyimpanan lokal, inferensi ONNX, autentikasi, dan sinkronisasi apabila diperlukan.

Tidak diwajibkan membuat unit test untuk setiap use case atau fungsi.

Test yang sudah ada tetap dipertahankan. Detail skenario pengujian mengikuti `domain-rules.md` bagian 10.

## 11. Batasan Arsitektur

- Aplikasi harus dapat melakukan skrining tanpa koneksi internet.
- Inferensi dilakukan sepenuhnya pada perangkat Android.
- Data skrining yang sudah tersimpan tidak boleh diubah atau dihapus secara tidak sah.
- Jangan menggunakan migrasi Room destruktif.
- Jangan mencatat data pribadi anak, koordinat, token, atau kata sandi ke log.
- Perubahan kontrak API, data model, atau model ONNX harus mengikuti dokumen kontrak masing-masing.
