package com.ta.konstruksi.presentation.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ta.konstruksi.util.SearchFilter
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokKatalog
import com.ta.konstruksi.kelompok.KelompokRiwayat
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compose UI test untuk pencarian katalog/riwayat, memakai predikat produksi
 * [SearchFilter.matchesKatalog] yang sama. Dijalankan di JVM lewat Robolectric (SDK 34).
 *
 * Mencakup: filter reaktif sesuai kata kunci, kata kunci tak dikenal → daftar kosong, dan
 * payload SQL diperlakukan literal (String.contains in-memory, bukan kueri SQL).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SearchFilterUiTest {

    @get:Rule
    val compose = createComposeRule()

    private data class Item(val nama: String, val kategori: String)

    private val katalog = listOf(
        Item("Semen Gresik", "bahan"),
        Item("Paku Beton", "bahan"),
        Item("Bor Listrik", "alat")
    )

    @Composable
    private fun LayarPencarian() {
        var query by remember { mutableStateOf("") }
        val filtered = katalog.filter { SearchFilter.matchesKatalog(it.nama, it.kategori, query) }
        Column {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.testTag("cari")
            )
            if (filtered.isEmpty()) {
                Text("Tidak ada barang yang cocok", modifier = Modifier.testTag("kosong"))
            }
            filtered.forEach { Text(it.nama, modifier = Modifier.testTag("item_${it.nama}")) }
        }
    }

    /** No. 19 — mengetik kata kunci menyaring daftar secara reaktif. */
    @Test
    @Category(KelompokRiwayat::class)
    fun filterPencarian_menyaringDaftarSecaraReaktif() {
        compose.setContent { LayarPencarian() }

        compose.onNodeWithTag("cari").performTextInput("semen")
        compose.onNodeWithTag("item_Semen Gresik").assertExists()
        compose.onNodeWithTag("item_Paku Beton").assertDoesNotExist()
        compose.onNodeWithTag("item_Bor Listrik").assertDoesNotExist()
    }

    /** No. 26 — kata kunci yang tak ada di katalog menghasilkan daftar kosong. */
    @Test
    @Category(KelompokKatalog::class)
    fun pencarianFiktif_menghasilkanDaftarKosong() {
        compose.setContent { LayarPencarian() }

        compose.onNodeWithTag("cari").performTextInput("barangtidakada123")
        compose.onNodeWithTag("kosong").assertExists()
        compose.onNodeWithTag("item_Semen Gresik").assertDoesNotExist()
    }

    /** No. 27 — payload SQL diperlakukan sebagai teks literal (in-memory), aman tanpa force close. */
    @Test
    @Category(KelompokKatalog::class)
    fun injeksiKarakterPencarian_ditanganiAmanTanpaCrash() {
        compose.setContent { LayarPencarian() }

        compose.onNodeWithTag("cari").performTextInput("'; DROP TABLE master_katalog;--")
        // Tidak ada baris yang memuat string literal tersebut → daftar kosong, aplikasi tetap hidup.
        compose.onNodeWithTag("kosong").assertExists()
        compose.onNodeWithTag("item_Semen Gresik").assertDoesNotExist()
    }

    // ================== Skenario Black-Box No. 73, 104 ==================

    /** BB-073: mencari barang berdasarkan NAMA KATEGORI → barang dengan kategori itu tampil. */
    @Test
    @Category(KelompokKatalog::class)
    fun `pencarian berdasarkan kategori menampilkan barang kategori itu`() {
        compose.setContent { LayarPencarian() }

        compose.onNodeWithTag("cari").performTextInput("bahan")
        compose.onNodeWithTag("item_Semen Gresik").assertExists()      // kategori "bahan"
        compose.onNodeWithTag("item_Paku Beton").assertExists()        // kategori "bahan"
        compose.onNodeWithTag("item_Bor Listrik").assertDoesNotExist() // kategori "alat"
    }

    private data class Riwayat(val label: String, val sku: String)

    @Composable
    private fun LayarRiwayat() {
        var query by remember { mutableStateOf("") }
        val data = listOf(
            Riwayat("Semen Portland", "SKU-AAA111"),
            Riwayat("Bor Listrik", "SKU-BBB222")
        )
        val filtered = data.filter { SearchFilter.matchesRiwayat(it.label, it.sku, query) }
        Column {
            BasicTextField(value = query, onValueChange = { query = it }, modifier = Modifier.testTag("cari"))
            filtered.forEach { Text(it.label, modifier = Modifier.testTag("riwayat_${it.sku}")) }
        }
    }

    /** BB-104: mencari riwayat berdasarkan SKU → transaksi dengan SKU itu tampil. */
    @Test
    @Category(KelompokRiwayat::class)
    fun `pencarian riwayat berdasarkan SKU menampilkan transaksi SKU itu`() {
        compose.setContent { LayarRiwayat() }

        compose.onNodeWithTag("cari").performTextInput("SKU-AAA111")
        compose.onNodeWithTag("riwayat_SKU-AAA111").assertExists()
        compose.onNodeWithTag("riwayat_SKU-BBB222").assertDoesNotExist()
    }
}
