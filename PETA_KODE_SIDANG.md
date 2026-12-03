# Peta Kode Aplikasi — Bahan Belajar Sidang

Semua path relatif terhadap `app/src/main/java/com/ta/konstruksi/`.
Cari file cepat di Android Studio: **Ctrl+Shift+N**. Cari fungsi: **Ctrl+Shift+Alt+N**.
Lompat ke definisi: **Ctrl+B**. Dari interface ke implementasi: **Ctrl+Alt+B**. Siapa yang memanggil: **Alt+F7**.

---

## 0. Cara membaca arsitektur (MVVM + Clean Architecture)

Setiap fitur selalu turun lewat lapisan yang sama:

```
Screen (tampilan)  →  ViewModel (state & aksi)  →  UseCase (aturan bisnis)
   →  Repository (kontrak, domain/)  →  RepositoryImpl (data/)
        ├─ Dao + Entity  (Room, lokal)
        └─ FirestoreDataSource (cloud)
```

| Lapisan | Folder | Isi |
|---|---|---|
| Presentation | `presentation/ui/`, `presentation/viewmodel/` | Tampilan Compose & ViewModel |
| Domain | `domain/model/`, `domain/repository/`, `domain/usecase/` | Model, kontrak repository, validasi bisnis |
| Data | `data/local/`, `data/remote/`, `data/repository/` | Room, Firestore, implementasi repository |
| Sinkronisasi | `sync/` | WorkManager, penjadwal, notifikasi |
| Injeksi | `di/` | Modul Hilt yang menyambungkan semua kelas |
| Utilitas | `util/` | Konstanta, enum, UUID, validasi input, hash kata sandi |

---

## 1. Autentikasi & Sesi Offline (F1)

**Alur:** Login online → Firebase Auth → ambil profil `users/{uid}` → simpan sesi ke Room (beserta hash kata sandi). Bila jaringan gagal → login luring dengan mencocokkan hash di Room.

| File | Fungsi kunci | Peran |
|---|---|---|
| `presentation/ui/auth/LoginScreen.kt` | — | Form username & kata sandi |
| `presentation/viewmodel/AuthViewModel.kt` | `login()`, `logout()` | Memanggil use case; memicu sync awal setelah login |
| `domain/usecase/auth/LoginUseCase.kt` | `invoke()` | Validasi input sebelum ke repository |
| `domain/usecase/auth/LogoutUseCase.kt` | `invoke()` | Logout |
| `data/repository/AuthRepositoryImpl.kt` | `login()` | `signInWithEmailAndPassword`, `getIdToken`, simpan sesi |
| | `loginLuring()`, `verifikasiLuring()` | Login tanpa internet (dipicu `FirebaseNetworkException`) |
| | `buatSesiDari()` | Membentuk sesi dari profil Firestore (`id_proyek`, `nama_proyek`) |
| | `logout()`, `getLocalSession()` | Hapus / baca sesi lokal |
| `util/PasswordHasher.kt` | `hash()`, `verify()` | PBKDF2 + salt untuk verifikasi luring |
| `data/remote/FirestoreDataSource.kt` | `fetchUserProfile()` | Baca dokumen `users/{uid}` |
| `data/local/dao/UserSessionDao.kt` | `upsert()`, `getSession()`, `clearSession()` | Tabel `user_session` |
| `util/Constants.kt` | `AUTH_DOMAIN` | Username → email sintetis `<username>@skn.app` |
| `presentation/ui/profile/ProfileScreen.kt`, `viewmodel/ProfileViewModel.kt` | `logout()` | Halaman profil + peringatan data PENDING |

---

## 2. Katalog & SKU (F2)

| File | Fungsi kunci | Peran |
|---|---|---|
| `presentation/ui/katalog/KatalogScreen.kt` | — | Daftar, pencarian, chip kategori |
| `presentation/ui/katalog/TambahKatalogScreen.kt` | — | Form tambah barang |
| `presentation/ui/katalog/DetailBarangScreen.kt` | — | Detail + riwayat per barang |
| `presentation/viewmodel/KatalogViewModel.kt` | `tambahKatalog()`, `hapusKatalog()` | Simpan barang; tolak hapus bila punya riwayat |
| `data/repository/KatalogRepositoryImpl.kt` | `upsertKatalog()`, `hasRiwayatMutasi()` | Simpan dgn `sync_status = PENDING`, scope per proyek |
| `data/local/dao/MasterKatalogDao.kt` | `getAllKatalog()`, `upsert()`, `delete()` | Tabel `master_katalog` |
| `util/UuidGenerator.kt` | `generateSkuId()` | SKU `"SKU-" + 8 hex` |
| `util/Constants.kt` | `KategoriBarang.ALL`, `label()` | Tiga kategori tetap |
| `util/SearchFilter.kt` | `matchesKatalog()` | Logika pencarian |

---

## 3. Dashboard (F2)

| File | Fungsi kunci | Peran |
|---|---|---|
| `presentation/ui/dashboard/DashboardScreen.kt` | — | Kartu statistik, stok rendah, transfer masuk |
| `presentation/viewmodel/DashboardViewModel.kt` | `uiState` (combine) | Hitung mutasi hari ini, stok ≤ 1,5× minimum, data pending — **semua dari Room, tanpa jaringan** |
| `presentation/viewmodel/PendingSync.kt` | `buildPendingSyncItems()` | Daftar item belum tersinkron |

---

## 4. Pencatatan Mutasi (F3)

**Alur:** Form → `MutasiViewModel.recordMutasi()` → `RecordMutasiUseCase` (validasi) → `recordMutasiAtomic()` (simpan log + ubah stok dalam 1 transaksi) → `requestSync()`.

| File | Fungsi kunci | Peran |
|---|---|---|
| `presentation/ui/mutasi/MutasiScreen.kt` | — | Form check-in/out; dropdown kondisi hanya untuk alat |
| `presentation/viewmodel/MutasiViewModel.kt` | `recordMutasi()` | Kirim ke use case, lalu picu sync |
| `domain/usecase/mutasi/RecordMutasiUseCase.kt` | `invoke()` | **Validasi:** penanggung jawab & lokasi wajib, kondisi wajib untuk `alat` dan `null` untuk lainnya, stok tidak minus |
| `data/repository/MutasiRepositoryImpl.kt` | `recordMutasiWithStock()` | Meneruskan ke DAO |
| `data/local/dao/LogMutasiDao.kt` | `recordMutasiAtomic()` (`@Transaction`) | Insert log + update stok sekaligus; gagal → rollback |
| `util/FormInput.kt` | `sanitizeJumlah()`, `isKondisiRequired()`, `canSaveMutasi()` | Validasi di antarmuka |
| `presentation/ui/component/FormSavers.kt` | — | Isian form bertahan saat layar diputar |

---

## 5. Transfer Aset Antar Proyek (F4)

| File | Fungsi kunci | Peran |
|---|---|---|
| `presentation/ui/transfer/TransferScreen.kt` | — | Form kirim (proyek tujuan dipilih dari registry) |
| `presentation/ui/transfer/TransferMasukScreen.kt` | — | Daftar transfer `IN_TRANSIT` ke proyek aktif |
| `presentation/ui/transfer/TransferDetailScreen.kt` | — | Detail + tombol Konfirmasi Terima / Batalkan |
| `presentation/viewmodel/TransferViewModel.kt` | `createTransfer()`, `confirmTransfer()`, `cancelTransfer()` | Aksi tiga status transfer |
| `data/repository/TransferRepositoryImpl.kt` | `createTransfer()`, `confirmReceiveAtomic()`, `cancelAtomic()` | Meneruskan ke DAO |
| `data/local/dao/TransferProyekDao.kt` | `buatTransferAtomik()` | Stok asal berkurang + transfer `IN_TRANSIT` |
| | `konfirmasiTerimaAtomik()` | Status `SELESAI` + stok tujuan bertambah (cegah konfirmasi ganda) |
| | `batalkanAtomik()` | Status `DIBATALKAN` + stok asal dikembalikan |
| `sync/TransferNotifier.kt` | `notifyIncoming()` | Notifikasi "aset masuk" |

---

## 6. Riwayat & Status Sinkronisasi (F5)

| File | Fungsi kunci | Peran |
|---|---|---|
| `presentation/ui/riwayat/RiwayatScreen.kt` | — | Daftar + bottom sheet filter |
| `presentation/viewmodel/RiwayatViewModel.kt` | `riwayatList`, `setFilter()`, `setJenisFilter()`, `setHanyaTransfer()`, `loadMore()`, `refresh()` | Gabung mutasi + transfer, filter, paginasi, umpan balik sync |
| `presentation/ui/component/SyncStatusBadge.kt` | — | Badge PENDING / IN_TRANSIT / SYNCED |
| `util/SearchFilter.kt` | `matchesRiwayat()` | Pencarian riwayat |

---

## 7. Basis Data Lokal (Room)

| File | Isi |
|---|---|
| `data/local/KonstruksiDatabase.kt` | Daftar entity, versi DB (10), akses DAO |
| `data/local/entity/*Entity.kt` | Struktur tabel; **FK `ON DELETE RESTRICT`** ada di `LogMutasiEntity` & `MasterKatalogEntity` |
| `data/local/dao/*Dao.kt` | Query SQL & fungsi `@Transaction` |
| `di/DatabaseModule.kt` | `MIGRATION_1_2` … `MIGRATION_9_10`, `provideDatabase()` |
| `data/local/dao/ProyekDao.kt` | `replaceAll()` — upsert registry proyek, hapus yang tak dipakai |
| `util/SyncStatus.kt` | Enum `SyncStatus`, `JenisMutasi`, `StatusTransfer`, `KondisiBarang` |

---

## 8. Antar Data: Lokal → Cloud (PUSH)

**Alur:** ambil maks. 50 data `PENDING` → tandai `IN_TRANSIT` → tulis ke Firestore → `SYNCED`; bila gagal → kembali `PENDING` (retry).

| File | Fungsi kunci | Peran |
|---|---|---|
| `domain/usecase/sync/TriggerSyncUseCase.kt` | `invoke()` | Urutan: push katalog → mutasi → transfer, lalu pull |
| `data/repository/SyncRepositoryImpl.kt` | `syncPendingKatalog()`, `syncPendingMutasi()`, `syncPendingTransfer()` | State machine PENDING → IN_TRANSIT → SYNCED / rollback |
| `data/local/dao/LogMutasiDao.kt` (dan DAO lain) | `getPendingBatch()`, `updateSyncStatus()` | Ambil antrean & ubah status |
| `data/remote/FirestoreDataSource.kt` | `uploadKatalog()`, `uploadMutasi()`, `uploadTransfer()`, `toMap()` | `.set()` ke dokumen ber-ID UUID (idempoten) + `server_timestamp`, `updated_by` |
| `util/Constants.kt` | `SYNC_BATCH_SIZE` | Ukuran batch (50) |

---

## 9. Antar Data: Cloud → Lokal (PULL, Delta Sync, LWW)

| File | Fungsi kunci | Peran |
|---|---|---|
| `data/repository/SyncRepositoryImpl.kt` | `pullLatestKatalog()`, `pullLatestMutasi()`, `pullLatestTransfer()`, `pullLatestProyek()` | Tarik hanya data berubah sejak kursor terakhir |
| | `bolehTimpa()` | **Aturan LWW:** data lokal PENDING/IN_TRANSIT tidak ditimpa; SYNCED ditimpa bila `local_timestamp` server lebih baru |
| `data/remote/FirestoreDataSource.kt` | `pullKatalog()`, `pullMutasi()`, `pullTransfer()`, `pullProyek()` | Query `whereGreaterThan("server_timestamp", kursor)` per proyek |
| `data/local/dao/UserSessionDao.kt` | `updateLastSync()`, `updateLastSyncMutasi()`, `updateLastSyncTransfer()` | Simpan kursor delta per koleksi |

---

## 10. Penjadwalan Sinkronisasi (WorkManager)

| File | Fungsi kunci | Peran |
|---|---|---|
| `sync/worker/SyncWorker.kt` | `doWork()` | Jalankan sync; `retry` < 3×, lalu `failure`; lewati bila belum login |
| | `buildPeriodicRequest()`, `buildOneTimeRequest()` | Constraint `NetworkType.CONNECTED`, backoff eksponensial 30 dtk |
| `sync/SyncScheduler.kt` | `requestSync()`, `observeSyncing()` | Sync sekali-jalan (unique work, REPLACE) + status untuk indikator |
| `KonstruksiApp.kt` | `schedulePeriodikSync()` | Sync periodik 15 menit |
| `MainActivity.kt` | `onStart()` | Sync saat aplikasi kembali ke depan |
| `presentation/ui/component/AppPullToRefresh.kt` | `AppPullToRefreshBox()` | Tarik-untuk-refresh (opsional, mempercepat pemicu) |

**Pemicu sync:** jaringan tersedia · setelah tiap operasi tulis · periodik 15 menit · aplikasi dibuka · setelah login · tarik-untuk-refresh.

---

## 11. Deteksi Jaringan & Navigasi

| File | Fungsi kunci | Peran |
|---|---|---|
| `presentation/navigation/AppNavigation.kt` | `AppNavigation()`, `rememberIsOnline()` | Rute semua halaman; status online/offline |
| `presentation/ui/component/NetworkBadge.kt` | — | Badge ONLINE / OFFLINE |
| `presentation/ui/component/AppBottomBar.kt` | — | Navigasi bawah |

---

## 12. Dependency Injection (Hilt)

| File | Fungsi kunci | Peran |
|---|---|---|
| `di/DatabaseModule.kt` | `provideDatabase()`, `provide*Dao()` | Menyediakan Room & DAO |
| `di/FirestoreModule.kt` | `provideFirestore()`, `provideFirestoreDataSource()` | Menyediakan Firestore |
| `di/AuthModule.kt` | `provideFirebaseAuth()` | Menyediakan Firebase Auth |
| `di/RepositoryModule.kt` | `bind*Repository()` | Menyambungkan interface `domain/repository` ke `*Impl` |

---

## 13. Pengujian

| Lokasi | Isi |
|---|---|
| `src/test/java/com/ta/konstruksi/<fitur>/` | Tes JVM per fitur (JUnit4, Robolectric, MockK, Truth, Turbine, work-testing) |
| `src/test/.../kelompok/` | Label kategori kelompok Black-Box (`@Category`) |
| `src/androidTest/...` | Tes di emulator (Room in-memory, `ActivityScenario`) |
| `scripts/stress_test_sync.py` | Stress test 100 penulis serentak (Firestore REST API) |
| `.run/` | Run configuration per kelompok pengujian |

---

## Contekan jawaban singkat

- **"Di mana data dikirim ke cloud?"** → `SyncRepositoryImpl.syncPendingMutasi()` → `FirestoreDataSource.uploadMutasi()`.
- **"Bagaimana konflik diselesaikan?"** → `SyncRepositoryImpl.bolehTimpa()` (LWW berdasarkan `local_timestamp`).
- **"Bagaimana stok tidak minus?"** → `RecordMutasiUseCase.invoke()` + `LogMutasiDao.recordMutasiAtomic()`.
- **"Bagaimana integritas dijaga kalau Firestore tidak punya FK?"** → FK `RESTRICT` di `data/local/entity/` + `@Transaction` di DAO.
- **"Bagaimana bisa login tanpa internet?"** → `AuthRepositoryImpl.loginLuring()` + `PasswordHasher.verify()`.
- **"Kapan sync berjalan?"** → `SyncWorker`, `SyncScheduler.requestSync()`, `KonstruksiApp`, `MainActivity.onStart()`.
- **"Kenapa data tidak hilang saat gagal kirim?"** → status dikembalikan ke `PENDING` di `syncPending*()`, worker `retry` dengan backoff.
