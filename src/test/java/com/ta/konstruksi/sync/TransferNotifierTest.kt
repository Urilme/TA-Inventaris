package com.ta.konstruksi.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.ta.konstruksi.testutil.transferProyek
import org.junit.Before
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokTransfer
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * BB-108: sinkronisasi berulang dengan transfer masuk yang SAMA hanya memunculkan notifikasi sekali.
 * TransferNotifier menyimpan id yang sudah dinotifikasi di SharedPreferences (anti-duplikat), jadi
 * panggilan kedua untuk transfer yang sama mengembalikan 0 (tidak memberi notifikasi ulang).
 * Dijalankan di JVM via Robolectric (butuh Context + SharedPreferences + NotificationManager).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class TransferNotifierTest {

    private lateinit var notifier: TransferNotifier

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        notifier = TransferNotifier(context)
        notifier.ensureChannel()
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `transfer masuk yang sama hanya dinotifikasi sekali`() {
        val t = transferProyek(id = "TR-1", nama = "Bor", tujuan = "Proyek A")

        val pertama = notifier.notifyIncoming(listOf(t))
        val kedua = notifier.notifyIncoming(listOf(t))   // siklus sync berikutnya, transfer sama

        assertThat(pertama).isEqualTo(1)   // notifikasi diberikan sekali
        assertThat(kedua).isEqualTo(0)     // tidak ada notifikasi ulang (anti-duplikat)
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `transfer masuk yang benar-benar baru tetap dinotifikasi`() {
        notifier.notifyIncoming(listOf(transferProyek(id = "TR-1", nama = "Bor", tujuan = "Proyek A")))
        val baru = notifier.notifyIncoming(listOf(transferProyek(id = "TR-2", nama = "Gerinda", tujuan = "Proyek A")))
        assertThat(baru).isEqualTo(1)   // id berbeda → tetap diberitahukan
    }
}
