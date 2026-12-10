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
- **[Terbuka]** Perilaku logout dan pergantian akun pada satu perangkat (nasib data yang belum tersinkron).

## 2. Profil Anak

- `child_id` = UUID dibuat aplikasi.
- Field wajib: `name`, `date_of_birth` (`YYYY-MM-DD`), `gender`, `address`.
- `assigned_region_code` diisi dari `local_user.work_region_code`, bukan dari teks alamat.
- Setiap buat atau edit, dalam **satu transaksi**: perbarui data, `updated_at`, `updated_by_user_id`, set `sync_status = PENDING`, buat `pending_change_id` baru.
- `record_status` ditentukan server. Aplikasi tidak pernah mengubahnya sendiri.
- Profil `INACTIVE`: riwayat tetap bisa dilihat, skrining baru ditolak.
- Last-write-wins, tanpa penggabungan konflik.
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

`PENDING` → `SYNCING` → `SYNCED` atau `FAILED`. Profil dan skrining punya status masing-masing.

- `ACCEPTED`, `ALREADY_RECEIVED` → `SYNCED`, apa pun `processing_status`-nya.
- `REJECTED`, `CONFLICT` → `FAILED`, simpan `error_code` (atau `CONFLICT` jika kosong) di `last_sync_error`. Tidak di-retry otomatis.
- Gagal sementara (jaringan, timeout, `5xx`) → `PENDING`, tambah `sync_attempt_count`, retry dengan jeda bertahap, maks 5 kali, lalu `FAILED` dengan `last_sync_error = RETRY_EXHAUSTED`.
- Sinkronisasi manual atas data yang gagal karena retry habis: reset `sync_attempt_count`.
- Profil `FAILED` karena ditolak: perbaiki lewat edit → `PENDING`. Skrining yang ditolak permanen tidak bisa diperbaiki.
- Profil `SYNCED` atau `SYNCING` yang diedit kembali menjadi `PENDING`.
- **[Usulan]** Saat aplikasi atau worker mulai, data yang tertinggal di `SYNCING` dikembalikan ke `PENDING`.
- **[Usulan]** `401` dan `403` tidak menambah `sync_attempt_count`; data kembali `PENDING`.

## 7. Pengiriman (Push)

- Maks 50 profil dan 100 skrining per permintaan; sisanya batch berikutnya.
- Cocokkan `change_id` respons dengan `pending_change_id` **sebelum** memproses status. Berbeda = abaikan seluruh respons profil itu.
- Cocok dan sukses: `SYNCED`, kosongkan `pending_change_id`. Cocok dan gagal: `FAILED`, `pending_change_id` dipertahankan.
- **[Usulan]** Skrining dikirim hanya jika profilnya sudah pernah diterima server (`synced_at` tidak null) atau profil itu ada di batch yang sama. Ini mencegah penolakan `CHILD_NOT_FOUND` yang permanen.
- Skrining yang dibuat sebelum profil dinonaktifkan tetap dikirim. Server menolaknya (`CHILD_INACTIVE`) → `FAILED`, data tetap di perangkat.
- Jangan memanggil jaringan di dalam transaksi Room.

## 8. Penarikan (Pull)

- Profil belum ada, atau lokal `SYNCED` → terapkan dari server dengan status `SYNCED`.
- Profil lokal `PENDING`, `SYNCING`, `FAILED` → jangan ditimpa. Simpan di `pending_server_changes` (satu baris per profil, selalu versi terbaru).
- Setelah profil lokal `SYNCED`: ambil **hanya** `record_status` dari baris tertunda, buang isi lainnya, lalu hapus barisnya.
- Simpan `next_cursor` setelah seluruh data halaman diterapkan. Lanjutkan selama `has_more = true`.
- Riwayat skrining tidak ditarik. Instal ulang atau ganti perangkat tidak memulihkan riwayat.

## 9. Privasi

- Jangan menulis data anak, koordinat, kata sandi, atau token ke log.
- Tampilkan informasi privasi (MOB-12, P1). Persetujuan pada penggunaan pertama dicatat di DataStore.

## 10. Skenario Test Wajib

- Sesi: berlaku, tenggang hari ke-7, lewat 7 hari.
- Skrining offline tersimpan dan terbaca setelah aplikasi ditutup.
- Profil `INACTIVE` tidak bisa diskrining.
- Respons dengan `change_id` lama diabaikan.
- Retry berhenti di percobaan ke-5; ID tidak berubah.
- Pull tidak menimpa perubahan lokal.
- GPS tidak tersedia → pilihan manual.
- Hasil ONNX di Android sama dengan hasil Python pada data uji.
