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
