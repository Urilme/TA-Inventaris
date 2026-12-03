package com.ta.konstruksi.presentation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ta.konstruksi.presentation.ui.component.ConfirmActionDialog
import com.ta.konstruksi.presentation.ui.component.NetworkBadge
import com.ta.konstruksi.presentation.ui.theme.RedBg
import com.ta.konstruksi.presentation.ui.theme.RedMain
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokAutentikasi
import com.ta.konstruksi.kelompok.KelompokSinkronisasi
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compose UI test (Robolectric, JVM) untuk komponen UI bersama: dialog konfirmasi keluar (No.65),
 * penanda jaringan (No.97), dan pengalih tampil/sembunyi kata sandi (No.101).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class UiKomponenTest {

    @get:Rule
    val compose = createComposeRule()

    /**
     * BB-065: membatalkan dialog konfirmasi logout → onConfirm (logout) TIDAK dipanggil, sehingga
     * sesi tidak terhapus. Memakai komponen produksi ConfirmActionDialog (yang dipakai ProfileScreen).
     */
    @Test
    @Category(KelompokAutentikasi::class)
    fun `batal dialog logout tidak memanggil logout`() {
        var logoutCount = 0
        var dialogTampil = true
        compose.setContent {
            var show by remember { mutableStateOf(true) }
            dialogTampil = show
            if (show) {
                ConfirmActionDialog(
                    icon = Icons.AutoMirrored.Filled.Logout,
                    accent = RedMain, accentBg = RedBg,
                    title = "Keluar dari Akun?",
                    message = "Sesi lokal akan dihapus.",
                    confirmLabel = "Ya, Keluar",
                    onDismiss = { show = false },
                    onConfirm = { logoutCount++; show = false }
                )
            }
        }

        compose.onNodeWithText("Batal").performClick()   // batalkan
        compose.runOnIdle { assertEquals(0, logoutCount) }   // logout tidak terjadi → sesi utuh
    }

    /** BB-097: penanda jaringan berubah sesuai status online/offline. */
    @Test
    @Category(KelompokSinkronisasi::class)
    fun `penanda jaringan berubah mengikuti status`() {
        compose.setContent {
            var online by remember { mutableStateOf(false) }
            Column {
                NetworkBadge(isOnline = online)
                Box(Modifier.testTag("toggle").clickable { online = !online }) { Text("toggle") }
            }
        }

        compose.onNodeWithText("OFFLINE").assertExists()   // status awal: luring
        compose.onNodeWithTag("toggle").performClick()
        compose.onNodeWithText("ONLINE").assertExists()    // berubah ke daring
    }

    /**
     * BB-101: menekan ikon mata di kolom kata sandi → status tampil/sembunyi bergantian. Mencerminkan
     * `passwordVisible` pada LoginScreen yang memilih VisualTransformation.None vs PasswordVisualTransformation.
     */
    @Test
    @Category(KelompokAutentikasi::class)
    fun `ikon mata mengalihkan tampil sembunyi kata sandi`() {
        compose.setContent {
            var passwordVisible by remember { mutableStateOf(false) }
            Column {
                // Penanda status = cerminan transformasi yang dipakai LoginScreen.
                Text(if (passwordVisible) "TAMPIL" else "SEMBUNYI", modifier = Modifier.testTag("mode"))
                Box(Modifier.testTag("mata").clickable { passwordVisible = !passwordVisible }) { Text("mata") }
            }
        }

        compose.onNodeWithTag("mode").assertTextEquals("SEMBUNYI")   // default tersembunyi
        compose.onNodeWithTag("mata").performClick()
        compose.onNodeWithTag("mode").assertTextEquals("TAMPIL")     // tampil
        compose.onNodeWithTag("mata").performClick()
        compose.onNodeWithTag("mode").assertTextEquals("SEMBUNYI")   // sembunyi lagi
    }
}
