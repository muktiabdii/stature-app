# Stature Design System

**Versi 1.1 · 10 Desember 2026**
**Platform:** Android (Kotlin, Jetpack Compose, Material 3 sebagai basis, token di-override oleh Stature)
**Basis:** PRD v1.2, Skripsi Bab 4 (persyaratan) dan Bab 5 (perancangan), palet *Clinical & Approachable*
**Cakupan:** hanya aplikasi mobile Stature (pengguna: Nakes). StatureMap (web) tidak dicakup.

---

## 1. Prinsip Desain

| # | Prinsip | Artinya di UI |
|---|---------|---------------|
| 1 | **Offline itu normal, bukan error** | Kondisi offline ditampilkan tenang dan informatif. Alur skrining tidak pernah menampilkan layar "tidak ada koneksi" yang memblokir. |
| 2 | **Cepat dipakai di lapangan** | Satu alur utama, sedikit ketukan, target sentuh besar, bisa dioperasikan satu tangan di Posyandu. |
| 3 | **Jelas, tidak menakutkan** | Hasil klasifikasi disajikan netral dan faktual, selalu disertai penegasan bahwa ini alat bantu skrining awal, bukan diagnosis. |
| 4 | **Jujur soal status data** | UI tidak menyatakan berhasil sebelum benar-benar berhasil (inferensi, simpan lokal, kirim). "Terkirim" bukan berarti "selesai diproses". |
| 5 | **Privasi sejak awal** | Data anak tidak muncul di notifikasi, log, atau screenshot yang tidak perlu. Tidak ada foto anak pada ilustrasi. |
| 6 | **Konsisten dan mudah dipelajari** | Pola komponen yang sama di semua layar, mendukung skor SUS yang baik (NFR-USA-01). |

---

## 2. Warna

### 2.1 Palet Inti (dari Abdi)

| Token | Hex | Peran | Catatan penggunaan |
|-------|-----|-------|--------------------|
| `primary` | `#174C5A` Deep Teal | Primary | Navigasi, tombol utama, header, teks tautan penting |
| `secondary` | `#267C78` Teal Green | Secondary | Elemen interaktif, ikon aktif, indikator, tombol tersier |
| `accent` | `#F2A65A` Warm Orange | Accent | Highlight, CTA sekunder, ilustrasi |
| `surfaceTint` | `#DCEFEB` Soft Mint | Surface | Kartu informasi, area sorotan, state terpilih |
| `background` | `#F6F8F7` Off White | Background | Latar utama semua layar |
| `onBackground` | `#263B43` Charcoal | Text | Judul, isi, informasi penting |

### 2.2 Warna Status (dari Abdi) dan Varian Turunan

Warna dasar dari Abdi dipertahankan sebagai **base**. Karena sebagian base tidak cukup kontras sebagai teks atau tombol berlabel putih (lihat 2.5), ditambahkan varian turunan.

| Status | Base | Strong (fill + teks putih) | Container (latar tint) | On-container (teks di tint) | Dipakai untuk |
|--------|------|-----------------|------------|-------------------|---------------|
| Success | `#38856B` | `#2C6B55` | `#E3F2EC` | `#1F4F3F` | Operasi berhasil, data terkirim |
| Warning | `#E8A13B` | tidak ada (lihat catatan) | `#FCF0DA` | `#6B4308` | Perlu perhatian, sinkronisasi menunggu, masa tenggang offline |
| Error | `#D96868` | `#B84545` | `#FBE6E6` | `#8F2F2F` | Kegagalan, sinkronisasi gagal, sesi habis |
| Information | `#6388B8` | `#4A6E9E` | `#E4ECF6` | `#2F4B73` | Informasi tambahan, sedang mengirim |

Catatan Warning: label di atas fill warning selalu memakai **Charcoal** `#263B43`, bukan putih.

### 2.3 Warna Netral (diturunkan dari Charcoal)

| Token | Hex | Penggunaan |
|-------|-----|-----------|
| `surface` | `#FFFFFF` | Field form, kartu daftar interaktif, bottom sheet, dialog (tambahan di luar palet inti, agar field dan daftar kontras terhadap Off White) |
| `textPrimary` | `#263B43` | Teks utama |
| `textSecondary` | `#52666D` | Teks pendukung, placeholder, label sekunder |
| `textDisabled` | `#9AA8AC` | Teks dan ikon nonaktif |
| `outline` | `#C5D3D0` | Border field dan tombol outline |
| `divider` | `#DCE5E3` | Pemisah, border kartu |
| `scrim` | `#263B43` @ 40% | Latar di belakang dialog dan bottom sheet |

### 2.4 Pemetaan Semantik Khusus Stature

**Hasil klasifikasi** (selalu pakai ikon dan label teks, jangan hanya warna)

| Kelas model | Label UI (Indonesia) | Warna | Ikon |
|-------------|----------------------|-------|------|
| `SEVERELY_STUNTED` | Sangat pendek | Error | `error` |
| `STUNTED` | Pendek | Warning | `warning` |
| `NORMAL` | Normal | Success | `check_circle` |
| `TALL` | Tinggi | Information | `info` |

Penjelasan: "Tinggi" memakai Information karena bukan kondisi bahaya dan bukan hasil "baik", hanya kategori berbeda. Label UI memakai istilah baku Indonesia (sangat pendek, pendek). Nama kelas Inggris tampil kecil, miring, di bawah label (misalnya *Severely stunted*) agar selaras dengan istilah di skripsi.

**Status sinkronisasi** (Tabel 5.15)

| Status | Label UI | Warna | Ikon |
|--------|----------|-------|------|
| `PENDING` | Menunggu dikirim | Warning | `schedule` |
| `SYNCING` | Mengirim… | Information | `sync` (berputar) |
| `SYNCED` | Terkirim | Success | `cloud_done` |
| `FAILED` | Gagal dikirim | Error | `cloud_off` atau `sync_problem` |
| `CONFLICT` | Konflik data | Warning | `warning` |

Catatan penting: `SYNCED` hanya berarti server sudah menerima data. Label UI sengaja **"Terkirim"**, bukan "Selesai" atau "Diproses", sesuai NFR-REL-04. `CONFLICT` menandakan perbedaan data lokal dan server yang membutuhkan tindakan manual Nakes.

**Status sesi dan konektivitas** (MOB-02, masa tenggang 7 hari)

| Kondisi | Tampilan | Warna |
|---------|----------|-------|
| Online, sesi valid | Tidak ada banner | none |
| Offline, sesi valid | Chip kecil "Offline" di app bar | Netral/Information |
| Offline, JWT kedaluwarsa, dalam masa tenggang | Banner "Masuk ulang diperlukan dalam N hari" | Warning |
| Masa tenggang habis | Banner + input dan skrining dinonaktifkan; riwayat tetap bisa dilihat | Error |
| Online, JWT kedaluwarsa | Banner "Sesi berakhir" dengan aksi *Masuk Ulang*; sinkronisasi berhenti sampai login. Fungsi lokal mengikuti hitungan masa tenggang | Warning (dalam tenggang), Error (habis) |

**Status profil anak**: `ACTIVE` tanpa badge, `INACTIVE` memakai badge netral abu-teal "Nonaktif".

### 2.5 Kontras (perkiraan hitung manual, verifikasi ulang dengan tool sebelum rilis)

| Kombinasi | Rasio | Hasil |
|-----------|-------|-------|
| Putih di atas `#174C5A` | ~9:1 | Lulus AA/AAA |
| `#263B43` di atas `#F6F8F7` | ~11:1 | Lulus |
| `#52666D` di atas `#F6F8F7` | ~5.7:1 | Lulus AA |
| `#267C78` di atas putih | ~4.9:1 | Lulus AA |
| `#263B43` di atas `#F2A65A` | ~5.8:1 | Lulus AA (putih di atas orange hanya ~2:1, **gagal**) |
| `#263B43` di atas `#E8A13B` | ~5.4:1 | Lulus AA |
| Putih di atas `#38856B` (Success base) | ~4.4:1 | **Hampir**; pakai Strong `#2C6B55` untuk tombol/teks |
| Putih di atas `#D96868` (Error base) | ~3.4:1 | **Gagal** untuk teks kecil; pakai Strong `#B84545` |
| Putih di atas `#6388B8` (Info base) | ~3.7:1 | **Gagal** untuk teks kecil; pakai Strong `#4A6E9E` |
| `#E8A13B` sebagai ikon di atas putih | ~2.2:1 | **Gagal** (<3:1); ikon warning ditaruh di badge terisi dengan ikon Charcoal |

Aturannya: **base** untuk indikator non-teks (kecuali Warning), **strong/on-container** untuk teks dan tombol.

### 2.6 Dua Pasang Warna yang Mudah Tertukar

1. **Warm Orange (accent) vs Warning amber.** `#F2A65A` dan `#E8A13B` nyaris sama secara visual. Aturan: accent **tidak pernah** dipakai untuk menyatakan status. Status Warning selalu berupa ikon + label di container tint. Jangan menempatkan elemen accent tepat di sebelah badge Warning.
2. **Teal Green (secondary) vs Success.** `#267C78` dan `#38856B` sama-sama hijau kebiruan. Aturan: Teal Green = elemen interaktif (ikon, tautan, tombol tersier); Success selalu disertai ikon centang dan teks.

### 2.7 Proporsi Penggunaan

Sekitar 60% Off White/White, 30% Soft Mint dan Deep Teal, dan maksimal 10% Teal Green dan Warm Orange. Warna status hanya muncul saat ada status yang perlu disampaikan.

---

## 3. Tipografi

**Keluarga huruf:** **Plus Jakarta Sans** (SIL OFL, gratis), tampilannya ramah, jelas, dan sangat terbaca untuk teks Indonesia. **Fallback:** Roboto.

> **Penting untuk Offline-First:** bundel berkas font di `res/font/` (weight 400, 500, 600, 700). **Jangan** pakai Google Fonts downloadable provider karena gagal saat offline dan membuat tampilan berubah antar perangkat.

| Gaya | Ukuran/Line height | Weight | Penggunaan |
|------|-------------------|--------|-----------|
| `headlineLarge` | 28 / 36 sp | Bold 700 | Label hasil klasifikasi |
| `headlineMedium` | 24 / 32 sp | Bold 700 | Judul layar utama (Beranda) |
| `titleLarge` | 20 / 28 sp | SemiBold 600 | Judul app bar, judul section |
| `titleMedium` | 16 / 24 sp | SemiBold 600 | Judul kartu, nama anak |
| `bodyLarge` | 16 / 24 sp | Regular 400 | Isi teks utama, input |
| `bodyMedium` | 14 / 20 sp | Regular 400 | Teks pendukung, deskripsi |
| `labelLarge` | 14 / 20 sp | SemiBold 600 | Label tombol, tab |
| `labelMedium` | 12 / 16 sp | Medium 500 | Badge, chip, caption, label field |
| `numericInput` | 32 / 40 sp | SemiBold 600 | Field angka tinggi/usia saat skrining, **tabular figures** (`fontFeatureSettings = "tnum"`) |

Aturan:
- Tidak ada teks di bawah **12sp**.
- Dukung font scaling sistem hingga **200%**; layout tidak boleh terpotong (gunakan `wrapContent`, jangan tinggi tetap untuk teks).
- Istilah asing (misalnya *severely stunted*, *offline*) ditulis **miring**, mengikuti aturan Panduan Skripsi 3.6.2, kecuali nama produk.
- Hindari huruf kapital semua kecuali singkatan (Nakes, GPS, SUS).

---

## 4. Spacing, Grid, dan Ukuran

**Satuan dasar: 4dp.**

| Token | dp | Contoh |
|-------|----|--------|
| `space1` | 4 | Jarak ikon-teks rapat |
| `space2` | 8 | Jarak antar elemen kecil |
| `space3` | 12 | Padding dalam chip/badge |
| `space4` | 16 | **Margin layar horizontal**, padding kartu |
| `space5` | 20 | Jarak antar grup di dalam form |
| `space6` | 24 | Jarak antar section |
| `space8` | 32 | Jarak besar, di atas CTA |
| `space10` | 40 | Ruang kosong ilustrasi |
| `space12` | 48 | Ukuran minimum area sentuh |

**Dimensi komponen utama**

| Komponen | Ukuran |
|----------|--------|
| Area sentuh minimum | 48 × 48 dp |
| Tombol utama | tinggi 52 dp, lebar penuh pada form |
| Tombol kecil | tinggi 40 dp (area sentuh tetap 48 dp) |
| Text field | tinggi 56 dp |
| Top app bar | 64 dp |
| Bottom navigation | 80 dp |
| List item (anak, riwayat) | min 72 dp |
| Ikon | 24 dp (20 dp di dalam badge/chip) |

**Layout:** baseline adalah ponsel *compact* (lebar 360–412 dp). Pada layar lebih lebar, konten dibatasi **maks 600 dp** dan dipusatkan.

---

## 5. Bentuk dan Elevasi

| Token | Radius | Penggunaan |
|-------|--------|-----------|
| `shapeXs` | 4 dp | Indikator kecil |
| `shapeSm` | 8 dp | Text field, chip persegi |
| `shapeMd` | 12 dp | Tombol, kartu |
| `shapeLg` | 16 dp | Kartu hasil, banner |
| `shapeXl` | 24 dp | Sisi atas bottom sheet |
| `shapeFull` | 50% | Badge, chip status, avatar, FAB |

**Elevasi:** prioritaskan **border + tonal surface** dibanding bayangan.

| Level | Tampilan | Penggunaan |
|-------|----------|-----------|
| 0 | Datar, tanpa border | Latar, banner |
| 1 | Border 1 dp `divider`, tanpa bayangan | Kartu daftar, field |
| 2 | Bayangan lembut (Deep Teal @ 8%, blur 8 dp, y 2 dp) | Bottom sheet, dialog, FAB, snackbar |

Alasan: perangkat uji target (Helio G95) kelas menengah; hindari efek blur dan bayangan berlapis yang membebani render.

---

## 6. Ikonografi dan Ilustrasi

- **Ikon:** Material Symbols **Rounded**, weight 400, ukuran 24 dp. Simpan sebagai **vector drawable lokal**, bukan unduhan, agar tersedia offline.
- Ikon fungsional wajib punya `contentDescription` (kecuali dekoratif).
- Daftar ikon inti: `home`, `child_care`, `history`, `person`, `add`, `search`, `straighten` (tinggi badan), `my_location` (GPS), `location_on` (manual), `cloud_done`, `cloud_off`, `schedule`, `sync`, `sync_problem`, `check_circle`, `warning`, `error`, `info`, `lock`, `visibility`, `arrow_back`.
- **Ilustrasi:** gaya datar, geometris, memakai Soft Mint, Teal Green, dan sedikit Warm Orange sebagai aksen. Dipakai pada empty state, onboarding, dan layar persetujuan privasi.
- **Dilarang:** foto atau ilustrasi anak yang menyerupai individu nyata (alasan privasi, DAT-R5).

---

## 7. Motion

| Jenis | Durasi | Easing |
|-------|--------|--------|
| Perubahan state kecil (tekan, fokus) | 100–150 ms | standard |
| Transisi layar, bottom sheet | 250–300 ms | emphasized decelerate |
| Ikon sync berputar | 1000 ms loop | linear |

Aturan: hormati pengaturan *Remove animations* sistem. Tidak ada animasi dekoratif panjang. Hasil klasifikasi muncul dengan fade-in sederhana (≤200 ms), tanpa efek perayaan atau getar yang bisa menimbulkan kesan menghakimi.

---

## 8. Komponen

### 8.1 Tombol

| Varian | Tampilan | Penggunaan |
|--------|----------|-----------|
| **Primary** | Fill `#174C5A`, teks putih, radius 12 | Aksi utama satu per layar: *Mulai Skrining*, *Simpan*, *Masuk* |
| **Accent** | Fill `#F2A65A`, teks **Charcoal** | CTA sekunder yang perlu menonjol: *Tambah Profil Anak* (FAB atau extended FAB) |
| **Tonal** | Fill `#DCEFEB`, teks `#174C5A` | Aksi pendukung: *Sinkronkan Sekarang*, *Coba Lagi* |
| **Outline** | Border 1.5 dp `#267C78`, teks `#174C5A` | Aksi sekunder: *Skrining Lagi* |
| **Text** | Tanpa fill, teks `#267C78` | Aksi tersier: *Lewati*, *Lihat Detail* |
| **Destructive** | Fill `#B84545`, teks putih | Hanya untuk aksi yang tidak dapat dibatalkan (mis. keluar akun) |

State: *pressed* overlay 12% warna konten, *disabled* fill `#E3EAE8` dengan teks `#9AA8AC`, *loading* menampilkan spinner dan menonaktifkan klik ganda. Satu layar maksimal **satu** tombol Primary.

### 8.2 Text Field

- Tinggi 56 dp, radius 8, fill putih, border 1 dp `outline`; fokus: border 2 dp `#267C78`; error: border 2 dp `#B84545` + pesan di bawah dengan ikon.
- Label mengambang di atas, bukan hanya placeholder (agar tetap terbaca saat terisi).
- Pesan error spesifik dan ramah, ditulis di bawah field (`labelMedium`, warna `on-container` error).
- Keyboard sesuai tipe (`Number` untuk usia/tinggi, `Email` untuk login).

**Field khusus skrining**

| Field | Spesifikasi |
|-------|-------------|
| **Usia (bulan)** | Input numerik dengan stepper −/+ (target 48 dp). Rentang valid **0–60** (selaras Tabel 5.13). Di luar rentang: tombol *Hitung* nonaktif dan pesan jelas. |
| **Jenis kelamin** | Segmented control dua opsi (Laki-laki / Perempuan), terisi awal dari profil anak. |
| **Tinggi badan (cm)** | Gaya `numericInput`, satuan "cm" di akhir, keyboard desimal, harus > 0. Di luar rentang data pelatihan model (≈ 40–128 cm, Tabel 5.2): tampilkan peringatan Warning non-blokir "Nilai di luar rentang data pelatihan model" dan minta konfirmasi. |

### 8.3 Kartu

| Varian | Tampilan | Penggunaan |
|--------|----------|-----------|
| **Daftar** | Fill putih, border 1 dp `divider`, radius 12, padding 16 | Item profil anak, item riwayat |
| **Informasi** | Fill `#DCEFEB`, tanpa border, radius 16 | Ringkasan Beranda, tips, penjelasan |
| **Hasil** | Fill container status (lihat 2.4), ikon + label besar, radius 16 | Hasil klasifikasi |

### 8.4 Badge dan Chip Status

Bentuk pill (`shapeFull`), tinggi 24 dp, ikon 16 dp + teks `labelMedium`. Fill = container status, teks = on-container. Dipakai untuk status sinkronisasi, "Nonaktif", dan sumber lokasi (GPS / Manual, netral).

### 8.5 Banner dan Snackbar

- **Banner inline** (di bawah app bar): container status, ikon di kiri, teks maks 2 baris, aksi opsional di kanan. Untuk kondisi yang menetap (offline di masa tenggang, sesi habis).
- **Snackbar**: fill Charcoal, teks putih, durasi 4 detik, untuk umpan balik sesaat ("Profil tersimpan", "Sinkronisasi dimulai"). Kegagalan penting **tidak** hanya memakai snackbar; gunakan banner atau dialog agar tidak terlewat.

### 8.6 Dialog

Fill putih, radius 24, bayangan level 2. Judul `titleLarge`, isi `bodyMedium`, maksimal dua tombol (Text + Primary). Digunakan untuk konfirmasi tindakan tak terbalik dan kegagalan kritis (inferensi gagal, penyimpanan lokal gagal).

### 8.7 Navigasi

- **Bottom navigation** 4 tab: **Beranda**, **Anak**, **Riwayat**, **Akun**. Ikon + label selalu terlihat; tab aktif memakai indikator pill `#DCEFEB` dan ikon/label `#174C5A`, tab tidak aktif `#52666D`.
- **Top app bar**: fill Off White, judul `titleLarge` rata kiri, tombol kembali di kiri, chip "Offline" opsional di kanan. Tidak memakai fill Deep Teal penuh agar layar terasa ringan.
- Layar alur skrining (form dan hasil) menyembunyikan bottom navigation agar fokus.

### 8.8 Pemilih Wilayah Manual (MOB-06, MOB-11)

Bottom sheet dengan pencarian di atas. Data berasal dari tabel lokal `administrative_regions`. Karena Nakes hanya boleh memilih **wilayah kerjanya sendiri** (Subbab 5.3.1), sheet menampilkan satu pilihan terkunci yang sudah terisi (nama desa/kelurahan + induknya), bukan daftar bebas. Jika ke depan daftar dibuka, gunakan hierarki Provinsi → Kab/Kota → Kecamatan → Desa.

### 8.9 Empty State, Loading, dan Error

| Kondisi | Pola |
|---------|------|
| Empty state | Ilustrasi (gaya 6) + judul `titleMedium` + deskripsi + satu tombol. Contoh: "Belum ada profil anak" → *Tambah Profil Anak*. |
| Loading | Skeleton (kotak `#DCEFEB` dengan shimmer ringan) untuk daftar; spinner untuk aksi singkat. Tidak ada spinner layar penuh pada alur skrining. |
| Error | Ikon + penyebab + tindakan berikutnya. Tidak menampilkan kode teknis mentah ke Nakes (kode galat tetap tersedia di `last_sync_error` untuk penelusuran). |

---

## 9. Pola Khusus Stature

### 9.1 Layar Hasil Skrining

Aturan alur (selaras Gambar 5.4 dan UC-M03):
1. Setelah *Hitung*, tampilkan indikator singkat selama inferensi dan penyimpanan lokal.
2. **Hasil hanya ditampilkan setelah penyimpanan lokal terkonfirmasi.** Jika inferensi gagal (E3) atau penyimpanan gagal (E4), tampilkan dialog kegagalan dan **jangan** menampilkan hasil seolah berhasil.
3. Hasil bersifat final dan tidak dapat diedit (catatan skrining *immutable*, Subbab 5.3.1).

```
┌────────────────────────────────┐
│ ←  Hasil Skrining              │
│                                │
│  Aisyah · 18 bulan · P · 78 cm │
│ ┌────────────────────────────┐ │
│ │ [ikon]  Pendek             │ │   ← kartu hasil, container Warning
│ │         Stunted (miring)   │ │
│ └────────────────────────────┘ │
│ ┌────────────────────────────┐ │
│ │ (i) Alat bantu skrining    │ │   ← kartu Informasi, selalu tampil
│ │ awal, bukan diagnosis.     │ │
│ └────────────────────────────┘ │
│  Lokasi    [GPS]               │
│  Status    [Menunggu dikirim]  │
│                                │
│  [      Selesai (Primary)    ] │
│  [  Skrining Lagi (Outline)  ] │
└────────────────────────────────┘
```

Teks penegasan (wajib, tidak bisa ditutup): *"Hasil ini adalah alat bantu skrining awal dan bukan diagnosis. Keputusan tetap pada penilaian tenaga kesehatan."* (selaras batasan 5 di Tabel 4.8).

### 9.2 Pusat Sinkronisasi (`SyncScreen`)

- Kartu Ringkasan Sinkronisasi (`SyncSummaryCard`): Menampilkan 4 chip counter status (`Menunggu` / `PENDING`, `Mengirim` / `SYNCING`, `Perhatian` / `FAILED`, `Konflik` / `CONFLICT`).
- Tombol **Tonal** *Sinkronkan Sekarang* (MOB-10). Aktif bila ada antrean `PENDING` dan perangkat terhubung ke internet (`isOnline = true`). Menampilkan indikator loading saat sinkronisasi berjalan.
- Chip Status Offline (`OfflineStatusChip`): Tampil di `TopAppBar` saat perangkat tidak memiliki koneksi internet.
- Pengelompokan antrean sinkronisasi:
  - **Daftar Konflik Data (`CONFLICT`)**: Menampilkan profil anak yang berkonflik. Diklik untuk membuka layar penyelesaian konflik (`ConflictResolutionScreen`).
  - **Daftar Perhatian (`FAILED`)**: Menampilkan item gagal. Diklik untuk membuka bottom sheet detail kegagalan (`SyncFailedItemBottomSheet`).
  - **Daftar Mengirim (`SYNCING`)**: Menampilkan item yang sedang dalam alur pengiriman.
  - **Daftar Menunggu (`PENDING`)**: Menampilkan item antrean lokal.
- Bottom Sheet Item Gagal (`SyncFailedItemBottomSheet`):
  - Tampilkan penyebab dalam bahasa manusia yang dipetakan dari `last_sync_error`.
  - Sediakan tombol *Coba Lagi* untuk error sementara / retryable (yang mereset `sync_attempt_count = 0`).
  - Kasus `CHILD_INACTIVE`: "Profil anak dinonaktifkan sebelum data ini diterima server. Data tetap tersimpan di perangkat ini."

### 9.3 Profil Anak Nonaktif (`INACTIVE`)

- Badge netral "Nonaktif" di kartu dan header profil.
- Tombol *Mulai Skrining* dinonaktifkan dengan teks penjelas: "Profil nonaktif tidak dapat digunakan untuk skrining baru."
- Riwayat skrining tetap bisa dibuka (MOB-07, DAT-R6).

### 9.4 Lokasi Pemeriksaan

- Saat skrining: tampilkan chip sumber lokasi **GPS** atau **Manual**.
- Jika GPS tidak tersedia, tampilkan banner Informasi dan tawarkan *Pilih Wilayah Manual*.
- Koordinat mentah tidak ditampilkan ke Nakes di UI (cukup nama wilayah/sumber).

### 9.5 Persetujuan Privasi (MOB-12)

Layar penuh saat penggunaan pertama: ilustrasi, ringkasan tiga poin (data yang dikumpulkan, tujuan, siapa yang dapat mengakses), tombol Primary *Saya Mengerti dan Setuju*. Bahasa sederhana, tanpa paragraf hukum panjang. Status persetujuan disimpan di DataStore.

### 9.6 Login (MOB-01)

Email + kata sandi, tombol Primary. Tidak ada tautan "Daftar" (tidak ada pendaftaran mandiri); ganti dengan teks bantu: "Akun dibuat oleh admin Dinas Kesehatan." Login pertama tanpa internet menampilkan pesan Informasi spesifik (E2).

### 9.7 Layar Penyelesaian Konflik OCC (`ConflictResolutionScreen`)

- Dipanggil saat Nakes mengklik item `CONFLICT` di Sync Center via route `ConflictResolution(childId)`.
- Menampilkan kartu identitas anak (`ConflictIdentityCard`, tanpa outline status) dan perbandingan 7 field. Field yang berbeda tampil sebagai kartu terpisah dengan dua blok tonal tersusun vertikal, Data di Perangkat dan Data di Server (`ConflictFieldComparisonCard`); field yang sama diringkas dalam satu kartu "Data yang sama" (`ConflictSameFieldsCard`). Field yang dibandingkan:
  - Nama anak (`name`)
  - Tanggal lahir (`dateOfBirth`)
  - Jenis kelamin (`gender`)
  - Alamat (`address`)
  - Status profil (`recordStatus`)
  - Waktu pembaruan (`updatedAt` lokal vs `serverUpdatedAt` server)
  - Versi data (`serverVersion`)
- Penjelasan pilihan (`ConflictOptionsGuide`) berada di konten, sedangkan tombol aksi dipasang tetap di bottom bar (`ConflictResolutionBottomBar`): Opsi A sebagai tombol Primary dan Opsi B sebagai tombol Outline:
  - **Opsi A (Gunakan Data Server)**: Mengabaikan editan lokal dan menerima snapshot dari server.
  - **Opsi B (Pertahankan Data Lokal)**: Mempertahankan editan lokal Nakes dan menjadikan versi snapshot sebagai `base_version` baru untuk push berikutnya.
- Dialog Konfirmasi (`ConflictConfirmationDialog`): Meminta konfirmasi eksplisit dari Nakes sebelum eksekusi resolusi.
- Keamanan & Isolasi Transaksi:
  - Tombol kembali pada app bar dinonaktifkan dan `BackHandler(enabled = isResolving)` memblokir gestures kembali selama transaksi resolusi konflik berlangsung untuk mencegah race condition.
- Umpan Balik: Setelah transaksi berhasil, kembali ke `SyncScreen` dan menampilkan snackbar umpan balik ("Data dari server berhasil diterapkan" atau "Data lokal dipertahankan dan dijadwalkan ulang").

---

## 10. Aksesibilitas

- **Kontras:** teks normal ≥ 4.5:1, teks besar dan ikon ≥ 3:1 (lihat 2.5).
- **Jangan hanya warna:** status dan hasil selalu memakai ikon + label teks.
- **Area sentuh:** ≥ 48 dp, jarak antar target ≥ 8 dp.
- **TalkBack:** setiap elemen interaktif punya label yang bermakna; badge status dibaca lengkap ("Status sinkronisasi: Menunggu dikirim"); hasil klasifikasi dibaca bersama penegasan non-diagnosis.
- **Font scaling:** diuji pada 100%, 150%, 200%.
- **Layar cerah di luar ruangan:** kontras tinggi dipertahankan; hindari teks abu terang pada latar terang.
- **Orientasi:** portrait sebagai baseline; layout tidak rusak di landscape.

---

## 11. Konten dan Microcopy

**Gaya bahasa:** Indonesia baku yang hangat, ringkas, dan langsung. Kalimat aktif, tanpa jargon teknis. Sapaan netral ("Anda" atau tanpa sapaan), tidak menggurui.

| Konteks | Teks contoh |
|---------|-------------|
| Offline (sesi valid) | "Anda sedang offline. Skrining tetap bisa dilakukan, data akan dikirim saat tersambung." |
| Masa tenggang | "Sesi berakhir. Masuk ulang saat tersambung internet dalam 5 hari agar tetap bisa skrining." |
| Masa tenggang habis | "Masuk ulang diperlukan. Sambungkan internet untuk melanjutkan skrining." |
| Data terkirim | "Terkirim ke server." (bukan "Selesai diproses") |
| Gagal otomatis habis | "Pengiriman gagal setelah beberapa percobaan. Periksa koneksi lalu coba lagi." |
| Hasil | "Hasil skrining: Pendek" + penegasan non-diagnosis |
| Inferensi gagal | "Hasil belum dapat dihitung. Coba lagi. Data belum tersimpan." |
| Penyimpanan gagal | "Data belum tersimpan di perangkat. Coba lagi." |

Hindari: "Selamat!", tanda seru berlebihan, kata "bahaya/parah" pada hasil, dan istilah klinis yang tidak dijelaskan.

---

## 12. Implementasi Jetpack Compose

### 12.1 `Color.kt`

```kotlin
// core/ui/theme/Color.kt
package com.stature.app.core.ui.theme

import androidx.compose.ui.graphics.Color

// Palet inti
val DeepTeal = Color(0xFF174C5A)
val TealGreen = Color(0xFF267C78)
val WarmOrange = Color(0xFFF2A65A)
val SoftMint = Color(0xFFDCEFEB)
val OffWhite = Color(0xFFF6F8F7)
val Charcoal = Color(0xFF263B43)

// Netral
val SurfaceWhite = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF52666D)
val TextDisabled = Color(0xFF9AA8AC)
val OutlineColor = Color(0xFFC5D3D0)
val DividerColor = Color(0xFFDCE5E3)

// Status: base, strong, container, onContainer
val SuccessBase = Color(0xFF38856B)
val SuccessStrong = Color(0xFF2C6B55)
val SuccessContainer = Color(0xFFE3F2EC)
val OnSuccessContainer = Color(0xFF1F4F3F)

val WarningBase = Color(0xFFE8A13B)
val WarningContainer = Color(0xFFFCF0DA)
val OnWarningContainer = Color(0xFF6B4308)

val ErrorBase = Color(0xFFD96868)
val ErrorStrong = Color(0xFFB84545)
val ErrorContainer = Color(0xFFFBE6E6)
val OnErrorContainer = Color(0xFF8F2F2F)

val InfoBase = Color(0xFF6388B8)
val InfoStrong = Color(0xFF4A6E9E)
val InfoContainer = Color(0xFFE4ECF6)
val OnInfoContainer = Color(0xFF2F4B73)
```

### 12.2 Skema Warna Material 3 dan Warna Tambahan

```kotlin
private val StatureLightColors = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    primaryContainer = SoftMint,
    onPrimaryContainer = DeepTeal,
    secondary = TealGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCBE5E1),
    onSecondaryContainer = DeepTeal,
    tertiary = WarmOrange,          // accent
    onTertiary = Charcoal,          // jangan putih
    tertiaryContainer = Color(0xFFFCE6CD),
    onTertiaryContainer = Color(0xFF5A3410),
    background = OffWhite,
    onBackground = Charcoal,
    surface = SurfaceWhite,
    onSurface = Charcoal,
    surfaceVariant = SoftMint,
    onSurfaceVariant = TextSecondary,
    outline = OutlineColor,
    outlineVariant = DividerColor,
    error = ErrorStrong,
    onError = Color.White,
    errorContainer = ErrorContainer,
    onErrorContainer = OnErrorContainer,
    scrim = Charcoal
)

@Immutable
data class StatusColors(
    val success: Color, val onSuccess: Color, val successContainer: Color, val onSuccessContainer: Color,
    val warning: Color, val onWarning: Color, val warningContainer: Color, val onWarningContainer: Color,
    val info: Color, val onInfo: Color, val infoContainer: Color, val onInfoContainer: Color,
)

val LocalStatusColors = staticCompositionLocalOf {
    StatusColors(
        success = SuccessStrong, onSuccess = Color.White,
        successContainer = SuccessContainer, onSuccessContainer = OnSuccessContainer,
        warning = WarningBase, onWarning = Charcoal,
        warningContainer = WarningContainer, onWarningContainer = OnWarningContainer,
        info = InfoStrong, onInfo = Color.White,
        infoContainer = InfoContainer, onInfoContainer = OnInfoContainer,
    )
}
```

### 12.3 Pemetaan Hasil dan Status (satu sumber kebenaran)

```kotlin
// core/ui/components/StatusStyle.kt
// Classification dan SyncStatus diimpor dari domain/model; jangan dideklarasikan ulang di sini.
// Ikon: vector drawable lokal (bagian 6), bukan material-icons.

data class StatusStyle(val label: String, @DrawableRes val icon: Int, val container: Color, val content: Color)

@Composable
fun Classification.style(): StatusStyle {
    val s = LocalStatusColors.current
    val e = MaterialTheme.colorScheme
    return when (this) {
        Classification.SEVERELY_STUNTED -> StatusStyle("Sangat pendek", R.drawable.ic_error, e.errorContainer, e.onErrorContainer)
        Classification.STUNTED -> StatusStyle("Pendek", R.drawable.ic_warning, s.warningContainer, s.onWarningContainer)
        Classification.NORMAL -> StatusStyle("Normal", R.drawable.ic_check_circle, s.successContainer, s.onSuccessContainer)
        Classification.TALL -> StatusStyle("Tinggi", R.drawable.ic_info, s.infoContainer, s.onInfoContainer)
    }
}

@Composable
fun SyncStatus.style(): StatusStyle {
    val s = LocalStatusColors.current
    val e = MaterialTheme.colorScheme
    return when (this) {
        SyncStatus.PENDING -> StatusStyle("Menunggu dikirim", R.drawable.ic_schedule, s.warningContainer, s.onWarningContainer)
        SyncStatus.SYNCING -> StatusStyle("Mengirim…", R.drawable.ic_sync, s.infoContainer, s.onInfoContainer)
        SyncStatus.SYNCED -> StatusStyle("Terkirim", R.drawable.ic_cloud_done, s.successContainer, s.onSuccessContainer)
        SyncStatus.FAILED -> StatusStyle("Gagal dikirim", R.drawable.ic_sync_problem, e.errorContainer, e.onErrorContainer)
        SyncStatus.CONFLICT -> StatusStyle("Konflik data", R.drawable.ic_warning, s.warningContainer, s.onWarningContainer)
    }
}
```

### 12.4 Spacing dan Shape

```kotlin
object Spacing {
    val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val lg = 16.dp
    val xl = 20.dp; val xxl = 24.dp; val xxxl = 32.dp; val touch = 48.dp
}

val StatureShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)
```

### 12.5 Tipografi

```kotlin
val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
)

val StatureTypography = Typography(
    headlineLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

val NumericInputStyle = TextStyle(
    fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold,
    fontSize = 32.sp, lineHeight = 40.sp, fontFeatureSettings = "tnum"
)
```

### 12.6 `StatureTheme`

```kotlin
@Composable
fun StatureTheme(
  content: @Composable () -> Unit
) {
  MaterialTheme(
    colorScheme = StatureLightColors,
    typography = StatureTypography,
    shapes = StatureShapes,
    content = content
  )
}
```

**Dark mode:** bukan baseline (tidak ada di PRD). Karena semua warna diakses lewat token semantik, mode gelap bisa ditambahkan nanti tanpa mengubah layar.

---

## 13. Pemetaan ke Persyaratan

| Elemen design system | Persyaratan terkait |
|----------------------|---------------------|
| Status sesi, banner offline, masa tenggang 7 hari | MOB-02, NFR-REL-01, NFR-SEC-01 |
| Form skrining, validasi usia 0–60, tinggi > 0 | MOB-04, DAT-02, Tabel 5.13 |
| Layar hasil + teks non-diagnosis | MOB-04, MOB-05, Batasan 5 (Tabel 4.8) |
| Chip sumber lokasi, pemilih wilayah manual | MOB-05, MOB-06, MOB-11, DAT-R3 |
| Riwayat dan badge profil nonaktif | MOB-03, MOB-07, DAT-R6 |
| Status dan pusat sinkronisasi | MOB-09, MOB-10, DAT-R4, NFR-REL-03, NFR-REL-04 |
| Layar privasi dan login tanpa pendaftaran | MOB-01, MOB-12 |
| Aksesibilitas, konsistensi komponen | NFR-USA-01 (SUS) |
| Tanpa data anak di notifikasi/ilustrasi | DAT-R5, NFR-SEC-03 |

---