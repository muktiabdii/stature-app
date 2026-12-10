# Model Contract — Stature (ONNX)

Sumber: Bab 5.2. Jangan mengubah urutan fitur, encoding, atau tipe tanpa melatih/mengonversi ulang dan menguji ulang.

## Berkas
| Properti | Nilai |
|---|---|
| Nama | `xgboost_stunting.onnx` |
| Ukuran | 2.651.864 byte |
| Lokasi | `app/src/main/assets/` **[Usulan]** |
| Runtime | `com.microsoft.onnxruntime:onnxruntime-android:1.31.0` |
| IR version | 8 |
| Node | `TreeEnsembleClassifier` (`ai.onnx.ml`) |

## Input
`float_input`, `float32`, shape `[N, 3]` (aplikasi memakai `[1, 3]`).

| Indeks | Fitur | Sumber | Nilai |
|---|---|---|---|
| 0 | umur (bulan) | `age_months` | 0–60 |
| 1 | jenis kelamin | `gender` | `MALE` = 0, `FEMALE` = 1 |
| 2 | tinggi (cm) | `height_cm` | > 0 |

Tanpa normalisasi atau scaling.

## Output
| Nama | Tipe | Shape |
|---|---|---|
| `label` | int64 | `[N]` |
| `probabilities` | float | `[N, 4]` |

| label | classification |
|---|---|
| 0 | `SEVERELY_STUNTED` |
| 1 | `STUNTED` |
| 2 | `NORMAL` |
| 3 | `TALL` |

Pakai `label` sebagai hasil. `probabilities` tidak disimpan, tidak dikirim, tidak ditampilkan.

## Aturan Implementasi
- Inferensi di luar main thread. **[Usulan]**
- Satu `OrtSession` dipakai ulang; tensor dan hasil ditutup setelah dipakai. **[Usulan]**
- Gunakan pemetaan eksplisit, jangan `enum.ordinal`. **[Usulan]**
- Input di luar rentang ditolak sebelum inferensi.
- Label di luar 0–3 atau error runtime = gagal; tidak ada hasil bawaan.

## Verifikasi
- Uji instrumentasi membandingkan label Android dengan label XGBoost asli pada data uji yang sama (target: 100% sama), lewat jalur input aplikasi.
- Ukur latensi dan memori; tanpa ambang numerik (NFR-PER-01, NFR-PER-02).
- Vektor uji diambil dari hasil Python, jangan dikarang.

## Batasan
- Skrining awal, bukan diagnosis.
- Tinggi di luar rentang data pelatihan (sekitar 40–128 cm): tampilkan peringatan non-blokir dan minta konfirmasi. Nilai > 0 tetap diterima.
