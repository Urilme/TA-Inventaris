package com.ta.konstruksi.presentation.viewmodel

/**
 * Hasil satu gestur tarik-untuk-menyegarkan, dipancarkan ViewModel sebagai event sekali-pakai
 * agar lapisan UI menampilkannya lewat Snackbar. Ini murni umpan balik atas sinkronisasi yang
 * memang sudah otomatis — bukan tombol sync manual (F-MA-009 tetap terpenuhi).
 */
sealed interface SyncFeedback {
    /** Sinkronisasi berhasil dan [count] data tertunda berhasil dikirim. */
    data class Synced(val count: Int) : SyncFeedback

    /** Sinkronisasi berhasil tetapi memang tidak ada data tertunda untuk dikirim. */
    data object AllSynced : SyncFeedback

    /**
     * Tidak ada koneksi (atau pengiriman belum tuntas). Data lokal TIDAK hilang dan akan dikirim
     * ulang otomatis saat jaringan tersedia — pengguna tidak perlu menarik ulang berkali-kali.
     */
    data object NoConnection : SyncFeedback
}
