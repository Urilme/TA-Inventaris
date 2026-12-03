package com.ta.konstruksi.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ta.konstruksi.data.local.dao.MasterKatalogDao
import com.ta.konstruksi.data.local.dao.TransferProyekDao
import com.ta.konstruksi.data.local.entity.MasterKatalogEntity
import com.ta.konstruksi.data.local.entity.TransferProyekEntity
import com.ta.konstruksi.util.KategoriBarang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Membuktikan atomicity konfirmasi/pembatalan transfer di DAO: guard status IN_TRANSIT + perubahan
 * stok + perubahan status berada dalam satu @Transaction, sehingga konfirmasi ulang / double-submit
 * atas transfer yang sama tidak menambah stok dua kali. Room in-memory (androidTest).
 */
@RunWith(AndroidJUnit4::class)
class TransferConfirmAtomicTest {

    private lateinit var db: KonstruksiDatabase
    private lateinit var katalogDao: MasterKatalogDao
    private lateinit var transferDao: TransferProyekDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KonstruksiDatabase::class.java).build()
        katalogDao = db.masterKatalogDao()
        transferDao = db.transferProyekDao()
    }

    @After
    fun tearDown() { db.close() }

    private fun transfer(id: String, status: String = "IN_TRANSIT") = TransferProyekEntity(
        id_transfer = id, sku_id = "SKU-ASAL", nama_barang = "Bor",
        kategori = KategoriBarang.ALAT, satuan = "unit",
        proyek_asal = "Proyek A", proyek_tujuan = "Proyek B", jumlah = 2, status_transfer = status
    )

    @Test
    fun duaKonfirmasiBeruntun_hanyaMenambahStokSekali() = runBlocking {
        transferDao.insert(transfer("TR-1"))

        val pertama = transferDao.konfirmasiTerimaAtomik("TR-1", "PRJ-002", 1000L, "SKU-BARU-1")
        val kedua = transferDao.konfirmasiTerimaAtomik("TR-1", "PRJ-002", 2000L, "SKU-BARU-2")

        assertTrue("Konfirmasi pertama harus berhasil", pertama)
        assertFalse("Konfirmasi kedua harus ditolak (sudah SELESAI)", kedua)

        val masuk = katalogDao.findByProyekAndNama("PRJ-002", "Bor")
        assertNotNull(masuk)
        assertEquals("Stok hanya bertambah sekali", 2, masuk!!.stok_lokal)
        assertEquals("SELESAI", transferDao.getById("TR-1")!!.status_transfer)
    }

    /**
     * CT-10: dua Mandor di proyek tujuan yang sama menekan "Konfirmasi Terima" untuk transfer
     * IDENTIK secara nyaris bersamaan. Dijalankan lewat dua coroutine paralel (async, bukan
     * dipanggil berurutan) supaya benar-benar menguji ketahanan @Transaction terhadap akses
     * konkuren — bukan cuma guard logika saat dipanggil dua kali berurutan seperti tes di atas.
     * Harapan (Tabel 3.concurrency_test No.10): hanya konfirmasi pertama yang diproses, stok
     * tujuan bertambah tepat sekali.
     */
    @Test
    fun duaKonfirmasiBersamaan_hanyaSatuYangBerhasil() = runBlocking {
        transferDao.insert(transfer("TR-CT10"))

        val hasil = listOf(
            async(Dispatchers.Default) {
                transferDao.konfirmasiTerimaAtomik("TR-CT10", "PRJ-002", 1000L, "SKU-BARU-A")
            },
            async(Dispatchers.Default) {
                transferDao.konfirmasiTerimaAtomik("TR-CT10", "PRJ-002", 1001L, "SKU-BARU-B")
            }
        ).awaitAll()

        val jumlahBerhasil = hasil.count { it }
        val masuk = katalogDao.findByProyekAndNama("PRJ-002", "Bor")

        assertEquals("Tepat satu konfirmasi yang berhasil, satunya ditolak", 1, jumlahBerhasil)
        assertNotNull(masuk)
        assertEquals("Stok tujuan bertambah tepat sekali, bukan dobel", 2, masuk!!.stok_lokal)
        assertEquals("SELESAI", transferDao.getById("TR-CT10")!!.status_transfer)
    }

    /**
     * BB-109: konfirmasi transfer untuk barang yang BELUM ada di katalog penerima → barang baru
     * dibuat di katalog penerima dengan stok = jumlah transfer.
     */
    // Catatan: nama method androidTest TIDAK boleh mengandung spasi (dilarang D8/DEX saat di-dex ke
    // APK), berbeda dari unit test JVM. Karena itu dipakai gaya camelCase (lihat BB-109 di KDoc atas).
    @Test
    fun konfirmasiMembuatBarangBaruDiKatalogPenerima() = runBlocking {
        transferDao.insert(transfer("TR-109"))   // nama "Bor", jumlah 2
        // Pastikan penerima PRJ-002 belum punya "Bor".
        assertEquals(null, katalogDao.findByProyekAndNama("PRJ-002", "Bor"))

        val ok = transferDao.konfirmasiTerimaAtomik("TR-109", "PRJ-002", 1000L, "SKU-BARU-109")

        assertTrue("Konfirmasi harus berhasil", ok)
        val masuk = katalogDao.findByProyekAndNama("PRJ-002", "Bor")
        assertNotNull("Barang baru dibuat di katalog penerima", masuk)
        assertEquals("Stok barang baru = jumlah transfer", 2, masuk!!.stok_lokal)
        assertEquals("Barang baru milik proyek penerima", "PRJ-002", masuk.id_proyek)
        assertEquals("SKU-BARU-109", masuk.sku_id)
    }

    /**
     * BB-110: konfirmasi transfer untuk barang yang SUDAH ada (nama sama) di katalog penerima →
     * stok barang itu bertambah, tidak ada barang dobel.
     */
    @Test
    fun konfirmasiMenambahStokBarangYangSudahAdaTanpaDuplikat() = runBlocking {
        // FK master_katalog.id_proyek → proyek: pastikan baris proyek ada sebelum menyeed katalog
        // (di produksi tabel proyek selalu terisi dari sinkronisasi; di DB in-memory harus diseed).
        katalogDao.ensureProyekAda("PRJ-002", "Proyek B")
        // Penerima PRJ-002 sudah punya "Bor" dengan stok 5 (sku berbeda dari sisi asal).
        katalogDao.upsert(
            MasterKatalogEntity(
                sku_id = "SKU-BOR-002", kategori = KategoriBarang.ALAT, nama_barang = "Bor",
                satuan = "unit", stok_lokal = 5, id_proyek = "PRJ-002"
            )
        )
        transferDao.insert(transfer("TR-110"))   // nama "Bor", jumlah 2

        val ok = transferDao.konfirmasiTerimaAtomik("TR-110", "PRJ-002", 2000L, "SKU-BARU-110")

        assertTrue(ok)
        val bor = katalogDao.getKatalogBySku("SKU-BOR-002")
        assertEquals("Stok barang yang sudah ada bertambah (5 + 2)", 7, bor!!.stok_lokal)
        // Tidak ada barang dobel: hanya satu baris "Bor" di PRJ-002.
        val jumlahBor = katalogDao.getAllKatalog("PRJ-002").first().count { it.nama_barang == "Bor" }
        assertEquals("Tidak ada barang dobel", 1, jumlahBor)
    }

    @Test
    fun konfirmasiTransferYangSudahSelesai_ditolak() = runBlocking {
        transferDao.insert(transfer("TR-2", status = "SELESAI"))

        val hasil = transferDao.konfirmasiTerimaAtomik("TR-2", "PRJ-002", 1000L, "SKU-BARU")

        assertFalse(hasil)
        assertEquals(null, katalogDao.findByProyekAndNama("PRJ-002", "Bor"))   // stok tak dibuat
    }

    /** Seed katalog SKU asal milik Proyek A (stok setelah dikurangi transfer). */
    private suspend fun seedKatalogAsal(stok: Int = 3) {
        // FK master_katalog.id_proyek → proyek: seed baris proyek dulu agar upsert katalog tak
        // ditolak di DB in-memory.
        katalogDao.ensureProyekAda("PRJ-001", "Proyek A")
        katalogDao.upsert(
            MasterKatalogEntity(
                sku_id = "SKU-ASAL", kategori = KategoriBarang.ALAT, nama_barang = "Bor",
                satuan = "unit", stok_lokal = stok, id_proyek = "PRJ-001"
            )
        )
    }

    @Test
    fun duaPembatalanBeruntun_hanyaSekaliDanTidakMengubahStokPenerima() = runBlocking {
        seedKatalogAsal(stok = 3)
        transferDao.insert(transfer("TR-3"))

        val pertama = transferDao.batalkanAtomik("TR-3", 1000L)
        val kedua = transferDao.batalkanAtomik("TR-3", 2000L)

        assertTrue(pertama)
        assertFalse(kedua)
        // Penerima hanya mengubah status; stok asal dipulihkan oleh perangkat pengirim saat pull.
        assertEquals(3, katalogDao.getKatalogBySku("SKU-ASAL")!!.stok_lokal)
        assertEquals("DIBATALKAN", transferDao.getById("TR-3")!!.status_transfer)
    }

    @Test
    fun pengirimMenarikDibatalkan_stokAsalKembaliSekali() = runBlocking {
        seedKatalogAsal(stok = 3)                                  // 5 - 2 (dikirim)
        transferDao.insert(transfer("TR-4").copy(sync_status = "SYNCED"))
        val remote = transfer("TR-4", status = "DIBATALKAN").copy(sync_status = "SYNCED", local_timestamp = 9_000L)

        val pertama = transferDao.terapkanTransferRemote(remote, "Proyek A")
        val kedua = transferDao.terapkanTransferRemote(remote, "Proyek A")   // tarikan ulang

        assertTrue(pertama)
        assertFalse(kedua)
        assertEquals("Stok kembali sekali (3 + 2)", 5, katalogDao.getKatalogBySku("SKU-ASAL")!!.stok_lokal)
        assertEquals("DIBATALKAN", transferDao.getById("TR-4")!!.status_transfer)
    }

    @Test
    fun proyekLainMenarikDibatalkan_stokTidakBerubah() = runBlocking {
        seedKatalogAsal(stok = 3)
        transferDao.insert(transfer("TR-5").copy(sync_status = "SYNCED"))
        val remote = transfer("TR-5", status = "DIBATALKAN").copy(sync_status = "SYNCED", local_timestamp = 9_000L)

        val hasil = transferDao.terapkanTransferRemote(remote, "Proyek B")  // bukan proyek asal

        assertFalse(hasil)
        assertEquals(3, katalogDao.getKatalogBySku("SKU-ASAL")!!.stok_lokal)
        assertEquals("DIBATALKAN", transferDao.getById("TR-5")!!.status_transfer)
    }

    @Test
    fun pengirimMenarikSelesai_stokAsalTidakBerubah() = runBlocking {
        seedKatalogAsal(stok = 3)
        transferDao.insert(transfer("TR-6").copy(sync_status = "SYNCED"))
        val remote = transfer("TR-6", status = "SELESAI").copy(sync_status = "SYNCED", local_timestamp = 9_000L)

        val hasil = transferDao.terapkanTransferRemote(remote, "Proyek A")

        assertFalse(hasil)
        assertEquals(3, katalogDao.getKatalogBySku("SKU-ASAL")!!.stok_lokal)
        assertEquals("SELESAI", transferDao.getById("TR-6")!!.status_transfer)
    }
}
