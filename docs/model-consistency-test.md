# Model Consistency Test — Stature (ONNX)

Dokumen ini mencatat metodologi, dataset, dan hasil pengujian konsistensi inferensi model ONNX Runtime Android terhadap referensi XGBoost Python. Lihat `model-contract.md` untuk kontrak model secara keseluruhan.

## 1. Metodologi

| Aspek | Detail |
|---|---|
| Jenis pengujian | Android Instrumented Test |
| Tujuan | Model Inference Consistency Testing |
| Pendekatan | Comparative Testing |
| Model referensi | XGBoost Python (output asli pelatihan) |
| Model yang diuji | ONNX via ONNX Runtime Android 1.32.0 |
| Perangkat uji | realme RMX2163, Android 12 |

Pengujian membandingkan label dan probabilitas per kelas yang dihasilkan ONNX Runtime Android dengan output referensi XGBoost Python pada dataset yang sama, tanpa melibatkan jaringan atau server.

## 2. Implementasi Pengujian

| File | Peran |
|---|---|
| `app/src/androidTest/java/com/stature/app/ml/OnnxConsistencyTest.kt` | Consistency test utama — 7.885 sampel |
| `app/src/androidTest/java/com/stature/app/ml/StuntingClassifierSmokeTest.kt` | Smoke test classifier produksi |
| `app/src/androidTest/assets/consistency/test_set_input.csv` | Input dataset pengujian |
| `app/src/androidTest/assets/consistency/test_set_reference.csv` | Referensi output Python |

CSV pengujian berada di instrumentation test assets, bukan production assets, sehingga tidak masuk ke APK produksi.

`OnnxConsistencyTest` mengakses ONNX Runtime secara langsung (bukan melalui `StuntingClassifier`) agar dapat membaca output `probabilities` tanpa mengubah kontrak domain. Probabilitas tidak dipakai di production flow.

## 3. Dataset Pengujian

| Properti | Nilai |
|---|---|
| Nama set | `test_set` |
| Jumlah sampel | 7.885 |
| Urutan fitur | `[umur_bulan, jenis_kelamin, tinggi_cm]` |
| Tipe input | float32 |
| Normalisasi | Tidak ada |
| Sumber referensi | Output model XGBoost Python |

SHA256 file:

| File | SHA256 |
|---|---|
| `test_set_input.csv` | `9750aace0e2a9cd2132a06e7f2643eb349a6140b4ee5cf297853ea47c0ef7723` |
| `test_set_reference.csv` | `5b13494b1cd2189ffeb652702875985136672f907b06819f975c1b74922b0d70` |

## 4. Acceptance Criteria dan Hasil

Pengujian dijalankan pada realme RMX2163 (Android 12). Seluruh acceptance criteria terpenuhi.

| Metrik | Acceptance Criteria | Hasil Aktual | Status |
|---|---:|---:|:---:|
| Label agreement | 100% | 100,0000% | ✓ |
| Label mismatch | 0 | 0 | ✓ |
| Maximum probability difference | ≤ 1e-5 | 5,36e-07 | ✓ |
| Mean probability difference | ≤ 1e-6 | 9,16e-09 | ✓ |
| Maximum probability sum deviation | ≤ 1e-5 | 1,83e-07 | ✓ |

Hasil smoke test `StuntingClassifierSmokeTest`: 4 test berhasil, 0 gagal.
Hasil consistency test `OnnxConsistencyTest`: 1 test berhasil, 0 gagal.

## 5. Interpretasi

Seluruh 7.885 sampel menghasilkan label prediksi yang identik antara ONNX Runtime Android dan XGBoost Python. Perbedaan probabilitas per kelas berada jauh di bawah batas toleransi pada semua metrik.

Hasil ini menunjukkan konsistensi inferensi model pada perangkat yang diuji. Hasil ini **tidak** membuktikan akurasi klinis, validasi diagnosis, maupun performa latency aplikasi.

## 6. Batasan

- Pengujian dilakukan pada satu perangkat fisik (RMX2163, Android 12). Konsistensi pada ABI, versi Android, atau perangkat lain belum diverifikasi.
- `test_set` adalah subset dari data uji. Set lain (`boundary_set`, `coverage_gap_set`, `random_set`) tersedia di paket pengujian Python namun belum dijalankan pada perangkat Android.
- Latensi dan konsumsi memori (NFR-PER-01, NFR-PER-02) belum diukur.
