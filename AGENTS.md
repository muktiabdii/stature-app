# AGENTS.md — Stature (Android)

Aplikasi Android untuk tenaga kesehatan: skrining dini stunting menggunakan on-device AI, offline-first, dan sinkronisasi ke backend. Bagian dari skripsi; bukan alat diagnosis.

File ini berisi aturan umum pengembangan aplikasi.

## Sumber Kebenaran

Hanya `PRD.md`, `AGENTS.md`, dan dokumen di `docs/` yang menjadi sumber kebenaran proyek. Baca dokumen yang relevan sebelum mengubah kode.

| Mengerjakan | Baca |
|---|---|
| Kebutuhan fitur | `PRD.md` (MOB, DAT, NFR, AC) |
| Struktur dan lapisan | `docs/architecture.md` |
| Sesi, profil, skrining, sync | `docs/domain-rules.md` |
| Room | `docs/data-model.md` |
| API | `docs/api-contract.md` |
| Inferensi | `docs/model-contract.md` |
| UI | `docs/design-system.md` |

`PRD.md` juga memuat kebutuhan web dan backend (`WEB-*`); bagian tersebut di luar cakupan repository Android ini.

## Cara Bekerja

- Jika dokumen ambigu, bertentangan, atau bertanda **[Terbuka]**, tanyakan sebelum implementasi. Jangan menebak.
- **[Usulan]** boleh digunakan, tetapi sebutkan ketika keputusan tersebut diterapkan.
- Untuk perubahan yang menyentuh banyak file, sampaikan rencana singkat terlebih dahulu.
- Kerjakan satu fitur atau satu subfase per tugas. Jangan menambah fitur atau melakukan refactor di luar permintaan.
- Jika perilaku, skema, atau kontrak berubah, perbarui dokumentasi terkait dalam perubahan yang sama.
- Jangan menyatakan pekerjaan selesai sebelum validasi yang relevan dijalankan. Jika tidak bisa, jelaskan.
- Jangan mengubah keputusan arsitektur atau kontrak tanpa persetujuan.

## Konvensi Kode

- Gunakan Kotlin dan Jetpack Compose. Jangan menggunakan XML layout atau Java.
- Nama kode menggunakan bahasa Inggris. Teks UI menggunakan bahasa Indonesia dan diletakkan di `strings.xml`.
- Dependensi dikelola melalui `gradle/libs.versions.toml`.
- Tanyakan sebelum menambahkan library atau plugin baru.
- Gunakan Coroutines dan Flow. Jangan menggunakan `GlobalScope`.
- Dispatcher yang dibutuhkan untuk operasi asynchronous harus dapat diinjeksi.
- Hindari `!!` dan jangan menelan exception tanpa penanganan yang jelas.
- Warna, tipografi, spacing, dan bentuk komponen UI harus berasal dari Design System, bukan nilai hardcode yang tersebar.
- Ikuti batas tanggung jawab package dan aturan dependensi dalam `docs/architecture.md`.

## Validasi

Perintah utama:

```bash
./gradlew assembleDebug
./gradlew lintDebug
```

Perintah tambahan jika relevan:

```bash
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest
```

## Testing Policy

Gunakan pendekatan risk-based testing dengan prioritas pada efisiensi dan validasi fungsional.

### Wajib dilakukan oleh AI agent
- Jalankan Gradle build setelah perubahan kode yang relevan.
- Jalankan lint pada milestone atau ketika perubahan memengaruhi konfigurasi dan kualitas kode.
- Periksa error kompilasi dan perbaiki sebelum melaporkan pekerjaan selesai.
- Pertahankan seluruh automated test yang sudah ada.

### Manual Testing
- UI, visual behavior, navigation, dan interaksi pengguna diprioritaskan untuk manual testing melalui Android running device.
- Berikan test case manual yang relevan ketika fitur siap diuji.
- Jangan membuat automated UI test untuk setiap screen atau interaksi sederhana tanpa kebutuhan khusus.
- Jangan meminta AI agent melakukan simulasi manual yang hanya dapat divalidasi secara akurat melalui perangkat fisik.

### Automated Testing
Buat automated test hanya ketika:
- Ada kebutuhan verifikasi algoritma atau business logic yang kompleks.
- Ada risiko regresi tinggi.
- Diperlukan pengujian deterministik dan berulang.
- Pengujian manual tidak cukup untuk membuktikan acceptance criteria.
- Ada kebutuhan khusus dari penelitian.

### Pelaporan
Laporkan build, lint, dan automated test yang benar-benar dijalankan. Jangan mengklaim fitur sudah lolos functional testing sebelum diuji pada perangkat atau melalui pengujian yang sesuai.

## Jangan Dilakukan

- Memanggil server untuk melakukan inferensi model.
- Mengubah urutan fitur, encoding, atau berkas ONNX tanpa persetujuan.
- Mengubah atau menghapus skrining yang sudah tersimpan secara tidak sah.
- Menggunakan migrasi Room yang destruktif.
- Mencatat data anak, koordinat, kata sandi, atau token ke log.
- Melakukan commit secret, `local.properties`, keystore, dataset, atau kredensial.
- Menjalankan `git commit` atau `git push` tanpa diminta.
