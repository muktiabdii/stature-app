# AGENTS.md — Stature (Android)

Aplikasi Android untuk tenaga kesehatan: skrining dini stunting on-device, offline-first, sinkronisasi ke backend. Bagian dari skripsi; bukan alat diagnosis.
File ini hanya berisi aturan umum.

## Sumber Kebenaran
Hanya `PRD.md`, `AGENTS.md`, dan `docs/`. Baca yang relevan sebelum mengubah kode.

| Mengerjakan | Baca |
|---|---|
| Kebutuhan fitur | `PRD.md` (MOB, DAT, NFR, AC) |
| Struktur dan lapisan | `docs/architecture.md` |
| Sesi, profil, skrining, sync | `docs/domain-rules.md` |
| Room | `docs/data-model.md` |
| API | `docs/api-contract.md` |
| Inferensi | `docs/model-contract.md` |
| UI | `docs/design-system.md` |

`PRD.md` juga memuat web dan backend (`WEB-*`); itu di luar repo ini.

## Cara Bekerja
- Jika dokumen ambigu, bertentangan, atau bertanda **[Terbuka]**, tanyakan. Jangan menebak.
- **[Usulan]** boleh dipakai; sebutkan saat memakainya.
- Untuk perubahan yang menyentuh banyak file, jelaskan rencana singkat dulu.
- Kerjakan satu fitur per tugas. Jangan menambah fitur atau refactor di luar permintaan.
- Jika perilaku, skema, atau kontrak berubah, perbarui dokumennya di perubahan yang sama.
- Jangan menyatakan selesai sebelum build dan test dijalankan. Jika tidak bisa, katakan.

## Konvensi Kode
- Kotlin dan Jetpack Compose. Tanpa XML layout, tanpa Java.
- Nama kode dalam bahasa Inggris; teks UI dalam bahasa Indonesia di `strings.xml`.
- Dependensi lewat `gradle/libs.versions.toml`. Tanyakan sebelum menambah library baru.
- Coroutines dan Flow; tanpa `GlobalScope`. Dispatcher di-inject.
- Hindari `!!`. Jangan menelan exception.
- Warna, tipografi, dan jarak dari theme, bukan nilai hardcode.

## Perintah
```
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew connectedDebugAndroidTest   # perlu perangkat/emulator
```

## Testing
- Setiap use case dan logika sync disertai unit test.
- Bug diperbaiki bersama test yang mereproduksinya.
- Jangan menghapus atau melemahkan test agar lulus.

## Jangan Dilakukan
- Memanggil server untuk inferensi.
- Mengubah urutan fitur, encoding, atau berkas ONNX.
- Mengubah atau menghapus skrining yang sudah tersimpan.
- Memakai migrasi Room destruktif.
- Mencatat data anak, koordinat, kata sandi, atau token ke log.
- Commit secret, `local.properties`, keystore, atau dataset.
- Menjalankan `git commit` atau `push` tanpa diminta.
