package com.ta.konstruksi.presentation.ui.component

import com.ta.konstruksi.presentation.viewmodel.SyncFeedback

/**
 * Pesan Snackbar untuk hasil gestur tarik-untuk-menyegarkan. Dipakai bersama oleh Riwayat &
 * Transfer Masuk agar kalimatnya konsisten. Kasus gagal/luring sengaja menegaskan data TIDAK
 * hilang dan pengiriman ulang berjalan otomatis — supaya pengguna tidak menarik ulang berkali-kali.
 */
fun syncFeedbackMessage(feedback: SyncFeedback): String = when (feedback) {
    is SyncFeedback.Synced -> "${feedback.count} data tersinkron"
    SyncFeedback.AllSynced -> "Semua data sudah tersinkron"
    SyncFeedback.NoConnection ->
        "Belum ada koneksi, data akan dikirim otomatis saat jaringan tersedia"
}
