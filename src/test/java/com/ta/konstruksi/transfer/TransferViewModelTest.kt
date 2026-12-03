package com.ta.konstruksi.transfer

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.ta.konstruksi.presentation.viewmodel.TransferUiState
import com.ta.konstruksi.presentation.viewmodel.TransferViewModel
import com.ta.konstruksi.sync.SyncScheduler
import com.ta.konstruksi.testutil.FakeAuthRepository
import com.ta.konstruksi.testutil.FakeKatalogRepository
import com.ta.konstruksi.testutil.FakeProyekRepository
import com.ta.konstruksi.testutil.FakeTransferRepository
import com.ta.konstruksi.testutil.MainDispatcherRule
import com.ta.konstruksi.testutil.masterKatalog
import com.ta.konstruksi.testutil.transferProyek
import com.ta.konstruksi.testutil.userSession
import com.ta.konstruksi.util.KategoriBarang
import com.ta.konstruksi.util.StatusTransfer
import io.mockk.mockk
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokTransfer

/** Uji logika transfer aset (create/confirm/cancel) di TransferViewModel. */
class TransferViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val syncScheduler = mockk<SyncScheduler>(relaxed = true)

    private fun viewModel(
        katalog: FakeKatalogRepository,
        transfer: FakeTransferRepository,
        sesiProyek: String = "PRJ-001"
    ) = TransferViewModel(
        transfer, katalog, FakeProyekRepository(),
        FakeAuthRepository(session = userSession(idProyek = sesiProyek)),
        syncScheduler
    )

    @Test
    @Category(KelompokTransfer::class)
    fun `buat transfer berstatus IN_TRANSIT dan mengurangi stok proyek asal`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-X", nama = "Bor", kategori = KategoriBarang.ALAT, satuan = "unit", stok = 10, idProyek = "PRJ-001"))
        }
        val transfer = FakeTransferRepository(katalog)
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-001")

        vm.createTransfer(katalog.current("SKU-X")!!, proyekTujuan = "Proyek B", jumlah = 3, proyekAsal = "Proyek A", idTransfer = vm.generateTransferId())
        advanceUntilIdle()

        assertThat(transfer.transfers).hasSize(1)
        val t = transfer.transfers.values.first()
        assertThat(t.status_transfer).isEqualTo(StatusTransfer.IN_TRANSIT)
        assertThat(t.jumlah).isEqualTo(3)
        assertThat(t.nama_barang).isEqualTo("Bor")     // snapshot self-describing
        assertThat(katalog.current("SKU-X")!!.stok_lokal).isEqualTo(7)
        assertThat(vm.uiState.value).isEqualTo(TransferUiState.Success)
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `transfer ditolak bila proyek asal sama dengan tujuan`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-X", stok = 10)) }
        val transfer = FakeTransferRepository(katalog)
        val vm = viewModel(katalog, transfer)

        vm.createTransfer(katalog.current("SKU-X")!!, proyekTujuan = "Proyek A", jumlah = 1, proyekAsal = "Proyek A", idTransfer = vm.generateTransferId())
        advanceUntilIdle()

        assertThat(vm.uiState.value).isInstanceOf(TransferUiState.Error::class.java)
        assertThat(transfer.transfers).isEmpty()
        assertThat(katalog.current("SKU-X")!!.stok_lokal).isEqualTo(10)   // stok utuh
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `dua createTransfer beruntun dengan id sama hanya satu baris dan satu pengurangan stok`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-X", nama = "Bor", kategori = KategoriBarang.ALAT, satuan = "unit", stok = 10, idProyek = "PRJ-001"))
        }
        val transfer = FakeTransferRepository(katalog)
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-001")
        val item = katalog.current("SKU-X")!!
        // id dibangkitkan SEKALI saat dialog dibuka (bukan tiap ketukan) — spam klik memakai id sama.
        val id = vm.generateTransferId()

        vm.createTransfer(item, proyekTujuan = "Proyek B", jumlah = 3, proyekAsal = "Proyek A", idTransfer = id)
        advanceUntilIdle()
        vm.createTransfer(item, proyekTujuan = "Proyek B", jumlah = 3, proyekAsal = "Proyek A", idTransfer = id)
        advanceUntilIdle()

        assertThat(transfer.transfers).hasSize(1)                          // satu baris, bukan dua
        assertThat(katalog.current("SKU-X")!!.stok_lokal).isEqualTo(7)     // 10 − 3 sekali, bukan 4
        assertThat(vm.uiState.value).isEqualTo(TransferUiState.Success)    // duplikat tetap dianggap sukses
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `konfirmasi transfer memindahkan barang ke katalog penerima dan set SELESAI`() = runTest {
        val katalog = FakeKatalogRepository()   // katalog PRJ-002 masih kosong
        val transfer = FakeTransferRepository(katalog)
        val t = transferProyek(
            id = "TR-1", sku = "SKU-X", nama = "Bor", kategori = KategoriBarang.ALAT, satuan = "unit",
            jumlah = 2, status = StatusTransfer.IN_TRANSIT
        )
        transfer.seed(t)
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-002")

        vm.confirmTransfer(t)
        advanceUntilIdle()

        assertThat(transfer.transfers["TR-1"]!!.status_transfer).isEqualTo(StatusTransfer.SELESAI)
        val masuk = katalog.findByProyekAndNama("PRJ-002", "Bor")
        assertThat(masuk).isNotNull()
        assertThat(masuk!!.stok_lokal).isEqualTo(2)
        assertThat(masuk.id_proyek).isEqualTo("PRJ-002")
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `konfirmasi menambah stok bila barang sejenis sudah ada di proyek penerima`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-EX", nama = "Bor", kategori = KategoriBarang.ALAT, satuan = "unit", stok = 5, idProyek = "PRJ-002"))
        }
        val transfer = FakeTransferRepository(katalog)
        val t = transferProyek(id = "TR-2", sku = "SKU-X", nama = "Bor", jumlah = 2, status = StatusTransfer.IN_TRANSIT)
        transfer.seed(t)
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-002")

        vm.confirmTransfer(t)
        advanceUntilIdle()

        assertThat(katalog.current("SKU-EX")!!.stok_lokal).isEqualTo(7)   // 5 + 2, tanpa duplikat
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `batalkan transfer oleh penerima set DIBATALKAN tanpa mengubah stok lokal`() = runTest {
        // Stok asal 7 = kondisi setelah createTransfer mengurangi 3 dari 10.
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-X", stok = 7, idProyek = "PRJ-001"))
        }
        val transfer = FakeTransferRepository(katalog)
        val t = transferProyek(id = "TR-9", sku = "SKU-X", jumlah = 3, status = StatusTransfer.IN_TRANSIT)
        transfer.seed(t)
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-002")

        vm.cancelTransfer(t)
        advanceUntilIdle()

        assertThat(transfer.transfers["TR-9"]!!.status_transfer).isEqualTo(StatusTransfer.DIBATALKAN)
        // Stok asal dipulihkan oleh perangkat pengirim saat pull (lihat SyncRepositoryTest),
        // bukan oleh perangkat penerima.
        assertThat(katalog.current("SKU-X")!!.stok_lokal).isEqualTo(7)
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `konfirmasi transfer yang sudah SELESAI ditolak dan stok tidak berubah`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-EX", nama = "Bor", kategori = KategoriBarang.ALAT, satuan = "unit", stok = 5, idProyek = "PRJ-002"))
        }
        val transfer = FakeTransferRepository(katalog)
        // Transfer sudah SELESAI (mis. tertarik pull dari perangkat lain)
        val t = transferProyek(id = "TR-DONE", sku = "SKU-X", nama = "Bor", jumlah = 2, status = StatusTransfer.SELESAI)
        transfer.seed(t)
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-002")

        vm.confirmTransfer(t)
        advanceUntilIdle()

        assertThat(vm.uiState.value).isInstanceOf(TransferUiState.Error::class.java)
        assertThat(katalog.current("SKU-EX")!!.stok_lokal).isEqualTo(5)   // stok tidak bertambah
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `dua konfirmasi beruntun hanya menambah stok satu kali`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-EX", nama = "Bor", kategori = KategoriBarang.ALAT, satuan = "unit", stok = 5, idProyek = "PRJ-002"))
        }
        val transfer = FakeTransferRepository(katalog)
        val t = transferProyek(id = "TR-DUP", sku = "SKU-X", nama = "Bor", jumlah = 2, status = StatusTransfer.IN_TRANSIT)
        transfer.seed(t)
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-002")

        // Ketukan ganda: keduanya memakai snapshot IN_TRANSIT yang sama (lolos penjaga UI),
        // guard atomik di lapisan repo/DAO yang menolak konfirmasi kedua.
        vm.confirmTransfer(t)
        advanceUntilIdle()
        vm.confirmTransfer(t)
        advanceUntilIdle()

        assertThat(transfer.transfers["TR-DUP"]!!.status_transfer).isEqualTo(StatusTransfer.SELESAI)
        assertThat(katalog.current("SKU-EX")!!.stok_lokal).isEqualTo(7)   // 5 + 2 sekali, bukan 9
    }

    @Test
    @Category(KelompokTransfer::class)
    fun `batalkan ditolak bila transfer sudah SELESAI`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-X", stok = 7)) }
        val transfer = FakeTransferRepository(katalog)
        val t = transferProyek(id = "TR-3", sku = "SKU-X", jumlah = 3, status = StatusTransfer.SELESAI)
        transfer.seed(t)
        val vm = viewModel(katalog, transfer)

        vm.cancelTransfer(t)
        advanceUntilIdle()

        assertThat(vm.uiState.value).isInstanceOf(TransferUiState.Error::class.java)
        assertThat(transfer.transfers["TR-3"]!!.status_transfer).isEqualTo(StatusTransfer.SELESAI) // tak berubah
        assertThat(katalog.current("SKU-X")!!.stok_lokal).isEqualTo(7)                             // stok utuh
    }

    // ================== Skenario Black-Box No. 87, 90, 91 ==================

    /** BB-087: jumlah transfer melebihi stok proyek asal → ditolak, stok tidak berubah. */
    @Test
    @Category(KelompokTransfer::class)
    fun `jumlah transfer melebihi stok ditolak`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-X", nama = "Bor", stok = 5, idProyek = "PRJ-001"))
        }
        val transfer = FakeTransferRepository(katalog)
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-001")

        vm.createTransfer(katalog.current("SKU-X")!!, proyekTujuan = "Proyek B", jumlah = 10, proyekAsal = "Proyek A", idTransfer = vm.generateTransferId())
        advanceUntilIdle()

        assertThat(vm.uiState.value).isInstanceOf(TransferUiState.Error::class.java)
        assertThat(transfer.transfers).isEmpty()
        assertThat(katalog.current("SKU-X")!!.stok_lokal).isEqualTo(5)   // stok utuh
    }

    /** BB-091: setelah transfer dibuat, stok proyek asal berkurang sebesar jumlah transfer. */
    @Test
    @Category(KelompokTransfer::class)
    fun `stok proyek asal berkurang sebesar jumlah transfer`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-X", nama = "Bor", stok = 10, idProyek = "PRJ-001"))
        }
        val transfer = FakeTransferRepository(katalog)
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-001")

        vm.createTransfer(katalog.current("SKU-X")!!, proyekTujuan = "Proyek B", jumlah = 4, proyekAsal = "Proyek A", idTransfer = vm.generateTransferId())
        advanceUntilIdle()

        assertThat(katalog.current("SKU-X")!!.stok_lokal).isEqualTo(6)   // 10 - 4
    }

    /**
     * BB-090: detail transfer bersifat self-describing — nama_barang, kategori, dan satuan tetap
     * tersedia dari snapshot pada TransferProyek walau sku-nya tidak ada di katalog penerima
     * (TransferDetailScreen merender snapshot ini, bukan bergantung pada katalog lokal).
     */
    @Test
    @Category(KelompokTransfer::class)
    fun `detail transfer menampilkan snapshot walau barang tak ada di katalog penerima`() = runTest {
        val katalog = FakeKatalogRepository()   // katalog penerima kosong → sku transfer tak ada
        val transfer = FakeTransferRepository(katalog).apply {
            seed(transferProyek(
                id = "TR-SNAP", sku = "SKU-ASING", nama = "Mesin Las Inverter",
                kategori = KategoriBarang.ALAT, satuan = "unit", jumlah = 1,
                status = StatusTransfer.IN_TRANSIT
            ))
        }
        val vm = viewModel(katalog, transfer, sesiProyek = "PRJ-002")

        vm.transferList.test {
            var list = awaitItem()
            while (list.isEmpty()) list = awaitItem()
            val t = list.first { it.id_transfer == "TR-SNAP" }
            assertThat(katalog.current("SKU-ASING")).isNull()   // memang tak ada di katalog
            assertThat(t.nama_barang).isEqualTo("Mesin Las Inverter")
            assertThat(t.kategori).isEqualTo(KategoriBarang.ALAT)
            assertThat(t.satuan).isEqualTo("unit")
            cancelAndIgnoreRemainingEvents()
        }
    }
}
