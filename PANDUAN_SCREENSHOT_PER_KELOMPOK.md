# Panduan Screenshot Test Results per Kelompok Black-Box

> Tujuan: menghasilkan **satu screenshot panel Test Results per kelompok pengujian (7 kelompok)**
> untuk lampiran laporan, dengan memberi **label kelompok** pada test yang sudah ada memakai
> **JUnit 4 `@Category`**. Test **tidak dipindah** dan **isi/logikanya tidak diubah** — yang
> ditambahkan hanya anotasi `@Category(...)` + import-nya. (Pembaruan 16 Okt 2026: awalan nomor
> "BB-0XX " pada nama method JVM dan "BBxxx_" pada method androidTest sudah **dihapus**; nomor
> skenario tetap tercatat di komentar/KDoc tiap method untuk penelusuran.) Kode aplikasi
> (`src/main`) **tidak disentuh**.
>
> Hasil run terakhir (16 Okt 2026): `./gradlew testDebugUnitTest` → **141 test, 0 gagal**. Tiap
> kelompok dijalankan sendiri-sendiri via `-Pkelompok=<Nama>` dan semuanya **hijau**.

---

## 0. Cara kerja singkat

- 7 interface penanda di `src/test/java/com/ta/konstruksi/kelompok/`
  (`KelompokAutentikasi`, `KelompokKatalog`, `KelompokMutasi`, `KelompokTransfer`,
  `KelompokRiwayat`, `KelompokSinkronisasi`, `KelompokKetahanan`).
- Tiap **method** test yang membuktikan skenario Black-Box diberi `@Category(Kelompok...::class)`.
  Satu method bisa punya dua kategori bila membuktikan skenario dari dua kelompok (di repo ini
  ternyata semua method jatuh tepat ke satu kelompok, jadi tidak ada yang berkategori ganda).
- `build.gradle.kts` membaca properti `-Pkelompok=<Nama>` lalu memfilter
  `useJUnit { includeCategories(...) }`. **Tanpa** properti itu, semua test jalan seperti biasa.
  Mekanisme ini juga berlaku untuk test **Robolectric** (runner-nya tetap JUnit 4).
- Saat difilter, task dipaksa selalu dijalankan ulang (`outputs.upToDateWhen { false }`) supaya
  panel Test Results tidak kosong gara-gara hasil dianggap *up-to-date*.
- Test **androidTest** (skenario 98, 109, 110) **tidak** pakai `@Category` (sesuai aturan) —
  dijalankan lewat 2 run configuration emulator ber-jenis **Android Instrumented Tests**
  (`BB_4_Transfer_Emulator`, `BB_6_Sinkronisasi_Emulator`) yang memfilter berdasarkan nama kelas,
  sehingga panel Test Results juga menampilkan pohon centang hijau.
- **Dua set run configuration untuk kelompok JVM:** (a) jenis **JUnit** dengan Test kind = Category
  (`BB_1_Autentikasi_JUnit` … `BB_7_Ketahanan_JUnit`) — **menampilkan pohon Test Results dengan
  centang hijau**, pakai ini untuk screenshot lampiran; (b) jenis **Gradle** (`BB_1_Autentikasi` …
  `BB_7_Ketahanan`) — hanya menampilkan log konsol, dipertahankan sebagai cadangan/terminal.
  Keduanya menjalankan test yang sama (termasuk Robolectric, karena `testRunner=CHOOSE_PER_TEST`
  membuat Android Studio otomatis memilih runner yang tepat).

> **Catatan jumlah test vs jumlah skenario.** Jumlah *test* per kelompok (kolom "Jumlah test")
> lebih besar daripada jumlah *skenario* yang tercakup, karena: (a) satu skenario kadang dibuktikan
> beberapa method, dan (b) sebagian file test memuat method fungsional lama yang memperkuat perilaku
> Black-Box fitur itu tanpa nomor skenario 1:1 (mis. paginasi riwayat, filter per-proyek, pull/LWW
> sinkronisasi). Semua method tersebut tetap diberi kategori kelompok fiturnya agar screenshot
> kelompok merepresentasikan cakupan sebenarnya.

---

## 1. Tabel kelompok, run configuration, jumlah test, skenario, hasil

| # | Kelompok | Run configuration (`.run/`) | Jumlah test | Nomor skenario yang tercakup otomatis | Hasil |
|---|----------|------------------------------|-------------|----------------------------------------|-------|
| 1 | Autentikasi & Manajemen Sesi | `BB_1_Autentikasi` | **22** (6 kelas) | 1, 2, 3, 4, 6, 25, 61, 62, 63, 64, 65, 66, 101 | ✅ Lulus |
| 2 | Katalog & Dashboard | `BB_2_Katalog` | **20** (5 kelas) | 26, 27, 67, 68, 69, 70, 71, 72, 73, 74, 75, 76, 77, 111, 112, 113 | ✅ Lulus |
| 3 | Pencatatan Mutasi | `BB_3_Mutasi` | **23** (3 kelas) | 8, 10, 11, 12, 13, 14, 23, 28, 29, 30, 78, 79, 80, 81, 82, 83, 84, 85 | ✅ Lulus |
| 4 | Transfer Aset Antar Proyek | `BB_4_Transfer` (JVM) + `BB_4_Transfer_Emulator` | **19** JVM + **2** emulator | 15, 24, 31, 32, 44, 86, 87, 88, 89, 90, 91, 108 (JVM) · 109, 110 (emulator) | ✅ Lulus |
| 5 | Riwayat Transaksi & Monitoring Status | `BB_5_Riwayat` | **23** (2 kelas) | 18, 19, 92, 93, 94, 95, 96, 102, 103, 104, 105, 106, 107 | ✅ Lulus |
| 6 | Sinkronisasi Latar Belakang | `BB_6_Sinkronisasi` (JVM) + `BB_6_Sinkronisasi_Emulator` | **14** JVM + **1** emulator | 16, 21, 35, 97, 99, 100 (JVM) · 98 (emulator) | ✅ Lulus |
| 7 | Ketahanan Aplikasi | `BB_7_Ketahanan` | **13** (6 kelas) | 33, 36, 38, 41, 42, 43 | ✅ Lulus |

Total test ber-kategori: 22 + 20 + 23 + 19 + 23 + 14 + 13 = **134**. Sisanya **7** test tidak diberi
kategori karena tidak membuktikan skenario Black-Box tertentu (lihat §3), sehingga
`./gradlew testDebugUnitTest` penuh tetap **141 test**.

### 1.1 Pemetaan lintas-berkas yang perlu diketahui

Beberapa test berada di berkas yang namanya berbeda dari kelompoknya (dikelompokkan berdasarkan
**skenario** yang dibuktikan, bukan lokasi berkas):

| Skenario | Kelompok | Berkas test (lokasi sebenarnya) |
|---|---|---|
| 74, 75 | Katalog | `riwayat/RiwayatViewModelTest.kt` (detail barang → riwayat mutasi barang) |
| 89 | Transfer | `dashboard/DashboardViewModelTest.kt` (kartu transfer masuk = 0) |
| 44 | Transfer | `sync/SyncRepositoryTest.kt` (pull registri proyek, 2 method) |
| 21 | Sinkronisasi | `katalog/KatalogViewModelTest.kt` (tambah katalog memicu auto-sync) |
| 33 | Ketahanan | `sync/SyncRepositoryTest.kt` (sync gagal → status balik PENDING) |
| 38 | Ketahanan | `mutasi/RecordMutasiUseCaseTest.kt` (penyimpanan penuh tidak crash) |
| 43 | Ketahanan | `auth/AuthViewModelTest.kt` (sesi kosong → layar masuk) |
| 36 | Ketahanan | `presentation/ui/FormRotationUiTest.kt` (5 method rotasi) |
| 41 | Ketahanan | `sync/SyncWorkerTest.kt` (3 method retry/failure) |
| 42 | Ketahanan | `sync/SyncIdempotencyTest.kt` (2 method idempoten) |
| 65, 97, 101 | 65/101 → Autentikasi · 97 → Sinkronisasi | `presentation/ui/UiKomponenTest.kt` (satu berkas, dua kelompok) |
| 19, 104 → Riwayat · 26, 27, 73 → Katalog | Riwayat + Katalog | `presentation/ui/SearchFilterUiTest.kt` (satu berkas, dua kelompok) |

---

## 2. Skenario per kelompok yang TIDAK punya test otomatis (bukti = screenshot aplikasi/manual)

Skenario di bawah **tidak** ikut dalam screenshot panel Test Results; buktinya diambil **manual**
(screenshot layar aplikasi / Database Inspector / Firebase Console — lihat
`PANDUAN_DOKUMENTASI_PENGUJIAN.md` §2.1).

| Kelompok | Skenario manual | Alasan |
|---|---|---|
| 1 — Autentikasi | **5** (pembaruan token sesi), **45** (akun dinonaktifkan), **51**, **58** | 5 & 45 butuh Firebase asli/emulator; 51 & 58 di rentang 46–60 yang tidak terdokumentasi di repo (lihat catatan di bawah) |
| 2 — Katalog | **7** (salinan katalog luring), **9** (dashboard luring), **48**, **49** | 7 & 9 interaksi UI mode pesawat; 48 & 49 rentang 46–60 |
| 3 — Mutasi | **17** (injeksi timestamp), **20** (batal simpan) | 17 butuh Database Inspector; 20 interaksi navigasi/dialog murni |
| 4 — Transfer | **46**, **52**, **55**, **56** | rentang 46–60 |
| 5 — Riwayat | **22** (pull status & stok), **47**, **50**, **57**, **59** | 22 butuh Database Inspector setelah sync; 47/50/57/59 rentang 46–60 |
| 6 — Sinkronisasi | **53**, **54**, **60** | rentang 46–60 (kemungkinan diperkuat oleh test pull/LWW di `SyncRepositoryTest`, tetapi penomorannya tidak terdokumentasi — perlakukan sebagai manual sampai dipetakan) |
| 7 — Ketahanan | **34** (force close), **37** (hemat baterai), **39** (tombol kembali), **40** (kunci layar) | manipulasi kondisi perangkat/OS, di luar jangkauan JVM/Robolectric |

> **Catatan rentang 46–60.** Nomor 46–60 ada di tabel skenario Black-Box (LaTeX) tetapi **tidak**
> tercantum di berkas panduan mana pun di repo (`PANDUAN_DOKUMENTASI_PENGUJIAN.md` hanya memetakan
> 1–45; `PANDUAN_BLACKBOX_61_113.md` memetakan 61–113). Karena pemetaan ke method test spesifik
> tidak dapat dipastikan dari repo, nomor-nomor itu di sini **diperlakukan sebagai manual**. Jika
> sebagian sebenarnya sudah punya test otomatis, tinggal tambahkan `@Category` pada method-nya
> dengan pola yang sama.

---

## 3. Test yang sengaja TIDAK diberi kategori

Tujuh test berikut adalah test pendukung/infrastruktur yang **tidak** membuktikan satu skenario
Black-Box tertentu, jadi tidak diberi label (sesuai aturan: hanya test yang membuktikan skenario
Black-Box yang dilabeli; test concurrency CT-01–CT-10 dan sejenisnya tidak):

| Berkas | Jumlah | Keterangan |
|---|---|---|
| `auth/PasswordHasherTest.kt` | 4 | unit hashing kata sandi (internal), bukan skenario Black-Box |
| `sync/TriggerSyncOrderTest.kt` | 2 | urutan push→pull `TriggerSyncUseCase` (orkestrasi internal) |
| `sync/SyncPartialBatchTest.kt` | 1 | rollback batch parsial (uji ketahanan internal tanpa nomor BB) |

> Test **androidTest** (`AppForegroundSyncTriggerTest` No.98, `TransferConfirmAtomicTest` No.109/110)
> juga tidak diberi `@Category` — dijalankan lewat run configuration emulator (§4).

---

## 4. Langkah menjalankan tiap run configuration + nama file screenshot

### 4.1 Tujuh kelompok JVM (tanpa emulator) — pakai run config JUnit untuk pohon hijau

Di Android Studio, buka dropdown Run Configuration (pojok kanan atas) → pilih konfigurasi
**`_JUnit`** → klik ▶. Tunggu panel **Test Results** menampilkan pohon test **centang hijau**, lalu
screenshot panel itu. (Config Gradle `BB_n_<Nama>` tanpa `_JUnit` hanya menampilkan konsol —
dipertahankan sebagai cadangan; perintah terminalnya ada di kolom ketiga.)

| Run configuration (JUnit, pohon hijau) | Perintah Gradle setara (terminal/cadangan) | Nama file screenshot |
|---|---|---|
| `BB_1_Autentikasi_JUnit` | `./gradlew testDebugUnitTest -Pkelompok=Autentikasi` | `bb_kelompok1_autentikasi.png` |
| `BB_2_Katalog_JUnit` | `./gradlew testDebugUnitTest -Pkelompok=Katalog` | `bb_kelompok2_katalog.png` |
| `BB_3_Mutasi_JUnit` | `./gradlew testDebugUnitTest -Pkelompok=Mutasi` | `bb_kelompok3_mutasi.png` |
| `BB_4_Transfer_JUnit` | `./gradlew testDebugUnitTest -Pkelompok=Transfer` | `bb_kelompok4_transfer.png` |
| `BB_5_Riwayat_JUnit` | `./gradlew testDebugUnitTest -Pkelompok=Riwayat` | `bb_kelompok5_riwayat.png` |
| `BB_6_Sinkronisasi_JUnit` | `./gradlew testDebugUnitTest -Pkelompok=Sinkronisasi` | `bb_kelompok6_sinkronisasi.png` |
| `BB_7_Ketahanan_JUnit` | `./gradlew testDebugUnitTest -Pkelompok=Ketahanan` | `bb_kelompok7_ketahanan.png` |

> Config `_JUnit` memakai **Test kind = Category** yang menunjuk interface penanda
> (`com.ta.konstruksi.kelompok.Kelompok...`), jadi cakupan testnya **sama persis** dengan run Gradle
> `-Pkelompok=...` (jumlah test identik). Jika suatu test `_JUnit` gagal karena Robolectric
> (mis. resource Android tak ketemu), buka Settings → Build → Build Tools → Gradle →
> "Run tests using: **Gradle**", lalu jalankan ulang — atau pakai config Gradle cadangan.

### 4.2 Dua kelompok dengan test emulator (androidTest — emulator harus menyala)

Jenis **Android Instrumented Tests** (bukan Gradle), jadi panel Test Results menampilkan pohon
centang hijau. Pilih config → ▶ → pilih emulator → tunggu hijau → screenshot.

| Run configuration | Isi | Perintah setara di Terminal | Nama file screenshot |
|---|---|---|---|
| `BB_4_Transfer_Emulator` | seluruh kelas `TransferConfirmAtomicTest` (termasuk 109 & 110) | `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.ta.konstruksi.data.local.TransferConfirmAtomicTest` | `bb_kelompok4_transfer_emulator.png` |
| `BB_6_Sinkronisasi_Emulator` | kelas `AppForegroundSyncTriggerTest` (98) | `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.ta.konstruksi.AppForegroundSyncTriggerTest` | `bb_kelompok6_sinkronisasi_emulator.png` |

> Config Android Instrumented Tests hanya bisa menyasar **satu kelas** (atau satu method), bukan dua
> method terpisah — maka `BB_4_Transfer_Emulator` menjalankan **seluruh kelas**
> `TransferConfirmAtomicTest` (skenario 109 & 110 ada di dalamnya, plus beberapa test konkurensi lama
> di kelas yang sama). Bila muncul `Error obtaining services` / `No online devices found`, itu
> emulator yang offline (bukan test): pulihkan dengan `adb kill-server && adb start-server`.

### 4.3 Tips screenshot asli Android Studio

Klik ▶ pada run configuration, tunggu centang hijau, lalu gunakan
`scripts/capture_studio_window.ps1` (lihat `PANDUAN_DOKUMENTASI_PENGUJIAN.md` §1.2) atau
`Win+Shift+S`. Satu screenshot = satu panel Test Results = satu kelompok.

---

## 5. Daftar berkas yang diubah/dibuat

**Baru — interface penanda (7):**
- `src/test/java/com/ta/konstruksi/kelompok/KelompokAutentikasi.kt`
- `src/test/java/com/ta/konstruksi/kelompok/KelompokKatalog.kt`
- `src/test/java/com/ta/konstruksi/kelompok/KelompokMutasi.kt`
- `src/test/java/com/ta/konstruksi/kelompok/KelompokTransfer.kt`
- `src/test/java/com/ta/konstruksi/kelompok/KelompokRiwayat.kt`
- `src/test/java/com/ta/konstruksi/kelompok/KelompokSinkronisasi.kt`
- `src/test/java/com/ta/konstruksi/kelompok/KelompokKetahanan.kt`

**Baru — run configuration (16):**
- `.run/BB_1_Autentikasi_JUnit.run.xml` … `.run/BB_7_Ketahanan_JUnit.run.xml` (7 **JUnit** Category — pohon hijau, dipakai untuk screenshot)
- `.run/BB_1_Autentikasi.run.xml` … `.run/BB_7_Ketahanan.run.xml` (7 **Gradle** — cadangan/konsol)
- `.run/BB_4_Transfer_Emulator.run.xml`, `.run/BB_6_Sinkronisasi_Emulator.run.xml` (2 **Android Instrumented Tests** — emulator, pohon hijau)

**Diubah — nama method test (hanya nama, logika UTUH):** awalan "BB-0XX " (JVM backtick) dan "BBxxx_"
(androidTest camelCase) dihapus dari seluruh nama method; nomor skenario dipindah/tetap di komentar
KDoc. Pemetaan nomor→nama baru ada di `PANDUAN_BLACKBOX_61_113.md` §1.

**Diubah — `build.gradle.kts`:** tambah pemetaan `kelompokCategory` + blok filter
`-Pkelompok` (`includeCategories` + `outputs.upToDateWhen { false }`). Logika build lain tidak diubah.

**Diubah — berkas test (hanya `@Category` + import, logika/nama method UTUH):**
- `auth/LoginUseCaseTest.kt`, `auth/AuthViewModelTest.kt`, `auth/AuthLoginLuringTest.kt`,
  `auth/LogoutUseCaseTest.kt`, `profile/ProfileViewModelTest.kt`
- `katalog/KatalogViewModelTest.kt`, `dashboard/DashboardViewModelTest.kt`,
  `presentation/ui/KatalogFormUiTest.kt`
- `mutasi/RecordMutasiUseCaseTest.kt`, `presentation/ui/MutasiFormUiTest.kt`,
  `navigation/MutasiRouteTest.kt`
- `transfer/TransferViewModelTest.kt`, `presentation/ui/TransferFormUiTest.kt`,
  `sync/TransferNotifierTest.kt`
- `riwayat/RiwayatViewModelTest.kt`, `presentation/ui/SearchFilterUiTest.kt`
- `sync/SyncRepositoryTest.kt`, `presentation/ui/UiKomponenTest.kt`
- `sync/SyncWorkerTest.kt`, `sync/SyncIdempotencyTest.kt`,
  `presentation/ui/FormRotationUiTest.kt`

**Baru — dokumen ini:** `PANDUAN_SCREENSHOT_PER_KELOMPOK.md`.

**`src/main` (kode aplikasi) dan `src/androidTest`: TIDAK diubah.**
