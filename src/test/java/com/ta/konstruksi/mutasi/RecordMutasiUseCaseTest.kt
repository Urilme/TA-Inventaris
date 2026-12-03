package com.ta.konstruksi.mutasi

import com.google.common.truth.Truth.assertThat
import com.ta.konstruksi.domain.usecase.mutasi.RecordMutasiUseCase
import com.ta.konstruksi.testutil.FakeKatalogRepository
import com.ta.konstruksi.testutil.FakeMutasiRepository
import com.ta.konstruksi.testutil.masterKatalog
import com.ta.konstruksi.util.JenisMutasi
import com.ta.konstruksi.util.KategoriBarang
import com.ta.konstruksi.util.KondisiBarang
import com.ta.konstruksi.util.SyncStatus
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokMutasi
import com.ta.konstruksi.kelompok.KelompokKetahanan

/**
 * Uji aturan bisnis pencatatan mutasi: stok tidak minus, kondisi_barang wajib untuk alat
 * & null untuk bahan/scaffolding, field wajib, status awal PENDING.
 */
class RecordMutasiUseCaseTest {

    private lateinit var katalog: FakeKatalogRepository
    private lateinit var mutasi: FakeMutasiRepository
    private lateinit var useCase: RecordMutasiUseCase

    @Before
    fun setUp() {
        katalog = FakeKatalogRepository()
        mutasi = FakeMutasiRepository(katalog)
        useCase = RecordMutasiUseCase(mutasi, katalog)
    }

    private suspend fun record(
        sku: String = "SKU-1",
        jenis: JenisMutasi = JenisMutasi.CHECK_OUT,
        jumlah: Int = 2,
        kondisi: KondisiBarang? = null,
        lokasi: String = "Lantai 2",
        pj: String = "Budi"
    ) = useCase(
        skuId = sku, idMandor = "M1", idProyek = "PRJ-001",
        jenisMutasi = jenis, jumlah = jumlah, kondisiBarang = kondisi,
        lokasiPenggunaan = lokasi, penanggungjawab = pj
    )

    @Test
    @Category(KelompokMutasi::class)
    fun `check-in menambah stok dan menyimpan mutasi berstatus PENDING`() = runTest {
        katalog.put(masterKatalog(stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_IN, jumlah = 5, lokasi = "")
        assertThat(r.isSuccess).isTrue()
        assertThat(katalog.current("SKU-1")!!.stok_lokal).isEqualTo(15)
        assertThat(mutasi.recorded).hasSize(1)
        assertThat(mutasi.recorded.last().sync_status).isEqualTo(SyncStatus.PENDING)
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `check-out valid mengurangi stok`() = runTest {
        katalog.put(masterKatalog(stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_OUT, jumlah = 4)
        assertThat(r.isSuccess).isTrue()
        assertThat(katalog.current("SKU-1")!!.stok_lokal).isEqualTo(6)
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `check-out sama dengan stok lokal menyisakan stok tepat nol`() = runTest {
        katalog.put(masterKatalog(stok = 5))
        val r = record(jenis = JenisMutasi.CHECK_OUT, jumlah = 5)
        assertThat(r.isSuccess).isTrue()
        assertThat(katalog.current("SKU-1")!!.stok_lokal).isEqualTo(0)
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `check-out melebihi stok lokal ditolak dan stok tidak berubah`() = runTest {
        katalog.put(masterKatalog(stok = 3))
        val r = record(jenis = JenisMutasi.CHECK_OUT, jumlah = 5)
        assertThat(r.isFailure).isTrue()
        assertThat(r.exceptionOrNull()!!.message).contains("Stok tidak mencukupi")
        assertThat(katalog.current("SKU-1")!!.stok_lokal).isEqualTo(3)
        assertThat(mutasi.recorded).isEmpty()
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `kondisi barang wajib diisi untuk kategori alat`() = runTest {
        katalog.put(masterKatalog(kategori = KategoriBarang.ALAT, stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_OUT, jumlah = 1, kondisi = null)
        assertThat(r.isFailure).isTrue()
        assertThat(r.exceptionOrNull()!!.message).contains("Kondisi barang wajib")
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `kondisi barang tersimpan untuk kategori alat`() = runTest {
        katalog.put(masterKatalog(kategori = KategoriBarang.ALAT, stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_OUT, jumlah = 1, kondisi = KondisiBarang.RUSAK_RINGAN)
        assertThat(r.isSuccess).isTrue()
        assertThat(mutasi.recorded.last().kondisi_barang).isEqualTo(KondisiBarang.RUSAK_RINGAN)
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `kondisi barang dipaksa null untuk kategori bahan`() = runTest {
        katalog.put(masterKatalog(kategori = KategoriBarang.BAHAN, stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_OUT, jumlah = 1, kondisi = KondisiBarang.BAIK)
        assertThat(r.isSuccess).isTrue()
        assertThat(mutasi.recorded.last().kondisi_barang).isNull()
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `kondisi barang dipaksa null untuk kategori scaffolding`() = runTest {
        katalog.put(masterKatalog(kategori = KategoriBarang.SCAFFOLDING, stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_OUT, jumlah = 1, kondisi = KondisiBarang.BAIK)
        assertThat(r.isSuccess).isTrue()
        assertThat(mutasi.recorded.last().kondisi_barang).isNull()
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `penanggungjawab wajib diisi`() = runTest {
        katalog.put(masterKatalog(stok = 10))
        val r = record(pj = "   ")
        assertThat(r.isFailure).isTrue()
        assertThat(r.exceptionOrNull()!!.message).contains("Penanggung jawab wajib")
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `lokasi penggunaan wajib untuk check-out`() = runTest {
        katalog.put(masterKatalog(stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_OUT, lokasi = "")
        assertThat(r.isFailure).isTrue()
        assertThat(r.exceptionOrNull()!!.message).contains("Lokasi penggunaan wajib")
    }

    @Test
    @Category(KelompokMutasi::class)
    fun `mutasi barang tidak dikenal ditolak`() = runTest {
        val r = record(sku = "TIDAK-ADA")
        assertThat(r.isFailure).isTrue()
        assertThat(r.exceptionOrNull()!!.message).contains("Barang tidak ditemukan")
    }

    // ---- Kegagalan penyimpanan (mis. penyimpanan penuh) ----
    // Mensimulasikan kegagalan I/O Room lewat FakeMutasiRepository.throwOnRecord, dan
    // membuktikan use case menangkapnya lalu mengembalikan Result.failure (bukan crash).
    @Test
    @Category(KelompokKetahanan::class)
    fun `kegagalan penyimpanan akibat penyimpanan penuh tidak menyebabkan crash`() = runTest {
        katalog.put(masterKatalog(stok = 10))
        mutasi.throwOnRecord = java.io.IOException("disk penuh")

        val r = record(jenis = JenisMutasi.CHECK_OUT, jumlah = 2)

        assertThat(r.isFailure).isTrue()
        assertThat(r.exceptionOrNull()!!.message).contains("Gagal menyimpan mutasi")
        // Stok tidak berubah karena penyimpanan gagal sebelum sempat ter-commit.
        assertThat(katalog.current("SKU-1")!!.stok_lokal).isEqualTo(10)
    }

    // ================== Skenario Black-Box No. 78–81, 85 ==================

    /** BB-078: check-out tanpa lokasi penggunaan → ditolak. */
    @Test
    @Category(KelompokMutasi::class)
    fun `check-out tanpa lokasi penggunaan ditolak`() = runTest {
        katalog.put(masterKatalog(stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_OUT, lokasi = "")
        assertThat(r.isFailure).isTrue()
        assertThat(r.exceptionOrNull()!!.message).contains("Lokasi penggunaan wajib")
        assertThat(mutasi.recorded).isEmpty()
    }

    /** BB-079: check-in tanpa lokasi penggunaan → diterima (lokasi hanya wajib untuk check-out). */
    @Test
    @Category(KelompokMutasi::class)
    fun `check-in tanpa lokasi penggunaan diterima`() = runTest {
        katalog.put(masterKatalog(stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_IN, jumlah = 3, lokasi = "")
        assertThat(r.isSuccess).isTrue()
        assertThat(katalog.current("SKU-1")!!.stok_lokal).isEqualTo(13)
    }

    /** BB-080: penanggung jawab dikosongkan → ditolak. */
    @Test
    @Category(KelompokMutasi::class)
    fun `penanggung jawab dikosongkan ditolak`() = runTest {
        katalog.put(masterKatalog(stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_IN, jumlah = 1, lokasi = "", pj = "   ")
        assertThat(r.isFailure).isTrue()
        assertThat(r.exceptionOrNull()!!.message).contains("Penanggung jawab wajib")
        assertThat(mutasi.recorded).isEmpty()
    }

    /** BB-081: catatan dikosongkan (null) → tetap tersimpan. */
    @Test
    @Category(KelompokMutasi::class)
    fun `catatan dikosongkan tetap tersimpan`() = runTest {
        katalog.put(masterKatalog(stok = 10))
        // record() tidak mengisi catatan → useCase menerima catatan null.
        val r = record(jenis = JenisMutasi.CHECK_IN, jumlah = 2, lokasi = "")
        assertThat(r.isSuccess).isTrue()
        assertThat(mutasi.recorded).hasSize(1)
        assertThat(mutasi.recorded.last().catatan).isNull()
    }

    /** BB-085: mutasi barang bahan → kondisi tidak relevan, tersimpan null walau dikirim non-null. */
    @Test
    @Category(KelompokMutasi::class)
    fun `mutasi barang bahan menyimpan kondisi null`() = runTest {
        katalog.put(masterKatalog(kategori = KategoriBarang.BAHAN, stok = 10))
        val r = record(jenis = JenisMutasi.CHECK_IN, jumlah = 1, lokasi = "", kondisi = KondisiBarang.BAIK)
        assertThat(r.isSuccess).isTrue()
        assertThat(mutasi.recorded.last().kondisi_barang).isNull()
    }
}
