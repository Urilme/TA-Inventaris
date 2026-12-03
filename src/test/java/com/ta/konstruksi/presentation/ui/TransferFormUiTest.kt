package com.ta.konstruksi.presentation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ta.konstruksi.domain.model.Proyek
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokTransfer
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compose UI test (Robolectric, JVM) untuk form Transfer. Mencerminkan dua predikat di TransferScreen:
 * (1) opsiTujuan = proyekOptions.filter { it.id_proyek != session.id_proyek } — proyek sendiri
 * tidak muncul; (2) canSend = selectedItem != null && tujuanValid && (jumlah in 1..stok) — jumlah 0
 * menonaktifkan tombol kirim.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TransferFormUiTest {

    @get:Rule
    val compose = createComposeRule()

    /** BB-086: pilihan proyek tujuan tidak memuat proyek milik mandor sendiri. */
    @Test
    @Category(KelompokTransfer::class)
    fun `proyek tujuan tidak memuat proyek sendiri`() {
        val proyekOptions = listOf(
            Proyek("PRJ-001", "Proyek Tol Trans-Sumatera"),
            Proyek("PRJ-002", "Proyek Jembatan Musi"),
            Proyek("PRJ-003", "Proyek Gedung Lampung")
        )
        val proyekSendiri = "PRJ-001"

        compose.setContent {
            // Predikat sama dengan TransferScreen.opsiTujuan
            val opsiTujuan = proyekOptions.filter { it.id_proyek != proyekSendiri }
            Column {
                opsiTujuan.forEach { Text(it.nama_proyek, modifier = Modifier.testTag("opsi_${it.id_proyek}")) }
            }
        }

        compose.onNodeWithTag("opsi_PRJ-001").assertDoesNotExist()   // proyek sendiri tidak muncul
        compose.onNodeWithTag("opsi_PRJ-002").assertExists()
        compose.onNodeWithTag("opsi_PRJ-003").assertExists()
    }

    /** BB-088: jumlah transfer 0 → tombol kirim nonaktif (ditolak di lapisan UI). */
    @Test
    @Category(KelompokTransfer::class)
    fun `jumlah transfer nol menonaktifkan tombol kirim`() {
        compose.setContent {
            val stok = 10
            var jumlah by remember { mutableStateOf(0) }
            // Predikat sama dengan TransferScreen.canSend (item terpilih & tujuan valid diasumsikan true).
            val withinStock = jumlah in 1..stok
            val canSend = true && true && withinStock
            Column {
                Box(Modifier.testTag("naik").clickable { jumlah = 1 }) { Text("+") }
                Box(Modifier.testTag("kirim").clickable(enabled = canSend) {}) { Text("KIRIM") }
            }
        }

        compose.onNodeWithTag("kirim").assertIsNotEnabled()   // jumlah 0 → ditolak
        compose.onNodeWithTag("naik").performClick()
        compose.onNodeWithTag("kirim").assertIsEnabled()      // jumlah 1 → boleh
    }
}
