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

## Testing

Strategi testing menggunakan pendekatan minimal dan berbasis risiko.

- Build dan lint merupakan validasi utama untuk setiap perubahan yang relevan.
- Lakukan pengujian fungsional secara manual pada milestone atau alur fitur yang selesai.
- Unit test tidak diwajibkan untuk setiap fungsi atau use case.
- Tambahkan automated test apabila logika memiliki kompleksitas, risiko regresi, atau konsekuensi kesalahan yang cukup tinggi.
- Prioritaskan pengujian pada alur kritis seperti skrining, penyimpanan lokal, inferensi ONNX, autentikasi, dan sinkronisasi.
- Bug yang berisiko atau sulit direproduksi sebaiknya dilengkapi test reproduksi jika memungkinkan.
- Jangan menghapus atau melemahkan test yang sudah ada hanya agar validasi berhasil.
- Jangan membuat test berlebihan yang tidak memberikan nilai validasi berarti.

## Jangan Dilakukan

- Memanggil server untuk melakukan inferensi model.
- Mengubah urutan fitur, encoding, atau berkas ONNX tanpa persetujuan.
- Mengubah atau menghapus skrining yang sudah tersimpan secara tidak sah.
- Menggunakan migrasi Room yang destruktif.
- Mencatat data anak, koordinat, kata sandi, atau token ke log.
- Melakukan commit secret, `local.properties`, keystore, dataset, atau kredensial.
- Menjalankan `git commit` atau `git push` tanpa diminta.
