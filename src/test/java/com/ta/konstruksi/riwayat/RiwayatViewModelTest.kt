package com.ta.konstruksi.riwayat

import com.ta.konstruksi.kelompok.KelompokConcurrency
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.ta.konstruksi.presentation.viewmodel.RiwayatItem
import com.ta.konstruksi.presentation.viewmodel.RiwayatViewModel
import com.ta.konstruksi.presentation.viewmodel.SyncFeedback
import com.ta.konstruksi.sync.SyncScheduler
import com.ta.konstruksi.testutil.FakeKatalogRepository
import com.ta.konstruksi.testutil.FakeMutasiRepository
import com.ta.konstruksi.testutil.FakeTransferRepository
import com.ta.konstruksi.testutil.MainDispatcherRule
import com.ta.konstruksi.testutil.logMutasi
import com.ta.konstruksi.testutil.masterKatalog
import com.ta.konstruksi.testutil.transferProyek
import com.ta.konstruksi.util.JenisMutasi
import com.ta.konstruksi.util.SyncStatus
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokRiwayat
import com.ta.konstruksi.kelompok.KelompokKatalog

/** Uji riwayat: gabungan mutasi+transfer terurut terbaru, pelabelan nama, dan filter status. */
class RiwayatViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    private val syncScheduler = mockk<SyncScheduler>(relaxed = true)

    @Test
    @Category(KelompokRiwayat::class, KelompokConcurrency::class)
    fun `riwayat menggabungkan mutasi dan transfer terurut paling baru dulu`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply { emit(listOf(logMutasi(id = "TX-1", sku = "SKU-1", ts = 100))) }
        val transfer = FakeTransferRepository().apply { seed(transferProyek(id = "TR-1", sku = "SKU-1", ts = 200)) }
        val vm = RiwayatViewModel(mutasi, transfer, katalog, syncScheduler)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size < 2) list = awaitItem()   // tunggu combine selesai
            assertThat(list).hasSize(2)
            assertThat(list[0].timestamp).isEqualTo(200)   // transfer lebih baru → di atas
            assertThat(list[1].timestamp).isEqualTo(100)
            assertThat(list[1].label).isEqualTo("Semen")   // nama dari katalog, bukan UUID
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    @Category(KelompokRiwayat::class, KelompokConcurrency::class)
    fun `filter PENDING hanya menampilkan item berstatus PENDING`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(logMutasi(id = "TX-1", sku = "SKU-1", ts = 100, sync = SyncStatus.PENDING)))
        }
        val transfer = FakeTransferRepository().apply {
            seed(transferProyek(id = "TR-1", sku = "SKU-1", ts = 200, sync = SyncStatus.SYNCED))
        }
        val vm = RiwayatViewModel(mutasi, transfer, katalog, syncScheduler)

        vm.setFilter(SyncStatus.PENDING)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size != 1) list = awaitItem()
            assertThat(list).hasSize(1)
            assertThat(list.all { it.syncStatus == SyncStatus.PENDING }).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    @Category(KelompokRiwayat::class)
    fun `filter jenis CHECK_IN hanya menampilkan mutasi masuk dan menyembunyikan transfer`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(
                listOf(
                    logMutasi(id = "TX-IN", sku = "SKU-1", jenis = JenisMutasi.CHECK_IN, ts = 100),
                    logMutasi(id = "TX-OUT", sku = "SKU-1", jenis = JenisMutasi.CHECK_OUT, ts = 150)
                )
            )
        }
        val transfer = FakeTransferRepository().apply { seed(transferProyek(id = "TR-1", sku = "SKU-1", ts = 200)) }
        val vm = RiwayatViewModel(mutasi, transfer, katalog, syncScheduler)

        vm.setJenisFilter(JenisMutasi.CHECK_IN)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size != 1) list = awaitItem()
            assertThat(list).hasSize(1)                                  // transfer & CHECK_OUT tersembunyi
            val item = list[0]
            assertThat(item).isInstanceOf(RiwayatItem.Mutasi::class.java)
            assertThat((item as RiwayatItem.Mutasi).data.jenis_mutasi).isEqualTo(JenisMutasi.CHECK_IN)
            assertThat(list.none { it is RiwayatItem.Transfer }).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    @Category(KelompokRiwayat::class)
    fun `filter jenis CHECK_OUT hanya menampilkan mutasi keluar`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(
                listOf(
                    logMutasi(id = "TX-IN", sku = "SKU-1", jenis = JenisMutasi.CHECK_IN, ts = 100),
                    logMutasi(id = "TX-OUT", sku = "SKU-1", jenis = JenisMutasi.CHECK_OUT, ts = 150)
                )
            )
        }
        val transfer = FakeTransferRepository().apply { seed(transferProyek(id = "TR-1", sku = "SKU-1", ts = 200)) }
        val vm = RiwayatViewModel(mutasi, transfer, katalog, syncScheduler)

        vm.setJenisFilter(JenisMutasi.CHECK_OUT)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size != 1) list = awaitItem()
            assertThat((list[0] as RiwayatItem.Mutasi).data.jenis_mutasi).isEqualTo(JenisMutasi.CHECK_OUT)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * Integritas urutan saat data lampau disinkron belakangan. Mutasi ber-timestamp 6 jam
     * lampau ditaruh lebih dulu di daftar sumber; pengurutan memakai local_timestamp mentah,
     * item terbaru tetap di atas.
     */
    @Test
    @Category(KelompokRiwayat::class, KelompokConcurrency::class)
    fun `urutan riwayat tetap oleh local_timestamp meski data lampau disinkron belakangan`() = runTest {
        val now = System.currentTimeMillis()
        val enamJamLalu = now - 6 * 60 * 60 * 1000L
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(
                listOf(
                    logMutasi(id = "TX-LAMPAU", sku = "SKU-1", ts = enamJamLalu), // sengaja di depan daftar
                    logMutasi(id = "TX-BARU", sku = "SKU-1", ts = now)
                )
            )
        }
        val transfer = FakeTransferRepository()
        val vm = RiwayatViewModel(mutasi, transfer, katalog, syncScheduler)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size < 2) list = awaitItem()
            assertThat(list).hasSize(2)
            assertThat(list[0].timestamp).isEqualTo(now)          // transaksi baru → di atas
            assertThat(list[1].timestamp).isEqualTo(enamJamLalu)  // data lampau → di bawah
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ---- B2: paginasi (LIMIT + Muat lebih banyak) ----

    @Test
    @Category(KelompokRiwayat::class)
    fun `paginasi membatasi satu halaman dan loadMore memuat sisanya`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val total = RiwayatViewModel.PAGE_SIZE + 5
        val mutasi = FakeMutasiRepository().apply {
            emit((1..total).map { logMutasi(id = "TX-$it", sku = "SKU-1", ts = it.toLong()) })
        }
        val vm = RiwayatViewModel(mutasi, FakeTransferRepository(), katalog, syncScheduler)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size < RiwayatViewModel.PAGE_SIZE) list = awaitItem()
            assertThat(list).hasSize(RiwayatViewModel.PAGE_SIZE)   // dibatasi satu halaman
            assertThat(vm.canLoadMore.value).isTrue()

            vm.loadMore()
            while (list.size < total) list = awaitItem()
            assertThat(list).hasSize(total)                        // sisa termuat
            assertThat(vm.canLoadMore.value).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ---- B3: riwayat difilter per proyek aktif ----

    @Test
    @Category(KelompokRiwayat::class)
    fun `riwayat mutasi hanya menampilkan proyek aktif`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            activeProyek = "PRJ-001"
            emit(
                listOf(
                    logMutasi(id = "TX-MINE", sku = "SKU-1", ts = 100),                       // PRJ-001 (default)
                    logMutasi(id = "TX-OTHER", sku = "SKU-1", ts = 150).copy(id_proyek = "PRJ-OTHER")
                )
            )
        }
        val vm = RiwayatViewModel(mutasi, FakeTransferRepository(), katalog, syncScheduler)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.isEmpty()) list = awaitItem()
            val ids = list.filterIsInstance<RiwayatItem.Mutasi>().map { it.data.id_transaksi }
            assertThat(ids).containsExactly("TX-MINE")             // proyek lain tidak muncul
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    @Category(KelompokRiwayat::class)
    fun `riwayat transfer hanya yang melibatkan proyek aktif sebagai asal atau tujuan`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val transfer = FakeTransferRepository().apply {
            activeNama = "Proyek A"
            seed(transferProyek(id = "TR-ASAL", sku = "SKU-1", asal = "Proyek A", tujuan = "Proyek B", ts = 100))
            seed(transferProyek(id = "TR-TUJUAN", sku = "SKU-1", asal = "Proyek C", tujuan = "Proyek A", ts = 110))
            seed(transferProyek(id = "TR-LAIN", sku = "SKU-1", asal = "Proyek C", tujuan = "Proyek D", ts = 120))
        }
        val vm = RiwayatViewModel(FakeMutasiRepository(), transfer, katalog, syncScheduler)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size < 2) list = awaitItem()
            val ids = list.filterIsInstance<RiwayatItem.Transfer>().map { it.data.id_transfer }
            assertThat(ids).containsExactly("TR-ASAL", "TR-TUJUAN")   // TR-LAIN (proyek lain) tidak muncul
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ---- A2: lencana jumlah data menunggu sinkron (reaktif dari Room) ----

    @Test
    @Category(KelompokRiwayat::class)
    fun `pendingCount menghitung mutasi dan transfer yang belum tersinkron`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(
                listOf(
                    logMutasi(id = "TX-1", sku = "SKU-1", ts = 100, sync = SyncStatus.PENDING),
                    logMutasi(id = "TX-2", sku = "SKU-1", ts = 110, sync = SyncStatus.SYNCED) // tidak dihitung
                )
            )
        }
        val transfer = FakeTransferRepository().apply {
            seed(transferProyek(id = "TR-1", sku = "SKU-1", ts = 200, sync = SyncStatus.PENDING))
        }
        val vm = RiwayatViewModel(mutasi, transfer, katalog, syncScheduler)

        vm.pendingCount.test {
            var c = awaitItem()
            while (c != 2) c = awaitItem()   // 1 mutasi PENDING + 1 transfer PENDING
            assertThat(c).isEqualTo(2)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ---- A2: umpan balik gestur tarik-untuk-menyegarkan ----

    @Test
    @Category(KelompokRiwayat::class)
    fun `refresh saat luring memancarkan NoConnection`() = runTest {
        val vm = RiwayatViewModel(FakeMutasiRepository(), FakeTransferRepository(), FakeKatalogRepository(), syncScheduler)

        vm.syncFeedback.test {
            vm.refresh(isOnline = false)
            assertThat(awaitItem()).isEqualTo(SyncFeedback.NoConnection)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    @Category(KelompokRiwayat::class)
    fun `refresh saat daring tanpa data tertunda memancarkan AllSynced`() = runTest {
        val vm = RiwayatViewModel(FakeMutasiRepository(), FakeTransferRepository(), FakeKatalogRepository(), syncScheduler)

        vm.syncFeedback.test {
            vm.refresh(isOnline = true)
            assertThat(awaitItem()).isEqualTo(SyncFeedback.AllSynced)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ================== Skenario Black-Box No. 74, 75, 92–96, 102, 103, 105–107 ==================

    private fun vmWith(
        mutasi: FakeMutasiRepository = FakeMutasiRepository(),
        transfer: FakeTransferRepository = FakeTransferRepository(),
        katalog: FakeKatalogRepository = FakeKatalogRepository()
    ) = RiwayatViewModel(mutasi, transfer, katalog, syncScheduler)

    /**
     * BB-074: Detail Barang menampilkan riwayat mutasi barang itu saja. DetailBarangScreen menyaring
     * riwayatList dengan filterIsInstance<Mutasi>().filter { sku_id == skuId } — diuji di sini atas
     * keluaran RiwayatViewModel yang sesungguhnya.
     */
    @Test
    @Category(KelompokKatalog::class)
    fun `detail barang hanya menampilkan mutasi barang tersebut`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-1", nama = "Semen"))
            put(masterKatalog(sku = "SKU-2", nama = "Bor"))
        }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-1", sku = "SKU-1", ts = 100),
                logMutasi(id = "TX-2", sku = "SKU-2", ts = 110),
                logMutasi(id = "TX-3", sku = "SKU-1", ts = 120)
            ))
        }
        val vm = vmWith(mutasi, katalog = katalog)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size < 3) list = awaitItem()
            // Predikat sama dengan DetailBarangScreen untuk skuId = "SKU-1".
            val mutasiBarang = list.filterIsInstance<RiwayatItem.Mutasi>().map { it.data }.filter { it.sku_id == "SKU-1" }
            assertThat(mutasiBarang.map { it.id_transaksi }).containsExactly("TX-1", "TX-3")
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * BB-075: Detail barang yang belum pernah dimutasi → daftar mutasi barang itu kosong
     * (DetailBarangScreen lalu menampilkan "Belum ada mutasi untuk barang ini.").
     */
    @Test
    @Category(KelompokKatalog::class)
    fun `detail barang tanpa mutasi menghasilkan daftar kosong`() = runTest {
        val katalog = FakeKatalogRepository().apply {
            put(masterKatalog(sku = "SKU-1", nama = "Semen"))
            put(masterKatalog(sku = "SKU-BARU", nama = "Vibrator Beton"))
        }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(logMutasi(id = "TX-1", sku = "SKU-1", ts = 100)))
        }
        val vm = vmWith(mutasi, katalog = katalog)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.isEmpty()) list = awaitItem()
            val mutasiBarang = list.filterIsInstance<RiwayatItem.Mutasi>().map { it.data }.filter { it.sku_id == "SKU-BARU" }
            assertThat(mutasiBarang).isEmpty()   // → tampil "Belum ada mutasi untuk barang ini."
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-092: filter status PENDING → hanya data PENDING yang tampil. */
    @Test
    @Category(KelompokRiwayat::class)
    fun `filter status PENDING hanya menampilkan PENDING`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-P", sku = "SKU-1", ts = 100, sync = SyncStatus.PENDING),
                logMutasi(id = "TX-S", sku = "SKU-1", ts = 110, sync = SyncStatus.SYNCED)
            ))
        }
        val vm = vmWith(mutasi, katalog = katalog)
        vm.setFilter(SyncStatus.PENDING)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size != 1) list = awaitItem()
            assertThat(list.all { it.syncStatus == SyncStatus.PENDING }).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-093: filter status SYNCED → hanya data SYNCED yang tampil. */
    @Test
    @Category(KelompokRiwayat::class)
    fun `filter status SYNCED hanya menampilkan SYNCED`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-P", sku = "SKU-1", ts = 100, sync = SyncStatus.PENDING),
                logMutasi(id = "TX-S", sku = "SKU-1", ts = 110, sync = SyncStatus.SYNCED)
            ))
        }
        val vm = vmWith(mutasi, katalog = katalog)
        vm.setFilter(SyncStatus.SYNCED)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size != 1) list = awaitItem()
            assertThat(list.all { it.syncStatus == SyncStatus.SYNCED }).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-094: lencana jumlah data PENDING sesuai & berkurang sendiri setelah sinkron. */
    @Test
    @Category(KelompokRiwayat::class)
    fun `lencana pending sesuai dan berkurang setelah sinkron`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-1", sku = "SKU-1", ts = 100, sync = SyncStatus.PENDING),
                logMutasi(id = "TX-2", sku = "SKU-1", ts = 110, sync = SyncStatus.PENDING)
            ))
        }
        val vm = vmWith(mutasi, katalog = katalog)

        vm.pendingCount.test {
            var c = awaitItem()
            while (c != 2) c = awaitItem()
            mutasi.markAllSynced()               // meniru sinkronisasi berhasil
            while (c != 0) c = awaitItem()
            assertThat(c).isEqualTo(0)            // lencana berkurang sendiri
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-095: tarik-untuk-refresh saat semua sudah sinkron → "Semua data sudah tersinkron". */
    @Test
    @Category(KelompokRiwayat::class)
    fun `refresh saat semua sudah sinkron memancarkan AllSynced`() = runTest {
        val vm = vmWith()
        vm.syncFeedback.test {
            vm.refresh(isOnline = true)
            assertThat(awaitItem()).isEqualTo(SyncFeedback.AllSynced)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-096: tarik-untuk-refresh saat offline → pesan data tidak hilang & dikirim otomatis. */
    @Test
    @Category(KelompokRiwayat::class)
    fun `refresh saat offline memancarkan NoConnection`() = runTest {
        val vm = vmWith()
        vm.syncFeedback.test {
            vm.refresh(isOnline = false)
            assertThat(awaitItem()).isEqualTo(SyncFeedback.NoConnection)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-102: urutan riwayat — transaksi terbaru di paling atas. */
    @Test
    @Category(KelompokRiwayat::class)
    fun `urutan riwayat transaksi terbaru di paling atas`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-LAMA", sku = "SKU-1", ts = 100),
                logMutasi(id = "TX-BARU", sku = "SKU-1", ts = 500),
                logMutasi(id = "TX-TENGAH", sku = "SKU-1", ts = 300)
            ))
        }
        val vm = vmWith(mutasi, katalog = katalog)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size < 3) list = awaitItem()
            assertThat(list.map { it.timestamp }).isInOrder(Comparator<Long> { a, b -> b.compareTo(a) })
            assertThat(list.first().timestamp).isEqualTo(500)   // terbaru paling atas
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-103: filter status IN_TRANSIT → hanya data IN_TRANSIT yang tampil. */
    @Test
    @Category(KelompokRiwayat::class)
    fun `filter status IN_TRANSIT hanya menampilkan IN_TRANSIT`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val transfer = FakeTransferRepository().apply {
            seed(transferProyek(id = "TR-IT", sku = "SKU-1", ts = 200, sync = SyncStatus.IN_TRANSIT))
            seed(transferProyek(id = "TR-SY", sku = "SKU-1", ts = 210, sync = SyncStatus.SYNCED))
        }
        val vm = vmWith(transfer = transfer, katalog = katalog)
        vm.setFilter(SyncStatus.IN_TRANSIT)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size != 1) list = awaitItem()
            assertThat(list.all { it.syncStatus == SyncStatus.IN_TRANSIT }).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-105: filter jenis mutasi aktif → transfer disembunyikan, hanya mutasi jenis itu tampil. */
    @Test
    @Category(KelompokRiwayat::class)
    fun `filter jenis mutasi menyembunyikan transfer`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-IN", sku = "SKU-1", jenis = JenisMutasi.CHECK_IN, ts = 100),
                logMutasi(id = "TX-OUT", sku = "SKU-1", jenis = JenisMutasi.CHECK_OUT, ts = 150)
            ))
        }
        val transfer = FakeTransferRepository().apply { seed(transferProyek(id = "TR-1", sku = "SKU-1", ts = 200)) }
        val vm = vmWith(mutasi, transfer, katalog)
        vm.setJenisFilter(JenisMutasi.CHECK_IN)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size != 1) list = awaitItem()
            assertThat(list.none { it is RiwayatItem.Transfer }).isTrue()
            assertThat((list[0] as RiwayatItem.Mutasi).data.jenis_mutasi).isEqualTo(JenisMutasi.CHECK_IN)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** BB-106: kembali ke filter "Semua" (status & jenis null) → seluruh riwayat tampil lagi. */
    @Test
    @Category(KelompokRiwayat::class)
    fun `kembali ke filter Semua menampilkan seluruh riwayat`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-IN", sku = "SKU-1", jenis = JenisMutasi.CHECK_IN, ts = 100),
                logMutasi(id = "TX-OUT", sku = "SKU-1", jenis = JenisMutasi.CHECK_OUT, ts = 150)
            ))
        }
        val transfer = FakeTransferRepository().apply { seed(transferProyek(id = "TR-1", sku = "SKU-1", ts = 200)) }
        val vm = vmWith(mutasi, transfer, katalog)

        // Terapkan filter dulu, lalu reset ke "Semua".
        vm.setJenisFilter(JenisMutasi.CHECK_IN)
        vm.setFilter(SyncStatus.SYNCED)
        vm.setJenisFilter(null)
        vm.setFilter(null)

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size < 3) list = awaitItem()
            assertThat(list).hasSize(3)   // 2 mutasi + 1 transfer kembali tampil semua
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * BB-107: tarik-untuk-refresh saat ADA data PENDING dan online → umpan balik "N data tersinkron"
     * dan lencana berkurang. Sinkronisasi disimulasikan: requestSync() memindahkan data ke SYNCED.
     */
    @Test
    @Category(KelompokRiwayat::class)
    fun `refresh online dengan pending memancarkan Synced dan lencana berkurang`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-1", sku = "SKU-1", ts = 100, sync = SyncStatus.PENDING),
                logMutasi(id = "TX-2", sku = "SKU-1", ts = 110, sync = SyncStatus.PENDING)
            ))
        }
        val vm = vmWith(mutasi, katalog = katalog)
        // requestSync() meniru hasil sinkronisasi: semua PENDING → SYNCED.
        every { syncScheduler.requestSync() } answers { mutasi.markAllSynced() }

        // Subscriber aktif agar pendingCount.value terisi (2) sebelum refresh membacanya.
        val job = backgroundScope.launch { vm.pendingCount.collect {} }
        vm.pendingCount.first { it == 2 }   // tunggu stateIn menghitung 2

        vm.syncFeedback.test {
            vm.refresh(isOnline = true)
            assertThat(awaitItem()).isEqualTo(SyncFeedback.Synced(2))   // "2 data tersinkron"
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(vm.pendingCount.value).isEqualTo(0)   // lencana berkurang
        job.cancel()
    }

    @Test
    @Category(KelompokRiwayat::class)
    fun `filter jenis Transfer hanya menampilkan transfer dan reset mengembalikan semua`() = runTest {
        val katalog = FakeKatalogRepository().apply { put(masterKatalog(sku = "SKU-1", nama = "Semen")) }
        val mutasi = FakeMutasiRepository().apply {
            emit(listOf(
                logMutasi(id = "TX-IN", sku = "SKU-1", jenis = JenisMutasi.CHECK_IN, ts = 100),
                logMutasi(id = "TX-OUT", sku = "SKU-1", jenis = JenisMutasi.CHECK_OUT, ts = 150)
            ))
        }
        val transfer = FakeTransferRepository().apply { seed(transferProyek(id = "TR-1", sku = "SKU-1", ts = 200)) }
        val vm = vmWith(mutasi, transfer, katalog)

        // Masuk lalu Transfer: keduanya saling eksklusif, filter jenis mutasi ikut dilepas.
        vm.setJenisFilter(JenisMutasi.CHECK_IN)
        vm.setHanyaTransfer(true)
        assertThat(vm.jenisFilter.value).isNull()

        vm.riwayatList.test {
            var list = awaitItem()
            while (list.size != 1 || list[0] !is RiwayatItem.Transfer) list = awaitItem()
            assertThat(list.single()).isInstanceOf(RiwayatItem.Transfer::class.java)

            vm.resetFilter()
            while (list.size < 3) list = awaitItem()
            assertThat(list).hasSize(3)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
