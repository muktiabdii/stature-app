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
│   │   ├── dispatcher/
│   │   └── util/             # ConnectivityObserver, DateTimeUtils, dll.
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
│   ├── sync/                 # SyncTrigger interface
│   └── usecase/
│
├── data/
│   ├── local/
│   │   ├── database/         # StatureDatabase (v2 + MIGRATION_1_2)
│   │   ├── dao/
│   │   └── entity/
│   ├── remote/
│   │   ├── api/
│   │   ├── dto/
│   │   └── interceptor/
│   ├── session/
│   ├── ml/
│   ├── location/
│   ├── sync/                 # SyncManager, SyncWorker, SyncScheduler, SyncStatusObserver
│   ├── mapper/
│   └── repository/
│
├── feature/
│   ├── auth/
│   ├── home/
│   ├── child/
│   ├── screening/
│   ├── history/
│   ├── sync/                 # SyncScreen, SyncViewModel, SyncUiState
│   │   └── conflict/         # ConflictResolutionScreen, ConflictResolutionViewModel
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

- Database Room menggunakan skema versi 2 dengan migrasi eksplisit `MIGRATION_1_2` untuk menambahkan kolom `server_version INTEGER DEFAULT NULL` pada tabel `children` dan `pending_server_changes` tanpa migrasi destruktif.
- Operasi yang melibatkan beberapa perubahan data (seperti penyelesaian konflik dan penerapan data pull) wajib menggunakan transaksi Room (`database.withTransaction`).
- Jangan melakukan panggilan jaringan di dalam transaksi database.
- Interceptor menangani penambahan token autentikasi. Endpoint `/sync/*` **wajib** membawa `SessionRequestTag` in-memory; request sync tanpa tag maupun sesi yang tidak valid (`userId == null`, transisi aktif, korupsi, generasi berbeda, atau kedaluwarsa) ditolak dengan `SessionInvalidatedException`. Endpoint `/auth/login` tidak pernah mengirim header `Authorization` lama.
- `SecureTokenStorage` mengimplementasikan `SessionStorage` dengan synchronous `commit()` untuk `session_generation`, `session_user_id`, `session_transition_state` (`IDLE` / `LOGIN_IN_PROGRESS` / `LOGOUT_IN_PROGRESS` / `ACCOUNT_SWITCH_IN_PROGRESS` / `REGION_CHANGE_IN_PROGRESS`), `session_transition_phase` (`NONE` / `CLEANUP_PENDING` / `CLEANUP_COMMITTED` / `CREDENTIALS_STAGED`), durable ownership (`data_owner_state`, `last_data_owner_user_id`), serta metadata wilayah kerja (`last_work_region_code`, `work_region_mismatch`). Read path bebas disk write; korupsi ditandai melalui `hasCorruptedCredentials` dan diinvalidasi secara eksplisit pada dispatcher IO tanpa menghapus ownership.
- **Lock Ordering (ketat, tidak pernah ditahan saat HTTP, ONNX, GPS, maupun cancellation WorkManager):**
  1. `AuthRepositoryImpl.transitionMutex` (serialisasi login/logout/account-switch/region-change/recovery)
  2. `SyncManager.syncMutex` (serialisasi siklus sinkronisasi)
  3. `SessionCommitBarrier` / `SessionCommitGate` (shared non-network DB-commit barrier untuk transisi sesi, commit DB sinkronisasi, mutasi lokal `CreateChild`/`EditChild`/`PerformScreening`/`ResolveChildConflict`, dan retry manual)
  4. `Room database.withTransaction`
  5. `SecureTokenStorage.lock` (in-memory + SharedPreferences lokal)
- Catatan keterbatasan platform: pada `SharedPreferencesImpl.commit()`, map in-memory dapat berubah sebelum hasil tulis disk dikembalikan `false`. Oleh karena itu kegagalan `commit()` selalu ditangani secara fail-closed (`LOGOUT_IN_PROGRESS` / penolakan aktivasi sesi).
- Respons `401` dan `403` harus diterjemahkan menjadi status sesi yang sesuai.
- Kegagalan autentikasi atau logout tidak boleh menyebabkan penghapusan data operasional lokal (`children`, `screenings`, `pending_server_changes`, `sync_state`, `administrative_regions`).
- Mutasi push/recovery pada `ChildDao` dan `ScreeningDao` bersifat kondisional berdasarkan status `SYNCING` (dan `pending_change_id` untuk profil anak); zero affected rows diperlakukan sebagai stale no-op.
- Repository bertanggung jawab mengoordinasikan sumber data lokal dan remote sesuai aturan offline-first.
- Kebijakan *backend-assisted legacy recovery* untuk `DataOwnershipState.UNVERIFIED` dan resolusi server-side atas data unsynced wilayah lama pasca-perubahan otorisasi dicatat sebagai pengembangan masa depan (saat ini fail-closed).
- `CheckOperationalSyncPrerequisiteUseCase` menjadi sumber tunggal syarat operational sync (`SessionStatus.Active`, privacy consent per akun di `UserPreferencesStorage`, kecocokan record wilayah non-placeholder aktif via `findValidAdministrativeRegion`, dan `!hasWorkRegionMismatch`) yang ditegakkan pada `AppEntryViewModel`, `SyncManager`, dan `SyncWorker`. `SyncAdministrativeRegionsUseCase` mengabaikan retained `ADMINISTRATIVE_REGIONS` cursor (`version = null`) selama wilayah akun aktif belum valid, menjalankan validasi ulang sesi + transaksi Room atomik (`regionDao.upsertAll` & `syncStateDao.upsert`) di dalam `SessionCommitGate` (OF23; HTTP tetap di luar gate), dan `RegionSetupViewModel` memakai predicate validitas yang sama. Saat `work_region_mismatch` aktif, `AppEntryViewModel` mengarahkan ke layar fail-closed `WorkRegionMismatch` (blokir baca & mutasi wilayah lama; logout aman tetap tersedia).
- **Status Checkpoint 7.2 (`COMPLETE`):** Seluruh `15/15` test cases (`399/399` manual checks, `187/187` unit tests / `23` suites, `16/16` visual checks, lint `0` errors / `70` existing warnings, `0` open blocker) dan resolusi `OF-01` s.d. `OF23.1` telah ditutup; matriks penerimaan lengkap dan keterbatasan pengujian terdokumentasi di `docs/domain-rules.md` §1.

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

## 9. Sinkronisasi & Optimistic Concurrency Control (OCC)

- `SyncWorker` menggunakan `@HiltWorker`, memeriksa `CheckSessionUseCase` (`SessionStatus.Active` saja) sebagai *defense-in-depth* sebelum memanggil `SyncManager`, sehingga pekerjaan WorkManager yang sudah terjadwal tidak mengakses API saat `OfflineGracePeriod`, `Expired`, `Unauthenticated`, atau `LOGOUT_IN_PROGRESS`.
- `SyncManager` menggunakan `Mutex.tryLock()` untuk menjamin hanya satu siklus sinkronisasi yang berjalan pada satu waktu, mencegah eksekusi paralel antara WorkManager (periodik/one-time) dan pemicu manual dari UI.
- Sebelum menjalankan push/pull, `SyncManager` memvalidasi sesi `Active` dan menangkap `SessionAuthContext` (`generation`, `userId`) immutable; konteks diverifikasi ulang sebelum menerapkan respons atau memajukan cursor di Room.
- Observasi konektivitas dikelola oleh `ConnectivityObserver` (`CONNECTIVITY_SERVICE`), sedangkan pemantauan status WorkManager dilakukan via `SyncStatusObserver`.
- Urutan proses sinkronisasi:
    1. **Reset `SYNCING` tertinggal**: Mengembalikan entitas `SYNCING` ke `PENDING` (tanpa menyentuh `CONFLICT` atau `FAILED`).
    2. **Push Data**: Mengirim profil `PENDING` dengan `base_version` dan skrining `PENDING` via `PushSyncUseCase`.
    3. **Proses Pending Server Changes**: Menerapkan `record_status` dari server untuk profil lokal yang berstatus `SYNCED`.
    4. **Pull Data**: Menarik profil dari server via `PullSyncUseCase` dengan cursor pagination.
    5. **Penyimpanan Cursor**: Menyimpan `next_cursor` di `sync_state`.
- **Aturan Retry**:
    - Retry dihitung per entitas melalui `sync_attempt_count`, maksimal 5 kali percobaan untuk kesalahan sementara (seperti `SERVER_ERROR` atau timeout jaringan).
    - Setelah 5 kali percobaan, status berubah menjadi `FAILED` dengan `last_sync_error = 'RETRY_EXHAUSTED'`.
- **Aturan OCC & Resolusi Konflik**:
    - Profil anak memiliki `server_version` (`0L` untuk profil baru lokal, positif untuk versi server, `null` untuk data lama).
    - Jika server mengembalikan `VERSION_CONFLICT` atau `BASE_VERSION_REQUIRED` saat push, atau terdapat perubahan server saat pull pada profil lokal `PENDING`/`SYNCING`/`FAILED`/`CONFLICT`, snapshot server disimpan ke `pending_server_changes` dan profil lokal diubah menjadi `CONFLICT` secara atomik via `saveConflictSnapshotAndMarkConflict()`.
    - Profil `CONFLICT` tidak di-push atau di-retry otomatis.
    - Nakes menyelesaikan konflik secara manual di layar `ConflictResolutionScreen` dengan dua opsi:
      - **Opsi A (Gunakan Data Server)**: Menerapkan data server, set status `SYNCED`, update `server_version`, dan hapus snapshot.
      - **Opsi B (Pertahankan Data Lokal)**: Mempertahankan editan lokal, menjadikan `server_version` snapshot sebagai `base_version` baru, buat `pending_change_id` baru, set status `PENDING`, dan hapus snapshot.
- Pemrosesan skrining berjalan independen dari profil anak. Hasil `QUEUE_ENQUEUE_FAILED` pada skrining diperlakukan sebagai penerimaan sukses (`receipt_status = ACCEPTED`) dan tidak menggagalkan profil anak.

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
