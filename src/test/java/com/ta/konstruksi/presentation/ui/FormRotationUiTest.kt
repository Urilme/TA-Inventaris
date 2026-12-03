package com.ta.konstruksi.presentation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ta.konstruksi.domain.model.MasterKatalog
import com.ta.konstruksi.presentation.ui.component.JenisMutasiSaver
import com.ta.konstruksi.presentation.ui.component.KondisiBarangSaver
import com.ta.konstruksi.presentation.ui.component.MasterKatalogSaver
import com.ta.konstruksi.util.JenisMutasi
import com.ta.konstruksi.util.KondisiBarang
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokKetahanan
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compose UI test untuk skenario Black-Box No. 36: isian formulir tidak boleh hilang saat
 * perubahan konfigurasi (rotasi layar). [StateRestorationTester.emulateSavedInstanceStateRestore]
 * mensimulasikan siklus simpan-ke-Bundle lalu pulihkan — persis yang terjadi saat layar diputar.
 *
 * Menguji mekanisme produksi yang sama dipakai layar formulir: `rememberSaveable` untuk teks, dan
 * Saver kustom ([JenisMutasiSaver], [KondisiBarangSaver], [MasterKatalogSaver]) untuk enum &
 * data class. Tiap uji MENGUBAH nilai dulu (meniru input pengguna) baru memicu restore, sehingga
 * yang diperiksa benar-benar nilai terpulihkan, bukan nilai awal.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FormRotationUiTest {

    @get:Rule
    val compose = createComposeRule()

    /** Teks yang diketik (mis. lokasi penggunaan / penanggung jawab / nama barang) bertahan. */
    @Test
    @Category(KelompokKetahanan::class)
    fun teksInput_bertahanSetelahRotasi() {
        val restorationTester = StateRestorationTester(compose)
        restorationTester.setContent {
            var teks by rememberSaveable { mutableStateOf("") }
            BasicTextField(
                value = teks,
                onValueChange = { teks = it },
                modifier = Modifier.testTag("lokasi")
            )
        }

        compose.onNodeWithTag("lokasi").performTextInput("Lantai 3 - Area Cor")
        restorationTester.emulateSavedInstanceStateRestore()   // = rotasi layar
        compose.onNodeWithTag("lokasi").assertTextEquals("Lantai 3 - Area Cor")
    }

    /** Jumlah (mutableIntStateOf, mis. stepper transfer) bertahan setelah rotasi. */
    @Test
    @Category(KelompokKetahanan::class)
    fun jumlahInt_bertahanSetelahRotasi() {
        val restorationTester = StateRestorationTester(compose)
        restorationTester.setContent {
            var jumlah by rememberSaveable { mutableIntStateOf(1) }
            Column {
                Text(jumlah.toString(), modifier = Modifier.testTag("jumlah"))
                Text("naik", modifier = Modifier.testTag("naik").clickable { jumlah = 7 })
            }
        }

        compose.onNodeWithTag("naik").performClick()
        compose.onNodeWithTag("jumlah").assertTextEquals("7")
        restorationTester.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("jumlah").assertTextEquals("7")
    }

    /** Pilihan enum jenis mutasi (toggle Barang Masuk/Keluar) bertahan lewat Saver. */
    @Test
    @Category(KelompokKetahanan::class)
    fun jenisMutasiTerpilih_bertahanSetelahRotasi() {
        val restorationTester = StateRestorationTester(compose)
        restorationTester.setContent {
            var jenis by rememberSaveable(stateSaver = JenisMutasiSaver) {
                mutableStateOf(JenisMutasi.CHECK_IN)
            }
            Column {
                Text(jenis.name, modifier = Modifier.testTag("jenis"))
                Text("ubah", modifier = Modifier.testTag("ubah").clickable { jenis = JenisMutasi.CHECK_OUT })
            }
        }

        compose.onNodeWithTag("jenis").assertTextEquals("CHECK_IN")
        compose.onNodeWithTag("ubah").performClick()            // pengguna memilih Barang Keluar
        compose.onNodeWithTag("jenis").assertTextEquals("CHECK_OUT")
        restorationTester.emulateSavedInstanceStateRestore()   // = rotasi layar
        compose.onNodeWithTag("jenis").assertTextEquals("CHECK_OUT")  // pilihan tidak hilang
    }

    /** Pilihan enum kondisi barang (dropdown, khusus alat) bertahan lewat Saver. */
    @Test
    @Category(KelompokKetahanan::class)
    fun kondisiBarangTerpilih_bertahanSetelahRotasi() {
        val restorationTester = StateRestorationTester(compose)
        restorationTester.setContent {
            var kondisi by rememberSaveable(stateSaver = KondisiBarangSaver) {
                mutableStateOf(KondisiBarang.BAIK)
            }
            Column {
                Text(kondisi.name, modifier = Modifier.testTag("kondisi"))
                Text("ubah", modifier = Modifier.testTag("ubah").clickable { kondisi = KondisiBarang.RUSAK_BERAT })
            }
        }

        compose.onNodeWithTag("ubah").performClick()
        compose.onNodeWithTag("kondisi").assertTextEquals("RUSAK_BERAT")
        restorationTester.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("kondisi").assertTextEquals("RUSAK_BERAT")
    }

    /** Barang terpilih (data class MasterKatalog) bertahan lewat Saver, termasuk dari null. */
    @Test
    @Category(KelompokKetahanan::class)
    fun barangTerpilih_bertahanSetelahRotasi() {
        val contoh = MasterKatalog(
            sku_id = "SKU-9", kategori = "alat", nama_barang = "Bor Listrik",
            satuan = "unit", stok_lokal = 5, id_proyek = "PRJ-001"
        )
        val restorationTester = StateRestorationTester(compose)
        restorationTester.setContent {
            var item by rememberSaveable(stateSaver = MasterKatalogSaver) {
                mutableStateOf<MasterKatalog?>(null)
            }
            Column {
                Text(item?.nama_barang ?: "Belum dipilih", modifier = Modifier.testTag("barang"))
                Text("pilih", modifier = Modifier.testTag("pilih").clickable { item = contoh })
            }
        }

        compose.onNodeWithTag("barang").assertTextEquals("Belum dipilih")
        compose.onNodeWithTag("pilih").performClick()          // pengguna memilih barang
        compose.onNodeWithTag("barang").assertTextEquals("Bor Listrik")
        restorationTester.emulateSavedInstanceStateRestore()   // = rotasi layar
        compose.onNodeWithTag("barang").assertTextEquals("Bor Listrik")  // pilihan tidak hilang
    }
}
