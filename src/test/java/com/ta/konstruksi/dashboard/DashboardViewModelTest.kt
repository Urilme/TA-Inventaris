package com.ta.konstruksi.dashboard

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.ta.konstruksi.presentation.viewmodel.DashboardViewModel
import com.ta.konstruksi.sync.SyncScheduler
import com.ta.konstruksi.testutil.FakeAuthRepository
import com.ta.konstruksi.testutil.FakeKatalogRepository
import com.ta.konstruksi.testutil.FakeMutasiRepository
import com.ta.konstruksi.testutil.FakeTransferRepository
import com.ta.konstruksi.testutil.MainDispatcherRule
import com.ta.konstruksi.testutil.logMutasi
import com.ta.konstruksi.testutil.masterKatalog
import com.ta.konstruksi.testutil.transferProyek
import com.ta.konstruksi.testutil.userSession
import com.ta.konstruksi.util.StatusTransfer
import com.ta.konstruksi.util.SyncStatus
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokKatalog
import com.ta.konstruksi.kelompok.KelompokTransfer

/**
 * Uji kartu-kartu ringkasan Dashboard (DashboardViewModel): stok terendah (maks 3), "semua stok aman",
 * mutasi hari ini, jumlah data tertunda, dan transfer masuk. Memakai fake repository in-memory.
 */
class DashboardViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val syncScheduler = mockk<SyncScheduler>(relaxed = true)

    private fun vm(
        katalog: FakeKatalogRepository = FakeKatalogRepository(),
        mutasi: FakeMutasiRepository = FakeMutasiRepository(),
        transfer: FakeTransferRepository = FakeTransferRepository(),
        namaProyek: String = "Proyek A"
    ) = DashboardViewModel(
        katalog, mutasi, transfer,
        FakeAuthRepository(session = userSession(namaProyek = namaProyek)),
        syncScheduler
    )

    /** BB-076: stok mendekati batas minimum muncul di "Stok Material Terendah", maksimal 3 barang. */
    @Test
    @Category(KelompokKatalog::class)
    fun `stok terendah muncul maksimal tiga barang terkritis`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            // 4 barang memicu peringatan (stok <= 1.5 x minimum). Hanya 3 paling kritis yang tampil.
            put(masterKatalog(sku = "K1", nama = "A", stok = 1, stokMinimum = 10))   // rasio 0.1 (paling kritis)
            put(masterKatalog(sku = "K2", nama = "B", stok = 5, stokMinimum = 10))   // rasio 0.5
            put(masterKatalog(sku = "K3", nama = "C", stok = 8, stokMinimum = 10))   // rasio 0.8
            put(masterKatalog(sku = "K4", nama = "D", stok = 14, stokMinimum = 10))  // rasio 1.4
            put(masterKatalog(sku = "K5", nama = "E", stok = 100, stokMinimum = 10)) // aman, tak masuk
        }
        val vm = vm(katalog = katalog)

        vm.uiState.test {
            var s = awaitItem()
            while (s.lowStockItems.size < 3) s = awaitItem()
            assertThat(s.lowStockItems).hasSize(3)                       // dibatasi 3
            assertThat(s.lowStockItems.first().sku_id).isEqualTo("K1")   // paling kritis di atas
            assertThat(s.lowStockItems.none { it.sku_id == "K5" }).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-077: semua stok di atas batas → daftar stok terendah kosong (Dashboard: "Semua stok aman"). */
    @Test
    @Category(KelompokKatalog::class)
    fun `semua stok di atas batas menghasilkan daftar terendah kosong`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "K1", nama = "A", stok = 100, stokMinimum = 10))
            put(masterKatalog(sku = "K2", nama = "B", stok = 50, stokMinimum = 0))   // minimum 0 → tak dihitung
        }
        val vm = vm(katalog = katalog)

        vm.uiState.test {
            var s = awaitItem()
            while (s.session == null) s = awaitItem()   // tunggu combine tuntas
            assertThat(s.lowStockItems).isEmpty()       // → tampil "Semua stok aman"
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-111: kartu "Mutasi Hari Ini" menghitung mutasi dengan local_timestamp hari ini. */
    @Test
    @Category(KelompokKatalog::class)
    fun `mutasi hari ini dihitung dari timestamp hari ini`() = runTest {
        val now = System.currentTimeMillis()
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-NOW1", sku = "SKU-1", ts = now),
                logMutasi(id = "TX-NOW2", sku = "SKU-1", ts = now - 60_000),  // tetap hari ini
                logMutasi(id = "TX-LAMA", sku = "SKU-1", ts = 1_000L)         // 1970, bukan hari ini
            ))
        }
        val vm = vm(katalog = katalog, mutasi = mutasi)

        vm.uiState.test {
            var s = awaitItem()
            while (s.todayMutasiCount < 2) s = awaitItem()
            assertThat(s.todayMutasiCount).isEqualTo(2)   // hanya 2 mutasi hari ini
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-112: kartu jumlah data tertunda sesuai jumlah PENDING, dan berkurang setelah sinkron. */
    @Test
    @Category(KelompokKatalog::class)
    fun `jumlah data tertunda sesuai PENDING dan berkurang setelah sinkron`() = runTest {
        // Katalog dibuat SYNCED agar kartu pending mengisolasi mutasi (baris katalog PENDING yang
        // tidak terwakili mutasi juga ikut dihitung sebagai "Perubahan katalog" oleh aplikasi).
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-1").copy(sync_status = SyncStatus.SYNCED))
        }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-1", sku = "SKU-1", ts = 100, sync = SyncStatus.PENDING),
                logMutasi(id = "TX-2", sku = "SKU-1", ts = 110, sync = SyncStatus.SYNCED)
            ))
        }
        val vm = vm(katalog = katalog, mutasi = mutasi)

        vm.uiState.test {
            var s = awaitItem()
            while (s.pendingCount != 1) s = awaitItem()   // 1 PENDING
            assertThat(s.pendingCount).isEqualTo(1)
            mutasi.markAllSynced()                        // meniru sinkronisasi berhasil
            while (s.pendingCount != 0) s = awaitItem()
            assertThat(s.pendingCount).isEqualTo(0)       // kartu berkurang
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-113: kartu transfer masuk sesuai jumlah transfer IN_TRANSIT menuju proyek mandor. */
    @Test
    @Category(KelompokKatalog::class)
    fun `transfer masuk dihitung untuk IN_TRANSIT menuju proyek aktif`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1")) }
        val transfer = FakeTransferRepository().apply {
            seed(transferProyek(id = "T-IN", sku = "SKU-1", tujuan = "Proyek A", status = StatusTransfer.IN_TRANSIT))
            seed(transferProyek(id = "T-LAIN", sku = "SKU-1", tujuan = "Proyek B", status = StatusTransfer.IN_TRANSIT))
            seed(transferProyek(id = "T-SELESAI", sku = "SKU-1", tujuan = "Proyek A", status = StatusTransfer.SELESAI))
        }
        val vm = vm(katalog = katalog, transfer = transfer, namaProyek = "Proyek A")

        vm.uiState.test {
            var s = awaitItem()
            while (s.incomingTransferCount < 1) s = awaitItem()
            assertThat(s.incomingTransferCount).isEqualTo(1)   // hanya T-IN (IN_TRANSIT menuju Proyek A)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * BB-089: tidak ada transfer IN_TRANSIT menuju proyek aktif → jumlah transfer masuk 0
     * (TransferMasukScreen memakai predikat sama & menampilkan "Tidak ada transfer masuk saat ini").
     */
    @Test
    @Category(KelompokTransfer::class)
    fun `tidak ada transfer masuk menghasilkan hitungan nol`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1")) }
        val transfer = FakeTransferRepository().apply {
            // Tak satu pun memenuhi (IN_TRANSIT menuju "Proyek A").
            seed(transferProyek(id = "T-LAIN", sku = "SKU-1", tujuan = "Proyek B", status = StatusTransfer.IN_TRANSIT))
            seed(transferProyek(id = "T-SELESAI", sku = "SKU-1", tujuan = "Proyek A", status = StatusTransfer.SELESAI))
        }
        val vm = vm(katalog = katalog, transfer = transfer, namaProyek = "Proyek A")

        vm.uiState.test {
            var s = awaitItem()
            while (s.session == null) s = awaitItem()
            assertThat(s.incomingTransferCount).isEqualTo(0)   // → "Tidak ada transfer masuk saat ini"
            cancelAndIgnoreRemainingEvents()
        }
    }
}
