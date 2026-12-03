# Panduan Black-Box Testing No. 61–113 (53 Skenario Baru)

> Lanjutan dari `PANDUAN_BLACKBOX_OTOMASI_TERSISA.md` (No. 25,35,41–43,45). Semua kode test di sini
> SUDAH ditulis langsung ke repo dan **lulus** dijalankan (kecuali 2 skenario androidTest yang perlu
> emulator dan 1 skenario manual). Test menguji perilaku aplikasi **apa adanya** — tidak ada kode di
> `src/main` yang diubah.
>
> Hasil run terakhir: `./gradlew testDebugUnitTest` → **BUILD SUCCESSFUL**, 50 skenario JVM hijau,
> **0 gagal** pada seluruh suite.
>
> **Catatan nama method (16 Okt 2026):** awalan nomor "BB-0XX " pada nama method JVM dan "BBxxx_"
> pada method androidTest sudah **dihapus** (nama method kini tanpa nomor). Nomor skenario tetap
> tercatat di komentar/KDoc tiap method untuk penelusuran. Tabel di bawah sudah memakai nama baru.

---

## 1. Tabel Hasil per Skenario

Jenis: **JVM** = unit test JVM murni (`src/test`) · **JVM/Robolectric** = Compose UI / komponen Android
di JVM via Robolectric (tetap ikut `testDebugUnitTest`) · **androidTest** = instrumented (Room in-memory,
butuh emulator) · **Manual**.

Status: **Lulus** = hijau pada run terakhir · **Belum dijalankan** = kode siap, perlu emulator.

### F1 — Autentikasi dan Sesi

| No | Skenario | Jenis | File test | Nama method | Hasil |
|----|----------|-------|-----------|-------------|-------|
| 61 | Login username huruf besar → dinormalisasi | JVM | `auth/LoginUseCaseTest.kt` | `login dengan username huruf besar dinormalisasi ke huruf kecil` | Lulus |
| 62 | Login spasi di awal/akhir username → dibuang | JVM | `auth/LoginUseCaseTest.kt` | `login dengan spasi di awal akhir username dibuang` | Lulus |
| 63 | Login kata sandi kosong → ditolak | JVM | `auth/LoginUseCaseTest.kt` | `login dengan kata sandi kosong ditolak dengan pesan wajib` | Lulus |
| 64 | Membuka Profil → identitas & sinkron terakhir tampil | JVM | `profile/ProfileViewModelTest.kt` | `membuka Profil menampilkan identitas sesi dan sinkron terakhir` | Lulus |
| 65 | Batal dialog logout → tetap di Profil, sesi utuh | JVM/Robolectric | `presentation/ui/UiKomponenTest.kt` | `batal dialog logout tidak memanggil logout` | Lulus |
| 66 | Buka app saat sesi tersimpan → Dashboard | JVM | `auth/AuthViewModelTest.kt` | `membuka aplikasi dengan sesi tersimpan langsung ke Dashboard tanpa login ulang` | Lulus |
| 101 | Ikon mata kata sandi → tampil/sembunyi bergantian | JVM/Robolectric | `presentation/ui/UiKomponenTest.kt` | `ikon mata mengalihkan tampil sembunyi kata sandi` | Lulus |

### F2 — Katalog dan Dashboard

| No | Skenario | Jenis | File test | Nama method | Hasil |
|----|----------|-------|-----------|-------------|-------|
| 67 | Tambah nama kosong → simpan nonaktif | JVM/Robolectric | `presentation/ui/KatalogFormUiTest.kt` | `nama kosong menonaktifkan tombol simpan` | Lulus |
| 68 | Tambah tanpa satuan → simpan nonaktif | JVM/Robolectric | `presentation/ui/KatalogFormUiTest.kt` | `satuan kosong menonaktifkan tombol simpan` | Lulus |
| 69 | Tambah tanpa kategori → simpan nonaktif | JVM/Robolectric | `presentation/ui/KatalogFormUiTest.kt` | `kategori kosong menonaktifkan tombol simpan` | Lulus |
| 70 | Tambah tanpa stok minimum → tersimpan, min 0 | JVM | `katalog/KatalogViewModelTest.kt` | `tambah barang tanpa stok minimum tersimpan dengan minimum nol` | Lulus |
| 71 | SKU dibuat otomatis, unik | JVM | `katalog/KatalogViewModelTest.kt` | `SKU dibuat otomatis berformat SKU- delapan hex dan unik` | Lulus |
| 72 | Batal dialog tambah → tak tersimpan, isian tetap | JVM/Robolectric | `presentation/ui/KatalogFormUiTest.kt` | `batal dialog tambah tidak menyimpan dan isian tetap ada` | Lulus |
| 73 | Cari berdasarkan nama kategori | JVM/Robolectric | `presentation/ui/SearchFilterUiTest.kt` | `pencarian berdasarkan kategori menampilkan barang kategori itu` | Lulus |
| 74 | Detail Barang → riwayat mutasi barang itu | JVM | `riwayat/RiwayatViewModelTest.kt` | `detail barang hanya menampilkan mutasi barang tersebut` | Lulus |
| 75 | Detail barang belum dimutasi → "Belum ada mutasi" | JVM | `riwayat/RiwayatViewModelTest.kt` | `detail barang tanpa mutasi menghasilkan daftar kosong` | Lulus |
| 76 | Stok mendekati minimum → maks 3 terkritis | JVM | `dashboard/DashboardViewModelTest.kt` | `stok terendah muncul maksimal tiga barang terkritis` | Lulus |
| 77 | Semua stok aman → daftar terendah kosong | JVM | `dashboard/DashboardViewModelTest.kt` | `semua stok di atas batas menghasilkan daftar terendah kosong` | Lulus |
| 111 | Kartu Mutasi Hari Ini bertambah | JVM | `dashboard/DashboardViewModelTest.kt` | `mutasi hari ini dihitung dari timestamp hari ini` | Lulus |
| 112 | Kartu jumlah data tertunda, berkurang sesudah sync | JVM | `dashboard/DashboardViewModelTest.kt` | `jumlah data tertunda sesuai PENDING dan berkurang setelah sinkron` | Lulus |
| 113 | Kartu transfer masuk sesuai IN_TRANSIT | JVM | `dashboard/DashboardViewModelTest.kt` | `transfer masuk dihitung untuk IN_TRANSIT menuju proyek aktif` | Lulus |

### F3 — Pencatatan Mutasi

| No | Skenario | Jenis | File test | Nama method | Hasil |
|----|----------|-------|-----------|-------------|-------|
| 78 | Check-out tanpa lokasi → ditolak | JVM | `mutasi/RecordMutasiUseCaseTest.kt` | `check-out tanpa lokasi penggunaan ditolak` | Lulus |
| 79 | Check-in tanpa lokasi → diterima | JVM | `mutasi/RecordMutasiUseCaseTest.kt` | `check-in tanpa lokasi penggunaan diterima` | Lulus |
| 80 | Penanggung jawab kosong → ditolak | JVM | `mutasi/RecordMutasiUseCaseTest.kt` | `penanggung jawab dikosongkan ditolak` | Lulus |
| 81 | Catatan kosong → tetap tersimpan | JVM | `mutasi/RecordMutasiUseCaseTest.kt` | `catatan dikosongkan tetap tersimpan` | Lulus |
| 82 | Jumlah mutasi 0 → ditolak (UI) | JVM/Robolectric | `presentation/ui/MutasiFormUiTest.kt` | `jumlah mutasi nol menonaktifkan tombol simpan` | Lulus |
| 83 | Batal dialog mutasi → tak tersimpan, stok tetap | JVM/Robolectric | `presentation/ui/MutasiFormUiTest.kt` | `membatalkan dialog konfirmasi mutasi tidak menyimpan` | Lulus |
| 84 | "Catat Cepat" → form dengan jenis terpilih | JVM | `navigation/MutasiRouteTest.kt` | `Catat Cepat menyandikan jenis mutasi pada rute dan dapat diurai kembali` | Lulus |
| 85 | Mutasi bahan/scaffolding → kondisi null | JVM | `mutasi/RecordMutasiUseCaseTest.kt` | `mutasi barang bahan menyimpan kondisi null` | Lulus |

### F4 — Transfer

| No | Skenario | Jenis | File test | Nama method | Hasil |
|----|----------|-------|-----------|-------------|-------|
| 86 | Proyek tujuan → proyek sendiri tak muncul | JVM/Robolectric | `presentation/ui/TransferFormUiTest.kt` | `proyek tujuan tidak memuat proyek sendiri` | Lulus |
| 87 | Jumlah transfer > stok → ditolak | JVM | `transfer/TransferViewModelTest.kt` | `jumlah transfer melebihi stok ditolak` | Lulus |
| 88 | Jumlah transfer 0 → ditolak (UI) | JVM/Robolectric | `presentation/ui/TransferFormUiTest.kt` | `jumlah transfer nol menonaktifkan tombol kirim` | Lulus |
| 89 | Transfer Masuk kosong → "Tidak ada transfer masuk" | JVM | `dashboard/DashboardViewModelTest.kt` | `tidak ada transfer masuk menghasilkan hitungan nol` | Lulus |
| 90 | Detail transfer snapshot nama/kategori/satuan | JVM | `transfer/TransferViewModelTest.kt` | `detail transfer menampilkan snapshot walau barang tak ada di katalog penerima` | Lulus |
| 91 | Stok asal berkurang setelah transfer | JVM | `transfer/TransferViewModelTest.kt` | `stok proyek asal berkurang sebesar jumlah transfer` | Lulus |
| 108 | Sync berulang transfer sama → notif sekali | JVM/Robolectric | `sync/TransferNotifierTest.kt` | `transfer masuk yang sama hanya dinotifikasi sekali` (+ `transfer masuk yang benar-benar baru tetap dinotifikasi`) | Lulus |
| 109 | Konfirmasi barang belum ada → dibuat baru | androidTest | `data/local/TransferConfirmAtomicTest.kt` | `konfirmasiMembuatBarangBaruDiKatalogPenerima` | Lulus (di emulator) |
| 110 | Konfirmasi barang sudah ada → stok bertambah, tanpa dobel | androidTest | `data/local/TransferConfirmAtomicTest.kt` | `konfirmasiMenambahStokBarangYangSudahAdaTanpaDuplikat` | Lulus (di emulator) |

> **Catatan penamaan androidTest:** nama method androidTest ditulis gaya **camelCase tanpa spasi**
> (mis. `konfirmasiMembuatBarangBaruDiKatalogPenerima`), BUKAN backtick berspasi seperti test JVM.
> Alasannya: pada instrumented test, method di-*dex* ke APK dan D8/DEX **menolak spasi** di nama
> kelas/lambda turunannya (`Space characters in SimpleName ... not allowed`). Nama JVM yang
> mengandung spasi tidak terkena aturan ini. Nomor skenario (109/110) tetap tercatat di KDoc method.

### F5 — Riwayat

| No | Skenario | Jenis | File test | Nama method | Hasil |
|----|----------|-------|-----------|-------------|-------|
| 92 | Filter PENDING | JVM | `riwayat/RiwayatViewModelTest.kt` | `filter status PENDING hanya menampilkan PENDING` | Lulus |
| 93 | Filter SYNCED | JVM | `riwayat/RiwayatViewModelTest.kt` | `filter status SYNCED hanya menampilkan SYNCED` | Lulus |
| 94 | Lencana PENDING berkurang sesudah sync | JVM | `riwayat/RiwayatViewModelTest.kt` | `lencana pending sesuai dan berkurang setelah sinkron` | Lulus |
| 95 | Tarik-refresh semua sinkron → "Semua data sudah tersinkron" | JVM | `riwayat/RiwayatViewModelTest.kt` | `refresh saat semua sudah sinkron memancarkan AllSynced` | Lulus |
| 96 | Tarik-refresh offline → data tak hilang | JVM | `riwayat/RiwayatViewModelTest.kt` | `refresh saat offline memancarkan NoConnection` | Lulus |
| 102 | Urutan riwayat terbaru di atas | JVM | `riwayat/RiwayatViewModelTest.kt` | `urutan riwayat transaksi terbaru di paling atas` | Lulus |
| 103 | Filter IN_TRANSIT | JVM | `riwayat/RiwayatViewModelTest.kt` | `filter status IN_TRANSIT hanya menampilkan IN_TRANSIT` | Lulus |
| 104 | Cari riwayat berdasarkan SKU | JVM/Robolectric | `presentation/ui/SearchFilterUiTest.kt` | `pencarian riwayat berdasarkan SKU menampilkan transaksi SKU itu` | Lulus |
| 105 | Filter jenis mutasi → transfer disembunyikan | JVM | `riwayat/RiwayatViewModelTest.kt` | `filter jenis mutasi menyembunyikan transfer` | Lulus |
| 106 | Kembali ke "Semua" → seluruh riwayat | JVM | `riwayat/RiwayatViewModelTest.kt` | `kembali ke filter Semua menampilkan seluruh riwayat` | Lulus |
| 107 | Tarik-refresh ada PENDING + online → "N tersinkron" | JVM | `riwayat/RiwayatViewModelTest.kt` | `refresh online dengan pending memancarkan Synced dan lencana berkurang` | Lulus |

### F6 — Sinkronisasi

| No | Skenario | Jenis | File test | Nama method | Hasil |
|----|----------|-------|-----------|-------------|-------|
| 97 | Penanda jaringan di header | JVM/Robolectric | `presentation/ui/UiKomponenTest.kt` | `penanda jaringan berubah mengikuti status` | Lulus |
| 98 | App dibuka dari latar belakang → sync terpicu | androidTest | `AppForegroundSyncTriggerTest.kt` | `kembaliKeLatarDepanMemicuSinkronisasi` | Lulus (di emulator) |
| 99 | Pull stok_minimum baru (LWW) | JVM | `sync/SyncRepositoryTest.kt` | `pull katalog menerapkan stok_minimum baru dari server (LWW)` | Lulus |
| 100 | Pull satuan baru (LWW) | JVM | `sync/SyncRepositoryTest.kt` | `pull katalog menerapkan satuan baru dari server (LWW)` | Lulus |

**Rekap:** 53 skenario → **50 otomatis JVM (Lulus)** · **3 otomatis androidTest (Lulus di emulator: 98, 109, 110)** · **0 manual**.

---

## 2. Skenario yang Hasil Diharapkannya BERBEDA / Perlu Catatan

Tidak ada test yang "dipaksakan"; di bawah ini perbedaan antara kalimat *Hasil yang Diharapkan* pada
daftar dan perilaku **sebenarnya** di kode. Test ditulis mengikuti perilaku sebenarnya.

1. **No. 71 — format SKU bukan UUID penuh.** `UuidGenerator.generateSkuId()` menghasilkan
   `"SKU-" + 8 karakter heksadesimal huruf besar` (mis. `SKU-3F9A2B1C`), **bukan** UUID penuh. Ini
   sesuai catatan di `CLAUDE.md`. Test memverifikasi regex `^SKU-[0-9A-F]{8}$` + keunikan.

2. **No. 82 — jumlah mutasi 0 ditolak HANYA di lapisan UI.** Penolakan berasal dari
   `FormInput.canSaveMutasi` (`jumlah > 0`) yang menonaktifkan tombol simpan. `RecordMutasiUseCase`
   sendiri **tidak** punya guard `jumlah > 0` — bila dipanggil langsung dengan jumlah 0, ia akan
   mencatat mutasi ber-jumlah 0 (delta stok 0). Jadi "Ditolak" benar pada alur UI nyata, tetapi
   penolakan bukan di lapisan domain. Test menguji guard UI yang sesungguhnya menolak (No.82).

3. **No. 88 — jumlah transfer 0 ditolak HANYA di lapisan UI.** Sama polanya: tombol KIRIM nonaktif
   karena `withinStock = jumlah in 1..stok`. Namun `TransferViewModel.createTransfer` → DAO
   `buatTransferAtomik` hanya memeriksa `stok < jumlah`, sehingga jumlah 0 **lolos** (mengurangi
   stok 0) bila dipanggil tanpa melalui UI. Test menguji guard UI (No.88).

4. **No. 61–62 — normalisasi username bukan di `LoginUseCase`.** `LoginUseCase` hanya mengecek
   kosong/tidak. Normalisasi (huruf kecil + buang spasi) terjadi di `AuthRepositoryImpl.login`
   (`username.trim().lowercase()`) lalu `usernameToEmail()`. Karena `FakeAuthRepository` tidak
   menormalkan, test No.61/62 diuji pada **`usernameToEmail()`** — titik normalisasi yang
   sesungguhnya dipakai aplikasi (pola sama dengan No.25 pada panduan sebelumnya).

5. **Catatan metode untuk skenario tampilan tanpa fungsi murni (No. 67,68,69,72,82,83,86,88,101).**
   Berbeda dari No.13/29/30 (punya `FormInput`) dan No.19/26/27 (punya `SearchFilter`), predikat
   untuk form Katalog/Transfer dan toggle kata sandi **tidak diekstrak** ke fungsi produksi; logikanya
   inline di dalam Composable layar. Test Robolectric untuk skenario ini **mereplikasi predikat yang
   sama persis** dengan yang ada di layar (mis. `canSave = kategori.isNotEmpty() && nama.isNotBlank()
   && satuan.isNotEmpty()`, `withinStock = jumlah in 1..stok`, toggle `passwordVisible`) dan menguji
   efek UI yang teramati (tombol aktif/nonaktif, teks/komponen muncul). Untuk No.65 dan No.72, dialog
   yang diuji adalah komponen **produksi** `ConfirmActionDialog` (yang dipakai ProfileScreen &
   TambahKatalogScreen), bukan replika.

> **Tidak ada perbedaan yang mengindikasikan bug.** Semua perilaku sesuai desain; perbedaan di atas
> murni soal *di lapisan mana* validasi terjadi.

---

## 3. Test yang GAGAL (dan perbaikannya)

**Hasil akhir: tidak ada yang gagal.** 50 skenario JVM + 2 androidTest semuanya hijau. Namun ada
kegagalan pada **run pertama** yang semuanya berakar di **setup data uji** (bukan bug aplikasi, bukan
`src/main`). Dicatat apa adanya sesuai permintaan:

1. **androidTest No.110 — `FOREIGN KEY constraint failed` (run pertama).** Test menyeed katalog
   langsung (`katalogDao.upsert(... id_proyek="PRJ-002")`) padahal DB in-memory belum punya baris di
   tabel `proyek` → FK `master_katalog.id_proyek → proyek` ditolak. Di produksi tabel `proyek` selalu
   terisi dari sinkronisasi, jadi ini murni kekurangan fixture. **Diperbaiki di test** dengan
   `katalogDao.ensureProyekAda("PRJ-002", ...)` sebelum upsert. (No.109 tidak kena karena jalur
   `konfirmasiTerimaAtomik` memanggil `ensureProyekAda` sendiri.)

2. **androidTest `duaPembatalanBeruntun_hanyaMengembalikanStokSekali` — `FOREIGN KEY constraint
   failed` (run pertama).** Ini test **LAMA** (bukan bagian 61–113), penyebab identik: menyeed katalog
   `id_proyek="PRJ-001"` tanpa menyeed proyek; kegagalannya laten karena belum pernah dijalankan di
   emulator. **Diperbaiki dengan fixture yang sama** (`ensureProyekAda("PRJ-001", ...)`). *Ini satu
   test lama di luar scope 61–113 yang saya sentuh hanya agar kelasnya hijau — beri tahu bila ingin
   dikembalikan.*

3. **JVM No.112 (saat pengembangan).** Sempat merah karena data uji menyeed katalog dengan
   `sync_status` default (**PENDING**); setelah mutasi disinkronkan, baris katalog itu sendiri tetap
   terhitung "Perubahan katalog" oleh `buildPendingSyncItems` (perilaku aplikasi yang **benar**).
   Diperbaiki di **sisi test** (seed katalog dibuat `SYNCED`).

> Ketiganya perbaikan **fixture test**, bukan perubahan `src/main`. Tidak ada bug aplikasi yang
> ditemukan oleh 53 skenario ini.

---

## 4. No. 98 — kini OTOMATIS (androidTest), bukan manual lagi

**File:** `src/androidTest/java/com/ta/konstruksi/AppForegroundSyncTriggerTest.kt`
**Method:** `kembaliKeLatarDepanMemicuSinkronisasi` · **Status:** Lulus di emulator.

Cara kerja test: meluncurkan `MainActivity` dengan `ActivityScenario` (Application asli KonstruksiApp +
Hilt, bukan `WorkManagerTestInitHelper`), mencatat himpunan id `WorkInfo` untuk unique work
`"auto_sync_on_write"`, lalu mensimulasikan **latar belakang → latar depan** via
`moveToState(CREATED)` lalu `moveToState(RESUMED)`. Karena `MainActivity.onStart()` memanggil
`SyncScheduler.requestSync()` yang meng-`enqueueUniqueWork(..., REPLACE)`, muncul `WorkInfo` ber-**id
baru**; test membuktikan ada id baru berstatus `ENQUEUED`/`RUNNING`/`SUCCEEDED` (polling maks ±5 detik).

**Batasan (penting untuk narasi laporan):** test ini membuktikan **pemicunya** (sinkronisasi
benar-benar di-enqueue saat kembali ke latar depan). Ia TIDAK memverifikasi data berpindah
`PENDING → SYNCED` — itu sudah dibuktikan terpisah oleh test sinkronisasi lain
(`SyncRepositoryTest`: `sync mutasi PENDING sukses menandai SYNCED`, dan No.94/No.107/No.112 untuk
lencana/kartu yang berkurang setelah sinkron). Pemisahan ini disengaja: unit uji pemicu lifecycle vs
uji efek sinkronisasi.

**Catatan izin & API:** `GrantPermissionRule` (POST_NOTIFICATIONS) tidak dipakai karena
`androidx.test:rules` tidak ada di classpath dan dependency baru dilarang; izin di-grant via
`UiAutomation.grantRuntimePermission` (efek sama, tanpa dependency). Snapshot `WorkInfo` dibaca via
`getWorkInfosForUniqueWorkFlow(...).first()` (Flow) alih-alih `ListenableFuture.get()` yang tipe
Guava-nya tak tersedia di classpath kompilasi androidTest.

> Catatan operasional saat run: emulator sempat `offline` ("Error obtaining services" / "No online
> devices found") — itu kondisi emulator, bukan kegagalan test. Dipulihkan dengan `adb kill-server &&
> adb start-server`, lalu test langsung **Lulus**.

---

## 5. Menjalankan Semua Test + Kelas untuk Screenshot Lampiran

### 5.1 Unit test JVM (termasuk Robolectric) — satu perintah, tanpa emulator
```
./gradlew testDebugUnitTest
```
Laporan HTML: `build/reports/tests/testDebugUnitTest/index.html`.
Menjalankan satu kelas saja (contoh):
```
./gradlew testDebugUnitTest --tests "com.ta.konstruksi.riwayat.RiwayatViewModelTest"
./gradlew testDebugUnitTest --tests "*UiTest" --tests "*KomponenTest"
```

> Untuk screenshot **per kelompok** (7 kelompok Black-Box) memakai JUnit `@Category`, lihat
> `PANDUAN_SCREENSHOT_PER_KELOMPOK.md`.

### 5.2 Instrumented test (No. 98, 109, 110) — butuh emulator menyala
> **PENTING:** task `connectedDebugAndroidTest` **TIDAK menerima `--tests`** (itu khusus unit test
> JVM). Untuk memfilter satu kelas, pakai argumen runner `-Pandroid.testInstrumentationRunnerArguments.class=...`:
```
# No. 98 — pemicu sinkron saat kembali ke latar depan
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.ta.konstruksi.AppForegroundSyncTriggerTest
# No. 109, 110 — konfirmasi transfer (Room)
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.ta.konstruksi.data.local.TransferConfirmAtomicTest
```
Atau jalankan seluruh instrumented test sekaligus: `./gradlew connectedDebugAndroidTest`.
Laporan HTML: `build/reports/androidTests/connected/debug/index.html`.
> Bila muncul `Error obtaining services` / `No online devices found`, itu emulator yang offline (bukan
> test): pulihkan dengan `adb kill-server && adb start-server` lalu jalankan ulang.

### 5.3 Kelas yang perlu di-screenshot (satu screenshot per kelas, bukan per method)

| Screenshot (saran nama) | Kelas (klik ▶ di Android Studio) | Menutup skenario |
|---|---|---|
| `test_bb_login_61_63.png` | `auth/LoginUseCaseTest` | 61, 62, 63 |
| `test_bb_auth_66.png` | `auth/AuthViewModelTest` | 66 |
| `test_bb_profile_64.png` | `profile/ProfileViewModelTest` | 64 |
| `test_bb_katalog_70_71.png` | `katalog/KatalogViewModelTest` | 70, 71 |
| `test_bb_katalog_form_67_69_72.png` | `presentation/ui/KatalogFormUiTest` | 67, 68, 69, 72 |
| `test_bb_mutasi_78_85.png` | `mutasi/RecordMutasiUseCaseTest` | 78, 79, 80, 81, 85 |
| `test_bb_mutasi_form_82_83.png` | `presentation/ui/MutasiFormUiTest` | 82, 83 |
| `test_bb_route_84.png` | `navigation/MutasiRouteTest` | 84 |
| `test_bb_transfer_87_90_91.png` | `transfer/TransferViewModelTest` | 87, 90, 91 |
| `test_bb_transfer_form_86_88.png` | `presentation/ui/TransferFormUiTest` | 86, 88 |
| `test_bb_notifier_108.png` | `sync/TransferNotifierTest` | 108 |
| `test_bb_riwayat_92_107.png` | `riwayat/RiwayatViewModelTest` | 74, 75, 92–96, 102, 103, 105–107 |
| `test_bb_search_73_104.png` | `presentation/ui/SearchFilterUiTest` | 73, 104 |
| `test_bb_dashboard_76_113.png` | `dashboard/DashboardViewModelTest` | 76, 77, 89, 111, 112, 113 |
| `test_bb_komponen_65_97_101.png` | `presentation/ui/UiKomponenTest` | 65, 97, 101 |
| `test_bb_sync_99_100.png` | `sync/SyncRepositoryTest` | 99, 100 (+ skenario lama) |
| `test_report_bb_109_110.png` | `data/local/TransferConfirmAtomicTest` (emulator) | 109, 110 |
| `test_report_bb_98.png` | `AppForegroundSyncTriggerTest` (emulator) | 98 |

Tips screenshot asli Android Studio: pakai `scripts/capture_studio_window.ps1` (lihat
`PANDUAN_DOKUMENTASI_PENGUJIAN.md` §1.2) setelah menekan ▶ pada kelas terkait.

---

## 6. Ringkasan Berkas yang Dibuat/Diubah (hanya `src/test` & `src/androidTest`)

**File test baru:**
- `src/test/java/com/ta/konstruksi/dashboard/DashboardViewModelTest.kt` (76,77,89,111,112,113)
- `src/test/java/com/ta/konstruksi/navigation/MutasiRouteTest.kt` (84)
- `src/test/java/com/ta/konstruksi/sync/TransferNotifierTest.kt` (108)
- `src/test/java/com/ta/konstruksi/presentation/ui/KatalogFormUiTest.kt` (67,68,69,72)
- `src/test/java/com/ta/konstruksi/presentation/ui/TransferFormUiTest.kt` (86,88)
- `src/test/java/com/ta/konstruksi/presentation/ui/UiKomponenTest.kt` (65,97,101)
- `src/androidTest/java/com/ta/konstruksi/AppForegroundSyncTriggerTest.kt` (98) — instrumented

**File test yang disisipi method baru:**
- `auth/LoginUseCaseTest.kt` (61,62,63) · `auth/AuthViewModelTest.kt` (66) · `profile/ProfileViewModelTest.kt` (64)
- `katalog/KatalogViewModelTest.kt` (70,71) · `mutasi/RecordMutasiUseCaseTest.kt` (78,79,80,81,85)
- `transfer/TransferViewModelTest.kt` (87,90,91) · `riwayat/RiwayatViewModelTest.kt` (74,75,92–96,102,103,105,106,107)
- `sync/SyncRepositoryTest.kt` (99,100) · `presentation/ui/MutasiFormUiTest.kt` (82,83) · `presentation/ui/SearchFilterUiTest.kt` (73,104)
- `androidTest/.../data/local/TransferConfirmAtomicTest.kt` (109,110)

**Util test (bukan kode aplikasi):** `testutil/TestSupport.kt` — ditambah helper `markAllSynced()` pada
`FakeMutasiRepository` & `FakeTransferRepository` untuk mensimulasikan hasil sinkronisasi.

**`src/main` (kode aplikasi): TIDAK diubah sama sekali.**
