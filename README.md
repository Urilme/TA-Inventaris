# SKN Inventaris

Aplikasi Android untuk mandor PT Sahabat Konstruksi Nusantara yang mencatat keluar masuknya alat, bahan, dan scaffolding di proyek. Di lokasi tanpa sinyal, mandor tetap dapat mencatat transaksi dan melihat stok di ponsel. Saat koneksi kembali, aplikasi mengirim perubahan ke Cloud Firestore agar kantor dapat melihat data dari lapangan.

Repositori ini merupakan bagian dari Tugas Akhir **Pengembangan Aplikasi Mobile Monitoring Aset dan Inventaris Konstruksi Berbasis Sinkronisasi Asinkron pada PT Sahabat Konstruksi Nusantara**, oleh Christopher Benaya Tampubolon, Program Studi Teknik Informatika, Institut Teknologi Sumatera.

## Fitur

| Fitur | Kegunaan bagi mandor |
| --- | --- |
| Autentikasi dan sesi | Login pertama saat online, lalu menggunakan sesi lokal saat bekerja offline. |
| Katalog dan dashboard | Melihat daftar barang, jumlah stok, dan peringatan stok minimum per proyek. |
| Mutasi inventaris | Mencatat barang masuk atau keluar beserta jumlah, lokasi penggunaan, dan penanggung jawab. Khusus alat, mandor juga mencatat kondisinya. |
| Transfer antarproyek | Mengirim barang ke proyek lain dan mengonfirmasi penerimaan di proyek tujuan. |
| Riwayat transaksi | Menelusuri mutasi dan transfer serta memeriksa status sinkronisasinya. |
| Sinkronisasi latar belakang | Mengirim transaksi yang tertunda dan mengambil perubahan dari server ketika koneksi tersedia. |

## Alur satu transaksi offline

Misalnya, stok di ponsel menunjukkan 10 sak semen. Ketika mandor mencatat pemakaian 3 sak tanpa sinyal, aplikasi menyimpan transaksi di **Room** dan memperbarui stok lokal menjadi 7. Transaksi berstatus `PENDING`, sementara kantor masih melihat data dari sinkronisasi terakhir.

Saat jaringan tersedia, **WorkManager** menjalankan sinkronisasi. Status transaksi berubah menjadi `IN_TRANSIT` saat dikirim, lalu `SYNCED` setelah pengiriman berhasil. Jika pengiriman gagal, transaksi dapat dicoba kembali. Saat mengambil data dari **Cloud Firestore**, aplikasi menggunakan penanda waktu sinkronisasi terakhir agar hanya perubahan terbaru yang perlu diambil (*delta sync*).

## Menjalankan aplikasi

1. Buka direktori utama repositori di Android Studio. Modul aplikasi berada langsung di direktori ini. Gunakan JDK 17, pasang Android SDK Platform 35, dan sesuaikan `sdk.dir` di `local.properties` dengan lokasi SDK pada komputer.
2. Untuk memakai proyek Firebase sendiri, daftarkan aplikasi Android dengan ID `com.ta.konstruksi`, lalu letakkan konfigurasi `google-services.json` dari proyek tersebut di direktori utama, sejajar dengan `build.gradle.kts`. Aktifkan **Email/Password** di Firebase Authentication dan buat basis data Cloud Firestore. Terapkan [aturan akses](firestore.rules) dan [indeks](firestore.indexes.json) di proyek itu.
3. Siapkan akun mandor dan proyek uji. Aplikasi menerima nama pengguna, sedangkan Firebase Authentication menggunakan alamat dengan pola `<username>@skn.app`. Dokumen Firestore `users/{uid}` menggunakan UID akun tersebut dan memuat `role` bernilai `mandor`, `id_proyek`, serta `nama_proyek`. Pastikan proyek yang ditugaskan tersedia di koleksi `proyek`.
4. Jalankan **Gradle Sync**, pilih emulator atau perangkat Android 8.0 (API 26) ke atas, lalu tekan **Run**. Lakukan login pertama saat perangkat terhubung ke internet.

Untuk membangun dan memasang versi debug dari PowerShell dengan perangkat yang sudah terhubung:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat installDebug
```

## Struktur kode

Aplikasi menggunakan Kotlin dan Jetpack Compose dengan pola MVVM. Dari [paket utama aplikasi](src/main/java/com/ta/konstruksi), alur pencatatan dapat ditelusuri melalui direktori berikut.

| Direktori | Isi |
| --- | --- |
| [presentation](src/main/java/com/ta/konstruksi/presentation) | Layar Compose, navigasi, dan ViewModel. |
| [domain](src/main/java/com/ta/konstruksi/domain) | Model, aturan pencatatan, dan antarmuka repository. |
| [data](src/main/java/com/ta/konstruksi/data) | Implementasi repository, basis data Room, dan akses Firestore. |
| [sync](src/main/java/com/ta/konstruksi/sync) | Penjadwalan dan pelaksanaan sinkronisasi melalui WorkManager. |
| [di](src/main/java/com/ta/konstruksi/di) | Konfigurasi dependensi melalui Hilt. |

## Pengujian

Jalankan pengujian Android dari direktori utama. Perintah kedua memerlukan emulator atau perangkat yang terhubung.

```powershell
.\gradlew.bat testDebugUnitTest
.\gradlew.bat connectedDebugAndroidTest
```

Pengujian aturan akses Firestore dan autentikasi memiliki [panduan Firebase Emulator](firestore-tests/README.md) tersendiri.

Dalam penelitian, enam fitur dibangun bertahap dengan *Feature-Driven Development* (FDD) untuk memenuhi 25 kebutuhan fungsional. Tabel berikut merangkum hasil pengujian dalam laporan Tugas Akhir menggunakan emulator, data simulasi, dan kondisi jaringan yang disimulasikan.

| Pengujian | Uji pertama | Uji ulang setelah perbaikan |
| --- | ---: | ---: |
| Black-box (perilaku fungsional dan ketahanan aplikasi) | 110/113 skenario | 113/113 skenario |
| Concurrency (operasi yang berlangsung bersamaan) | 9/10 skenario | 10/10 skenario |

Pada uji konkurensi awal, transfer dan mutasi pada barang yang sama sempat membuat stok negatif. Setelah pemeriksaan dan pengurangan stok dijalankan dalam satu transaksi, skenario tersebut lulus uji ulang. Dampak aplikasi terhadap waktu pelaporan di proyek masih perlu diukur melalui uji lapangan.
