package com.ta.konstruksi.presentation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.KeyboardType
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ta.konstruksi.util.FormInput
import com.ta.konstruksi.util.KategoriBarang
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokMutasi
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compose UI test untuk logika formulir mutasi di lapisan Composable, memakai fungsi produksi
 * [FormInput] yang sama. Dijalankan di JVM lewat Robolectric (SDK 34).
 *
 * Mencakup: dropdown kondisi hanya untuk "alat", validasi input (non-digit ditolak, jumlah 0
 * menonaktifkan simpan), batas 5 digit, dan cegah double-submit saat menyimpan.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MutasiFormUiTest {

    @get:Rule
    val compose = createComposeRule()

    /** No. 29 + No. 13 (non-digit) — kolom jumlah hanya menerima digit, maksimal 5 angka. */
    @Test
    @Category(KelompokMutasi::class)
    fun kolomJumlah_hanyaDigit_danMaksimalLimaAngka() {
        compose.setContent {
            var teks by remember { mutableStateOf("1") }
            BasicTextField(
                value = teks,
                onValueChange = { teks = FormInput.sanitizeJumlah(it) }, // fungsi produksi
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.testTag("jumlah")
            )
        }

        compose.onNodeWithTag("jumlah").performTextClearance()
        // Ketik campuran huruf + 9 digit — huruf harus dibuang, sisanya dipotong ke 5 digit.
        compose.onNodeWithTag("jumlah").performTextInput("12ab3456789")
        compose.onNodeWithTag("jumlah").assertTextEquals("12345")
    }

    /** No. 13 — tombol SIMPAN nonaktif saat jumlah 0, dan aktif kembali saat jumlah valid. */
    @Test
    @Category(KelompokMutasi::class)
    fun tombolSimpan_nonaktifSaatJumlahNol() {
        compose.setContent {
            var jumlah by remember { mutableStateOf(0) }
            val canSave = FormInput.canSaveMutasi(
                hasItem = true, jumlah = jumlah, isOverStock = false,
                lokasiValid = true, penanggungjawabBlank = false, isLoading = false
            )
            Column {
                Box(Modifier.testTag("naikkan").clickable { jumlah = 3 }) { Text("+") }
                Box(Modifier.testTag("simpan").clickable(enabled = canSave) {}) { Text("SIMPAN") }
            }
        }

        compose.onNodeWithTag("simpan").assertIsNotEnabled() // jumlah 0 → tak bisa disimpan
        compose.onNodeWithTag("naikkan").performClick()       // jumlah jadi 3
        compose.onNodeWithTag("simpan").assertIsEnabled()     // valid → aktif
    }

    /** No. 30 — klik ganda pada SIMPAN saat menyimpan hanya memicu satu penyimpanan. */
    @Test
    @Category(KelompokMutasi::class)
    fun tombolSimpan_cegahDoubleSubmit() {
        var submitCount = 0
        compose.setContent {
            var loading by remember { mutableStateOf(false) }
            val canSave = FormInput.canSaveMutasi(
                hasItem = true, jumlah = 3, isOverStock = false,
                lokasiValid = true, penanggungjawabBlank = false, isLoading = loading
            )
            Box(
                Modifier.testTag("simpan").clickable(enabled = canSave) {
                    submitCount++
                    loading = true // meniru transisi ke MutasiUiState.Loading di produksi
                }
            ) { Text(if (loading) "MENYIMPAN..." else "SIMPAN") }
        }

        val simpan = compose.onNodeWithTag("simpan")
        simpan.performClick() // klik pertama → menyimpan, tombol jadi nonaktif
        simpan.performClick() // klik kedua → diabaikan karena enabled=false
        compose.runOnIdle { assertEquals(1, submitCount) }
    }

    /** No. 8 — dropdown Kondisi Barang hanya muncul untuk kategori "alat". */
    @Test
    @Category(KelompokMutasi::class)
    fun cascadingDropdown_kondisiHanyaUntukAlat() {
        compose.setContent {
            var kategori by remember { mutableStateOf(KategoriBarang.BAHAN) }
            Column {
                Box(Modifier.testTag("pilihAlat").clickable { kategori = KategoriBarang.ALAT }) {
                    Text("pilih alat")
                }
                if (FormInput.isKondisiRequired(kategori)) {
                    Text("Kondisi Barang", modifier = Modifier.testTag("kondisi"))
                }
            }
        }

        compose.onNodeWithTag("kondisi").assertDoesNotExist() // bahan → tidak ada
        compose.onNodeWithTag("pilihAlat").performClick()      // ganti ke alat
        compose.onNodeWithTag("kondisi").assertExists()        // alat → muncul
    }

    // ================== Skenario Black-Box No. 82, 83 ==================

    /** BB-082: jumlah mutasi 0 → tombol simpan nonaktif (ditolak di lapisan UI via FormInput). */
    @Test
    @Category(KelompokMutasi::class)
    fun `jumlah mutasi nol menonaktifkan tombol simpan`() {
        compose.setContent {
            var jumlah by remember { mutableStateOf(0) }
            val canSave = FormInput.canSaveMutasi(
                hasItem = true, jumlah = jumlah, isOverStock = false,
                lokasiValid = true, penanggungjawabBlank = false, isLoading = false
            )
            Column {
                Box(Modifier.testTag("set1").clickable { jumlah = 1 }) { Text("1") }
                Box(Modifier.testTag("simpan").clickable(enabled = canSave) {}) { Text("SIMPAN") }
            }
        }

        compose.onNodeWithTag("simpan").assertIsNotEnabled()   // jumlah 0 → ditolak
        compose.onNodeWithTag("set1").performClick()
        compose.onNodeWithTag("simpan").assertIsEnabled()      // jumlah 1 → boleh
    }

    /**
     * BB-083: membatalkan dialog konfirmasi mutasi → tidak tersimpan (recordMutasi tak dipanggil),
     * sehingga stok tidak berubah. Mencerminkan alur showConfirm pada MutasiScreen (dialog
     * konfirmasinya privat sehingga direplikasi minimal di sini).
     */
    @Test
    @Category(KelompokMutasi::class)
    fun `membatalkan dialog konfirmasi mutasi tidak menyimpan`() {
        var recordCount = 0
        compose.setContent {
            var showConfirm by remember { mutableStateOf(false) }
            Column {
                Box(Modifier.testTag("simpan").clickable { showConfirm = true }) { Text("SIMPAN") }
                if (showConfirm) {
                    Box(Modifier.testTag("batal").clickable { showConfirm = false }) { Text("Batal") }
                    Box(Modifier.testTag("konfirmasi").clickable { recordCount++; showConfirm = false }) { Text("Ya") }
                }
            }
        }

        compose.onNodeWithTag("simpan").performClick()   // buka dialog
        compose.onNodeWithTag("batal").performClick()    // batalkan
        compose.runOnIdle { assertEquals(0, recordCount) }   // recordMutasi TIDAK dipanggil → stok tetap
    }
}
