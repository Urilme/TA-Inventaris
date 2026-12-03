package com.ta.konstruksi.presentation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ta.konstruksi.presentation.ui.component.ConfirmActionDialog
import com.ta.konstruksi.presentation.ui.theme.InfoBg
import com.ta.konstruksi.presentation.ui.theme.Navy
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokKatalog
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compose UI test (Robolectric, JVM) untuk form Tambah Katalog. Mencerminkan predikat `canSave`
 * pada TambahKatalogScreen: kategori.isNotEmpty() && namaBarang.isNotBlank() && satuan.isNotEmpty().
 * Juga menguji pembatalan dialog konfirmasi (No.72) memakai komponen produksi ConfirmActionDialog.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class KatalogFormUiTest {

    @get:Rule
    val compose = createComposeRule()

    /** Mini-form yang memakai predikat canSave yang sama dengan TambahKatalogScreen. */
    private fun setForm(kategoriAwal: String, namaAwal: String, satuanAwal: String) {
        compose.setContent {
            var kategori by remember { mutableStateOf(kategoriAwal) }
            var nama by remember { mutableStateOf(namaAwal) }
            var satuan by remember { mutableStateOf(satuanAwal) }
            val canSave = kategori.isNotEmpty() && nama.isNotBlank() && satuan.isNotEmpty()
            Column {
                Box(Modifier.testTag("isiKategori").clickable { kategori = "alat" }) { Text("kat") }
                Box(Modifier.testTag("isiNama").clickable { nama = "Bor Listrik" }) { Text("nama") }
                Box(Modifier.testTag("isiSatuan").clickable { satuan = "unit" }) { Text("satuan") }
                Box(Modifier.testTag("simpan").clickable(enabled = canSave) {}) { Text("TAMBAH") }
            }
        }
    }

    /** BB-067: tambah barang dengan nama kosong → tombol simpan nonaktif. */
    @Test
    @Category(KelompokKatalog::class)
    fun `nama kosong menonaktifkan tombol simpan`() {
        setForm(kategoriAwal = "alat", namaAwal = "", satuanAwal = "unit")
        compose.onNodeWithTag("simpan").assertIsNotEnabled()
        compose.onNodeWithTag("isiNama").performClick()
        compose.onNodeWithTag("simpan").assertIsEnabled()
    }

    /** BB-068: tambah barang tanpa memilih satuan → tombol simpan nonaktif. */
    @Test
    @Category(KelompokKatalog::class)
    fun `satuan kosong menonaktifkan tombol simpan`() {
        setForm(kategoriAwal = "alat", namaAwal = "Bor Listrik", satuanAwal = "")
        compose.onNodeWithTag("simpan").assertIsNotEnabled()
        compose.onNodeWithTag("isiSatuan").performClick()
        compose.onNodeWithTag("simpan").assertIsEnabled()
    }

    /** BB-069: tambah barang tanpa memilih kategori → tombol simpan nonaktif. */
    @Test
    @Category(KelompokKatalog::class)
    fun `kategori kosong menonaktifkan tombol simpan`() {
        setForm(kategoriAwal = "", namaAwal = "Bor Listrik", satuanAwal = "unit")
        compose.onNodeWithTag("simpan").assertIsNotEnabled()
        compose.onNodeWithTag("isiKategori").performClick()
        compose.onNodeWithTag("simpan").assertIsEnabled()
    }

    /**
     * BB-072: membatalkan dialog konfirmasi tambah barang → tidak tersimpan (onConfirm tak dipanggil),
     * dan isian formulir tetap ada. Memakai komponen produksi ConfirmActionDialog.
     */
    @Test
    @Category(KelompokKatalog::class)
    fun `batal dialog tambah tidak menyimpan dan isian tetap ada`() {
        var saveCount = 0
        compose.setContent {
            var nama by rememberSaveable { mutableStateOf("") }
            var showConfirm by remember { mutableStateOf(false) }
            Column {
                BasicTextField(value = nama, onValueChange = { nama = it }, modifier = Modifier.testTag("nama"))
                Box(Modifier.testTag("simpan").clickable { showConfirm = true }) { Text("TAMBAH") }
                if (showConfirm) {
                    ConfirmActionDialog(
                        icon = Icons.Default.AddBox,
                        accent = Navy, accentBg = InfoBg,
                        title = "Tambah Barang Baru?",
                        message = "Pastikan belum ada di katalog.",
                        confirmLabel = "Ya, Tambah",
                        onDismiss = { showConfirm = false },
                        onConfirm = { saveCount++; showConfirm = false }
                    )
                }
            }
        }

        compose.onNodeWithTag("nama").performTextInput("Semen Portland 50 kg")
        compose.onNodeWithTag("simpan").performClick()   // buka dialog
        compose.onNodeWithText("Batal").performClick()   // batalkan (tombol produksi ConfirmActionDialog)

        compose.runOnIdle { assertEquals(0, saveCount) }                 // tidak tersimpan
        compose.onNodeWithTag("nama").assertTextEquals("Semen Portland 50 kg")  // isian tetap ada
    }
}
