# Domain Rules — Stature (Android)

Aturan domain aplikasi mobile yang tidak boleh dilanggar. Rujukan kebutuhan: `PRD.md`. Bentuk endpoint: `docs/api-contract.md`.
Jika ambigu atau bertentangan, tanyakan ke user. Jangan menebak.

Tanda: **[Usulan]** = belum ada di rancangan/backend, perlu disetujui. **[Terbuka]** = belum diputuskan, jangan diimplementasikan dengan asumsi.

## 1. Autentikasi & Sesi

- Akun Nakes dibuat Admin. Tidak ada pendaftaran mandiri.
- Login pertama wajib online. Setelah sukses: simpan `local_user` (`user_id`, `work_region_code`, `last_login_at`), simpan token dan `expires_at` secara aman, lalu unduh data wilayah.
- Status sesi:

| Kondisi | Fungsi lokal | Akses API |
|---|---|---|
| Token berlaku | Penuh | Ya |
| Token kedaluwarsa ≤ 7 hari | Penuh | Tidak, harus login ulang |
| Token kedaluwarsa > 7 hari | Input profil dan skrining diblokir | Tidak |

- Masa tenggang dihitung sejak `expires_at`, bukan sejak login atau sejak perangkat offline.
- Data lokal tidak dihapus saat sesi berakhir.
- Setelah masa tenggang habis, riwayat tetap bisa dilihat; hanya input dan skrining yang diblokir.

### Kebijakan Logout, Account Switching, & Keamanan Sesi

- **Disetujui (Checkpoint 7.2A):**
  - Model **Single-Active-Owner**: satu `local_user` aktif per perangkat pada satu waktu.
  - Logout online maupun offline selalu diizinkan walaupun terdapat data belum tersinkronisasi; data anak, skrining, antrean, snapshot konflik, metadata sinkronisasi, dan wilayah kerja tetap disimpan lokal.
  - Login kembali dengan akun sama mempertahankan data lokal dan memeriksa perubahan wilayah kerja.
  - Login dengan akun berbeda diblokir selama terdapat data `PENDING`, `SYNCING`, `FAILED`, `CONFLICT`, atau perubahan lokal yang belum tersinkronisasi.
  - Login dengan akun berbeda saat kondisi bersih memerlukan konfirmasi eksplisit sebelum pembersihan cache lokal terkontrol. Data dengan kepemilikan tidak terverifikasi wajib dipertahankan dan tidak diklaim otomatis oleh akun baru.
  - *Privacy consent* berlaku per akun dan tidak diwariskan ke akun berbeda.
- **Diimplementasikan (Checkpoint 7.2B & 7.2B.1):**
  - **Durable data ownership (OF-14):** `data_owner_state` (`NONE`, `OWNED`, `UNVERIFIED`) dan `last_data_owner_user_id` disimpan terpisah dari kredensial sesi aktif dan **tidak pernah dihapus** oleh `clearCredentials()`, `completeLogoutTransition()`, maupun `invalidateCorruptedSession()`. Sebelum `local_user` dihapus saat logout, kepemilikan diamankan (gagal commit = abort). Login memeriksa keberadaan data operasional (`children`, `screenings`, `pending_server_changes`, `sync_state("CHILDREN")`; mengecualikan referensi global `administrative_regions`): akun berbeda diblokir (`AccountSwitchBlocked`), data dengan ownership tak terverifikasi/legacy diblokir (`UnverifiedLegacyData`) tanpa diklaim otomatis.
  - **Fail-closed legacy session (OF-17):** Sesi dengan `session_user_id == null` (atau kredensial korup / transisi `LOGIN_IN_PROGRESS` / `LOGOUT_IN_PROGRESS`) **ditolak** (`SessionStatus.Unauthenticated`) tanpa bypass; autentikasi ulang wajib dan data operasional tetap dipertahankan.
  - **Serialisasi transisi (OF-18):** `AuthRepositoryImpl` menserialisasi `login()`, `logout()`, dan `recoverPendingLogoutIfNeeded()` menggunakan `transitionMutex` pada `dispatchers.io`, menangkap `startGeneration` sebelum HTTP, memakai marker durable `LOGIN_IN_PROGRESS` & `LOGOUT_IN_PROGRESS`, serta conditional rollback (`clearCredentialsIfGeneration`).
  - **Strict session-bound request (OF-15):** Endpoint `/sync/*` wajib membawa `SessionRequestTag` in-memory; `TokenInterceptor` menolak request sync tanpa tag secara fail-closed. `SessionSnapshot.isActiveFor()` tidak memiliki bypass `userId == null`. Read path `SecureTokenStorage` tidak melakukan `commit()`; korupsi ditandai via `hasCorruptedCredentials` dan dibersihkan eksplisit pada dispatcher IO tanpa menghapus ownership. `SyncAdministrativeRegionsUseCase` memvalidasi generasi sesi sebelum menulis `sync_state`.
  - **Shared DB-commit barrier & mutasi kondisional (OF-16):** `SessionCommitBarrier` mengoordinasikan bagian non-network commit database sinkronisasi dan transisi sesi (tidak pernah ditahan saat HTTP maupun cancellation WorkManager). Mutasi push/recovery pada `children`/`screenings` bersifat kondisional terhadap `sync_status = 'SYNCING'` (dan `pending_change_id` untuk profil anak); affected rows `0` diperlakukan sebagai stale no-op.
  - **Urutan logout durable & idempoten:** amankan ownership → commit `LOGOUT_IN_PROGRESS` + naikkan `session_generation` → batalkan background sync (di luar barrier) → hapus `local_user` → hapus kredensial (ownership tetap) → reset marker ke `IDLE`.
  - **Offline grace guard:** sinkronisasi API hanya berjalan pada `SessionStatus.Active` (tidak pada `OfflineGracePeriod`, `Expired`, `Unauthenticated`, atau transisi aktif).
- **Diimplementasikan (Checkpoint 7.2C — Account Switching, Consent, & Region Readiness):**
  - **Account switching blocker (OF-06):** Login akun berbeda diblokir bila terdapat data `PENDING`, `SYNCING`, `FAILED`, `CONFLICT`, atau snapshot `pending_server_changes` (`AccountSwitchBlocked`). Pesan tidak membocorkan identitas/informasi kesehatan akun sebelumnya.
  - **Controlled local cache cleanup (OF-07):** Jika seluruh data akun lama sudah `SYNCED` tanpa snapshot konflik, calon pengguna menerima `AccountSwitchConfirmationRequired` (kredensial calon hanya disimpan di memori, bukan disk). Saat konfirmasi, seluruh prasyarat divalidasi ulang; `ACCOUNT_SWITCH_IN_PROGRESS` dipersist; sync lama dibatalkan di luar barrier; lalu transaksi Room atomik menghapus `pending_server_changes` → `screenings` → `children` → `sync_state("CHILDREN")` → `local_user`. Tabel referensi global `administrative_regions` dan `sync_state("ADMINISTRATIVE_REGIONS")` **dipertahankan**. Tidak pernah menggunakan `clearAllTables()` maupun menghapus data server.
  - **Account switching recovery:** Menggunakan fase durable `session_transition_phase` (`CLEANUP_PENDING`, `CLEANUP_COMMITTED`, `CREDENTIALS_STAGED`) — tidak lagi menebak dari `hasOperationalData()`. Jika `CLEANUP_PENDING` saat gagal/restart, data lama, cursor & ownership dipertahankan. Jika `CLEANUP_COMMITTED`/`CREDENTIALS_STAGED`, sesi lama maupun baru tidak diaktifkan; recovery mereset ke `NONE` & `IDLE` (untuk account switch) atau mempertahankan `OWNED(ownerUserId)` & consent sembari membersihkan metadata wilayah lama (untuk region change).
  - **Privacy consent per akun (OF-12):** Disimpan pada key `privacy_consent_accepted_user_<userId>`. Boolean global legacy tidak diwariskan kepada akun manapun.
  - **Region readiness & operational sync prerequisite (OF-08, OF-10, OF22, OF23):** `CheckOperationalSyncPrerequisiteUseCase` mewajibkan sesi `Active`, privacy consent per akun, ketersediaan record wilayah non-placeholder yang cocok dengan `work_region_code` pengguna aktif (`findValidAdministrativeRegion` — bukan `regionCount > 1`), dan `!hasWorkRegionMismatch`. `SyncAdministrativeRegionsUseCase` mengirim `version = null` selama wilayah akun aktif belum valid agar retained cursor akun/wilayah lama tidak memicu respons `upToDate = true` yang menutupi placeholder, serta melakukan validasi ulang sesi + commit atomik (`administrative_regions` & `sync_state("ADMINISTRATIVE_REGIONS")`) di dalam `SessionCommitGate` sehingga respons stale tidak memodifikasi DB setelah transisi sesi. `RegionSetupViewModel` memakai helper validitas yang sama sehingga `RegionSetupStatus.Success` tidak pernah tampil bila wilayah aktif masih missing/placeholder atau sesi telah berubah. Ditegakkan di `AppEntryViewModel`, `SyncManager`, dan `SyncWorker`.
- **Diimplementasikan (Checkpoint 7.2C.1 — Controlled Work Region Transition & Concurrent Mutation Safety):**
  - **Transisi `work_region_code` akun sama (OF-19):**
    - *Wilayah tidak berubah* (termasuk jika backend mengembalikan user ke wilayah asal): seluruh data, cursor, `sync_attempt_count`, conflict snapshot, dan consent dipertahankan; `work_region_mismatch` dibersihkan.
    - *Berubah tanpa baris operasional* (`children == 0`, `screenings == 0`, `pending_server_changes == 0`): membedakan DB kosong vs cursor-only `sync_state("CHILDREN")`; bila ada cursor lama, cursor dihapus tanpa menyentuh `administrative_regions`, ownership, maupun consent, lalu `last_work_region_code` diperbarui.
    - *Berubah dengan seluruh data `SYNCED` (0 konflik)*: meminta konfirmasi eksplisit in-memory (`WorkRegionChangeConfirmationRequired`). Saat konfirmasi, seluruh prasyarat divalidasi ulang di bawah `transitionMutex` → `SessionCommitBarrier`, sync dibatalkan di luar barrier, lalu transaksi Room atomik membersihkan `pending_server_changes` → `screenings` → `children` → `sync_state("CHILDREN")` dengan **mempertahankan** `local_user`, ownership, consent, dan referensi global `administrative_regions`. Pembatalan mempertahankan seluruh data lama dan tidak membuka akses operasional wilayah baru.
    - *Berubah dengan data unsynced/konflik*: ditolak fail-closed (`WorkRegionChangeBlocked`), `work_region_mismatch = true` dipersist, `last_work_region_code` wilayah lama dan seluruh data dipertahankan tanpa *force transition*.
  - **Read-access & mutation guard saat `work_region_mismatch == true`:** `AppEntryViewModel` mengarahkan sesi ke layar fail-closed `WorkRegionMismatch` (tanpa menampilkan data wilayah lama sebagai wilayah baru; logout aman tetap tersedia tanpa menghapus data lokal). Seluruh mutasi lokal dan operational sync diblokir.
  - **Concurrent local mutation safety (OF-21):** `CreateChildUseCase`, `EditChildUseCase`, `PerformScreeningUseCase`, `ResolveChildConflictUseCase`, serta retry manual (`SyncViewModel.onRetryFailedItemClick`, `ScreeningDetailViewModel.onRetrySyncClick`) menangkap generasi awal, menjalankan proses lama (ONNX/GPS) di luar barrier, lalu melakukan validasi ulang sesi (`generation`, `userId`, `!isTransitionInProgress`, `!hasWorkRegionMismatch`) dan mutasi Room di dalam `SessionCommitGate`. `SyncTrigger` dipanggil di luar gate hanya bila sesi masih `Active`, `!hasWorkRegionMismatch`, dan generasi sama.
- **Keterbatasan / Future Improvement:**
  - **OF-20 (Legacy Ownership `UNVERIFIED`):** Tetap ditahan secara fail-closed tanpa takeover maupun penghapusan; pemulihan kepemilikan data legacy berbasis backend (*backend-assisted legacy recovery*) dicatat sebagai pengembangan masa depan.
  - Data unsynced wilayah lama pasca-perubahan `work_region_code` tidak dapat disinkronisasi menggunakan token wilayah baru karena pembatasan otorisasi server; tetap disimpan lokal secara fail-closed.
  - Riwayat skrining (`screenings`) lokal yang dibersihkan saat *controlled local cache cleanup* (pergantian akun maupun perubahan wilayah kerja) **tidak dapat diunduh kembali** ke perangkat karena `GET /sync/pull` hanya menarik profil anak (§8); data yang sudah diterima server tetap tersimpan di server.
  - Status `SYNCED` hanya membuktikan penerimaan server (*server receipt*) sesuai kontrak API (`docs/api-contract.md`), **bukan** keberhasilan pemrosesan hilir pada e-PPGBM.

#### Status Penutupan Checkpoint 7.2 — `COMPLETE`

- **Ringkasan hasil akhir:** `15/15` test cases **COMPLETE** · `399/399` manual checks **PASS** (`369` TC checks + `30` physical-device smoke/retest checks OF22 & OF23/OF23.1) · `187/187` automated tests **PASS** (`23` suites; `0` failures, `0` errors, `0` skipped) · `16/16` visual verification **PASS** · build sukses · `lintDebug`: `0` errors, `70` existing warnings · open blocker: `0`.

**Final Acceptance Matrix (TC-7.2D-01 s.d. TC-7.2D-15):**

| TC | Skenario | Manual Checks | Evidence Utama | Status |
|---|---|---|---|---|
| `TC-7.2D-01` | Logout Online | `11/11` | Manual + ADB read-only (retensi data, `OWNED`, WorkManager `CANCELLED`) | `COMPLETE` |
| `TC-7.2D-02` | Offline Logout w/ Unsynced Data | `14/14` | Manual + ADB read-only (`1` skrining `PENDING` utuh, `active=0`) | `COMPLETE` |
| `TC-7.2D-03` | Same-account Relogin | `14/14` | Manual + ADB read-only (`4/4 MATCH`, skrining tersinkron `SYNCED`) | `COMPLETE` |
| `TC-7.2D-04` | Different-account Blocker | `12/12` | Manual + ADB read-only (diblokir, `gen` tetap, `local_user=0`) | `COMPLETE` |
| `TC-7.2D-05` | Account Switching Cancellation | `20/20` | Manual + ADB read-only (`15` anak + `1` skrining `SYNCED` utuh) | `COMPLETE` |
| `TC-7.2D-06` | Successful Account Switching | `14/14` | Manual + ADB read-only (controlled cleanup, `CHILDREN` dihapus, region global utuh) | `COMPLETE` |
| `TC-7.2D-07` | Per-account Privacy Consent | `10/10` | Manual + DataStore read-only (`2` entri consent per akun `TRUE`) | `COMPLETE` |
| `TC-7.2D-08` | Region Readiness | `14/14` | Manual + ADB read-only (`Mangunrejo` valid, `0` placeholder, sync aktif) | `COMPLETE` |
| `TC-7.2D-09` | Offline Grace Period | — *(automated)* | Automated lintas layer (`CheckSessionUseCase`, Room, `SyncManager`, `SyncWorker`, ViewModel, navigasi) | `COMPLETE` |
| `TC-7.2D-10` | Work Region Transition (Empty Data) | `42/42` | Manual A/B/C + 3-tahap ADB read-only (`Mangunrejo → Kemiri`) | `COMPLETE` |
| `TC-7.2D-11` | Work Region Transition (Synced Data) | `96/96` | Manual A–E + 5-tahap ADB read-only + SHA-256 retention/cleanup (`Kemiri → Sengguruh`) | `COMPLETE` |
| `TC-7.2D-12` | Work Region Transition (Unsynced Data) | `103/103` | Manual A–F (Tahap E = `8` checks) + ADB read-only A–D & F + `6/6` SHA-256 fingerprints (`Sengguruh → Kemiri [blocked] → Sengguruh [recovered]`) | `COMPLETE` |
| `TC-7.2D-13` | Unknown Legacy Ownership | `7/7` | Manual + ADB read-only (`UNVERIFIED` fail-closed, DB legacy utuh) | `COMPLETE` |
| `TC-7.2D-14` | Interrupted Session Transition & Recovery | — *(automated)* | Automated simulation JVM (`LOGOUT_IN_PROGRESS`, `LOGIN_IN_PROGRESS`, `CLEANUP_PENDING`, `CLEANUP_COMMITTED`, `CREDENTIALS_STAGED`, kredensial korup, legacy `userId=null`) | `COMPLETE` |
| `TC-7.2D-15` | Session Persistence | `12/12` | Manual physical device | `COMPLETE` |

*(Ditambah retest fisik `OF22` = `15/15 PASS` dan smoke test `OF23`/`OF23.1` = `15/15 PASS` → total `399/399` manual checks PASS.)*

**Resolution Status Seluruh Findings:**

| Finding | Ringkasan | Status |
|---|---|---|
| `OF-01`–`OF-03` | Guard validasi sesi pada Home, resolusi konflik, dan retry manual | `CLOSED` |
| `OF-04`, `OF-05`, `OF-09`, `OF-11`, `OF-13` | Pembatalan sync logout, startup/region gating, propagasi `CancellationException`, keamanan siklus sesi | `CLOSED` |
| `OF-06`, `OF-07`, `OF-08`, `OF-10`, `OF-12` | Blocker & controlled cleanup account switching, region readiness, consent per akun | `CLOSED` |
| `OF-14`–`OF-18` | Durable ownership, `SessionRequestTag`, `SessionCommitBarrier`, fail-closed legacy session, `transitionMutex` | `CLOSED` |
| `OF-19`, `OF-21` | Controlled work region transition akun sama & `SessionCommitGate` mutasi lokal konkuren | `CLOSED` |
| `OF-20` | Legacy ownership `UNVERIFIED` fail-closed (*backend-assisted recovery* = future improvement) | `CLOSED` *(kebijakan disetujui)* |
| `OF22` | Scoping cursor master wilayah & penghapusan false region readiness (`version = null` bila wilayah aktif invalid) | `CLOSED` |
| `OF23` & `OF23.1` | Proteksi TOCTOU commit master wilayah (`SessionCommitGate`) & validasi session-bound completion Region Setup | `CLOSED` |

**Keterbatasan Pengujian & Evidence (Wajib Didokumentasikan):**

- **TC-7.2D-14 (Simulasi JVM):** Seluruh pengujian pemulihan transisi sesi (termasuk dua unit test baru `TransitionPhase.CREDENTIALS_STAGED` untuk `ACCOUNT_SWITCH_IN_PROGRESS` dan `REGION_CHANGE_IN_PROGRESS`) menggunakan `FakeSessionStorage` dan Room in-memory di JVM. *Actual OS process death* (`kill -9` / force stop di tengah transaksi), *power loss*, serta *real disk I/O / Android Keystore failure* pada `SecureTokenStorage` **belum diuji pada perangkat fisik**.
- **TC-7.2D-12 (Discrepancy Konektivitas Tahap A–B, Non-Blocker):** Observasi ADB pada Tahap A dan B membaca setting key `airplane_mode_on = 0` dan `mobile_data2 = 1`, berbeda dari pengecekan manual Airplane mode aktif; namun `Active default network: none`, Wi-Fi nonaktif, dan `mDataConnectionState = 0` pada kedua SIM memastikan tidak ada koneksi internet aktual dan skrining tetap `PENDING`.
- **Verifikasi Jaringan & Data Server:** Pengujian perangkat fisik menggunakan snapshot ADB read-only tanpa intercept proxy HTTP; keberadaan data server dan pemrosesan hilir e-PPGBM tidak diverifikasi independen dari aplikasi Android (status `SYNCED` = *server receipt*).
- **Penghapusan Logis SQLite:** Verifikasi *controlled cleanup* (TC-10, TC-11) membuktikan penghapusan logis pada kueri Room/SQLite termasuk WAL, bukan *forensic secure erasure* tingkat byte.

## 2. Profil Anak

- `child_id` = UUID dibuat aplikasi.
- Field wajib: `name`, `date_of_birth` (`YYYY-MM-DD`), `gender`, `address`.
- `assigned_region_code` diisi dari `local_user.work_region_code`, bukan dari teks alamat.
- `server_version` mengendalikan skema Optimistic Concurrency Control (OCC):
  - `0L`: Profil baru lokal yang belum pernah tersinkronisasi ke server.
  - Positif (`>= 1L`): Versi server snapshot/profile yang diketahui.
  - `null`: Versi server belum diketahui (data lama pasca-migrasi Room v1→v2).
- Setiap pembuatan profil baru lokal: `server_version = 0L`, `sync_status = PENDING`, `pending_change_id = UUID baru`.
- Setiap edit profil lokal: perbarui data form, `updated_at`, `updated_by_user_id`, set `sync_status = PENDING`, hasilkan `pending_change_id` baru (UUID), dan **mempertahankan `server_version` eksisting** (menjadi `base_version` untuk push berikutnya).
- `record_status` ditentukan server. Aplikasi tidak pernah mengubahnya sendiri.
- Profil `INACTIVE`: riwayat tetap bisa dilihat, skrining baru ditolak.
- Penyelesaian konflik OCC dilakukan secara eksplisit oleh Nakes (Opsi A/B), tanpa *automatic merge*.
- Tidak ada hapus fisik.

## 3. Skrining

- Hanya untuk profil `ACTIVE`.
- `screening_id` = UUID dibuat aplikasi, sama pada setiap pengiriman ulang.
- `age_months` (0–60) diinput Nakes. Tidak dihitung ulang dari tanggal lahir.
- `height_cm` > 0.
- `gender` disimpan sebagai snapshot pada skrining.
- **Immutable** setelah dibuat. Hanya kelas akhir yang disimpan, tanpa probabilitas.
- Hasil ditampilkan setelah penyimpanan ke Room berhasil. Gagal inferensi atau gagal simpan tidak boleh tampil sebagai sukses.
- Inferensi hanya on-device, tidak pernah memanggil server.

## 4. Inferensi

- Urutan fitur: `[age_months, gender, height_cm]`.
- `gender`: `MALE` = 0, `FEMALE` = 1.
- Kelas: 0 `SEVERELY_STUNTED`, 1 `STUNTED`, 2 `NORMAL`, 3 `TALL`.
- UI memakai bahasa awam dan menyatakan hasil sebagai skrining awal, bukan diagnosis.

## 5. Lokasi

| `location_source` | `latitude`, `longitude` | `manual_region_code` |
|---|---|---|
| `GPS` | wajib | `null` |
| `MANUAL` | `null` | wajib |

- GPS diutamakan. Pilihan manual dipakai jika koordinat tidak tersedia atau izin lokasi ditolak.
- Wilayah manual hanya boleh wilayah kerja Nakes (`VILLAGE`).
- Skrining tidak boleh tersimpan tanpa salah satu sumber lokasi.
- Aplikasi tidak menentukan wilayah dari koordinat. Itu tugas backend.

## 6. Status Sinkronisasi Lokal

`PENDING` → `SYNCING` → `SYNCED`, `FAILED`, atau `CONFLICT`. Profil dan skrining punya status masing-masing.

- `ACCEPTED`, `ALREADY_RECEIVED` → `SYNCED` (membawa `server_version` positif dari server, mengosongkan `pending_change_id`).
- `VERSION_CONFLICT`, `BASE_VERSION_REQUIRED` → simpan `server_record` ke `pending_server_changes` dan ubah status profil lokal menjadi `CONFLICT` secara atomik via `saveConflictSnapshotAndMarkConflict()`. Tidak di-retry otomatis.
- `IDEMPOTENCY_CONFLICT`, `FORBIDDEN_REGION`, dan error bisnis permanen lainnya → `FAILED`, simpan `error_code` di `last_sync_error`. Tidak di-retry otomatis.
- Gagal sementara (jaringan, timeout, `5xx`, `SERVER_ERROR`) → `handleChildTemporaryFailure`: `PENDING`, tambah `sync_attempt_count`, retry dengan jeda bertahap, maks 5 kali, lalu `FAILED` dengan `last_sync_error = RETRY_EXHAUSTED`.
- Sinkronisasi manual atas data yang gagal karena retry habis: reset `sync_attempt_count`.
- Profil `FAILED` karena ditolak: perbaiki lewat edit → `PENDING`. Skrining yang ditolak permanen tidak bisa diperbaiki.
- Profil `SYNCED` atau `SYNCING` yang diedit kembali menjadi `PENDING`.
- Saat aplikasi, worker, atau siklus `SyncManager` mulai, data yang tertinggal di `SYNCING` dikembalikan ke `PENDING` via `resetStuckSyncingData()` (tanpa menyentuh `CONFLICT` atau `FAILED`).
- `401` dan `403` tidak menambah `sync_attempt_count`; data kembali `PENDING`.

## 7. Pengiriman (Push)

- Maks 50 profil dan 100 skrining per permintaan; sisanya batch berikutnya.
- Request push profil menyertakan `base_version` (`0` untuk profil baru, positif untuk versi server yang diketahui, diabaikan jika `null`).
- Cocokkan `change_id` respons dengan `pending_change_id` **sebelum** memproses status. Berbeda = abaikan seluruh respons profil itu.
- Cocok dan sukses: `SYNCED`, perbarui `server_version = childResult.serverVersion`, kosongkan `pending_change_id`. Cocok dan gagal: `FAILED` / `CONFLICT`, `pending_change_id` dipertahankan.
- Skrining yang dibuat sebelum profil dinonaktifkan tetap dikirim. Server menolaknya (`CHILD_INACTIVE`) → `FAILED`, data tetap di perangkat.
- Pemrosesan skrining independen dari profil anak. Hasil `QUEUE_ENQUEUE_FAILED` pada skrining diperlakukan sebagai penerimaan sukses (`receipt_status = ACCEPTED`) dan tidak mengubah status profil anak.
- Jangan memanggil jaringan di dalam transaksi Room.

## 8. Penarikan (Pull)

- Profil belum ada, atau profil lokal berstatus `SYNCED` (termasuk profil lama `server_version == null`) → terapkan dari server dengan status `SYNCED` dan perbarui `server_version = dto.serverVersion`.
- Profil lokal `PENDING`, `SYNCING`, `FAILED`, atau `CONFLICT` → **DILARANG menimpa tabel `children`!** Simpan snapshot ke `pending_server_changes` via `upsertWithSnapshotProtection` (dengan perlindungan versi snapshot) dan set status lokal menjadi `CONFLICT` secara atomik.
- Setelah profil lokal `SYNCED`: ambil **hanya** `record_status` dari baris tertunda, buang isi lainnya, lalu hapus barisnya.
- Simpan `next_cursor` di `sync_state` setelah seluruh data halaman diterapkan. Lanjutkan selama `has_more = true`.
- Riwayat skrining tidak ditarik. Instal ulang atau ganti perangkat tidak memulihkan riwayat.

## 9. Penyelesaian Konflik OCC (Conflict Resolution)

- Konflik diselesaikan secara eksplisit oleh Nakes di `ConflictResolutionScreen` (tanpa *automatic merge*).
- Menampilkan perbandingan 7 field antara data lokal dan snapshot server (`name`, `dateOfBirth`, `gender`, `address`, `recordStatus`, `serverUpdatedAt`, `serverVersion`).
- **Opsi A (Gunakan Data Server / Use Server Data)**:
  - Menerapkan data snapshot dari server ke profil lokal.
  - Set `sync_status = SYNCED`.
  - Update `server_version = snapshot.serverVersion`.
  - `pending_change_id = null`, bersihkan retry/error metadata (`sync_attempt_count = 0`, `last_sync_error = null`).
  - Hapus snapshot dari `pending_server_changes`.
- **Opsi B (Pertahankan Data Lokal / Review and Reapply Local Changes)**:
  - Mempertahankan data profil editan lokal Nakes.
  - Update `server_version = snapshot.serverVersion` (sebagai `base_version` baru untuk request push berikutnya).
  - Hasilkan `pending_change_id` baru (UUID baru).
  - Set `sync_status = PENDING`.
  - Bersihkan retry/error metadata (`sync_attempt_count = 0`, `last_sync_error = null`).
  - Hapus snapshot dari `pending_server_changes`.
- Dieksekusi secara atomik dalam satu transaksi Room DB (`database.withTransaction`).
- Menampilkan dialog konfirmasi eksplisit sebelum eksekusi.
- Mengembalikan `ResolveConflictResult` (`Success`, `ChildNotFound`, `NotInConflict`, `SnapshotNotFound`, `InvalidSnapshot`).

## 10. Privasi

- Jangan menulis data anak, koordinat, kata sandi, atau token ke log.
- Tampilkan informasi privasi (MOB-12, P1). Persetujuan pada penggunaan pertama dicatat di DataStore.

## 11. Skenario Test Wajib

- Sesi: berlaku, tenggang hari ke-7, lewat 7 hari.
- Skrining offline tersimpan dan terbaca setelah aplikasi ditutup.
- Profil `INACTIVE` tidak bisa diskrining.
- Respons dengan `change_id` lama diabaikan.
- Retry berhenti di percobaan ke-5; ID tidak berubah.
- Pull tidak menimpa perubahan lokal PENDING/SYNCING/FAILED/CONFLICT.
- Resolusi konflik Opsi A menerapkan data server dan set SYNCED.
- Resolusi konflik Opsi B mempertahankan data lokal, memperbarui base_version, dan set PENDING.
- GPS tidak tersedia → pilihan manual.
- Hasil ONNX di Android sama dengan hasil Python pada data uji.
