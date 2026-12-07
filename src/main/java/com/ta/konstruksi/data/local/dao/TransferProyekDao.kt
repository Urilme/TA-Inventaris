    package com.ta.konstruksi.data.local.dao

import androidx.room.*
import com.ta.konstruksi.data.local.entity.MasterKatalogEntity
import com.ta.konstruksi.data.local.entity.TransferProyekEntity
import com.ta.konstruksi.domain.repository.HasilBuatTransfer
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TransferProyekDao {
    @Query("SELECT * FROM transfer_proyek ORDER BY local_timestamp DESC")
    abstract fun getAllTransfer(): Flow<List<TransferProyekEntity>>

    // Riwayat per proyek + berpaginasi (B2/B3): transfer yang MELIBATKAN proyek aktif sebagai
    // pengirim (asal) ATAU penerima (tujuan), terbaru dulu, dibatasi LIMIT. COLLATE NOCASE karena
    // proyek disimpan sebagai nama.
    @Query(
        "SELECT * FROM transfer_proyek WHERE (proyek_asal = :nama COLLATE NOCASE " +
            "OR proyek_tujuan = :nama COLLATE NOCASE) " +
            "AND local_timestamp BETWEEN :dari AND :sampai ORDER BY local_timestamp DESC LIMIT :limit"
    )
    abstract fun getRiwayatTransfer(nama: String, limit: Int, dari: Long, sampai: Long): Flow<List<TransferProyekEntity>>

    @Query("SELECT * FROM transfer_proyek WHERE id_transfer = :id")
    abstract suspend fun getById(id: String): TransferProyekEntity?

    // Transfer IN_TRANSIT yang menuju proyek [nama] — untuk notifikasi "aset masuk".
    // COLLATE NOCASE karena proyek_tujuan diisi berdasarkan nama proyek (registry).
    @Query("SELECT * FROM transfer_proyek WHERE status_transfer = 'IN_TRANSIT' AND proyek_tujuan = :nama COLLATE NOCASE")
    abstract suspend fun getIncomingInTransit(nama: String): List<TransferProyekEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(transfer: TransferProyekEntity)

    // Bump local_timestamp agar perubahan status menang LWW saat ditarik perangkat lain.
    @Query("UPDATE transfer_proyek SET status_transfer = :status, sync_status = 'PENDING', local_timestamp = :timestamp WHERE id_transfer = :id")
    abstract suspend fun updateStatus(id: String, status: String, timestamp: Long)

    // Sertakan IN_TRANSIT agar item yang tersinkron terputus dipulihkan pada siklus berikutnya
    @Query("SELECT * FROM transfer_proyek WHERE sync_status IN ('PENDING', 'IN_TRANSIT')")
    abstract suspend fun getPending(): List<TransferProyekEntity>

    // Batch unggah terbatas (B1).
    @Query("SELECT * FROM transfer_proyek WHERE sync_status IN ('PENDING', 'IN_TRANSIT') ORDER BY local_timestamp ASC LIMIT :limit")
    abstract suspend fun getPendingBatch(limit: Int): List<TransferProyekEntity>

    @Query("SELECT COUNT(*) FROM transfer_proyek WHERE sync_status IN ('PENDING', 'IN_TRANSIT')")
    abstract suspend fun countPending(): Int

    @Query("UPDATE transfer_proyek SET sync_status = :status WHERE id_transfer = :id")
    abstract suspend fun updateSyncStatus(id: String, status: String)

    @Query("UPDATE transfer_proyek SET sync_status = 'SYNCED' WHERE id_transfer = :id")
    abstract suspend fun markSynced(id: String)

    // --- Operasi katalog penunjang konfirmasi/pembatalan atomik ---
    @Query("SELECT * FROM master_katalog WHERE id_proyek = :idProyek AND nama_barang = :nama LIMIT 1")
    abstract suspend fun cariKatalogProyekNama(idProyek: String, nama: String): MasterKatalogEntity?

    @Query("SELECT stok_lokal FROM master_katalog WHERE sku_id = :sku")
    abstract suspend fun stokKatalog(sku: String): Int?

    @Query("UPDATE master_katalog SET stok_lokal = stok_lokal + :delta, sync_status = 'PENDING' WHERE sku_id = :sku")
    abstract suspend fun tambahStokKatalog(sku: String, delta: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertKatalog(item: MasterKatalogEntity)

    // Jaga-jaga FK master_katalog.id_proyek → proyek.id_proyek (MIGRATION_9_10): proyek tujuan
    // transfer bisa saja belum sempat tersinkron ke cache lokal (mis. konfirmasi dilakukan sebelum
    // registry proyek pernah ditarik). INSERT OR IGNORE supaya tidak menimpa nama_proyek asli kalau
    // baris itu sudah ada; kalau belum ada, dibuat placeholder dulu supaya insertKatalog di bawah
    // tidak ditolak FK. Nama aslinya akan menimpa placeholder ini otomatis saat sinkronisasi berikut.
    @Query("INSERT OR IGNORE INTO proyek (id_proyek, nama_proyek) VALUES (:idProyek, :namaFallback)")
    abstract suspend fun ensureProyekAda(idProyek: String, namaFallback: String)

    /**
     * Buat transfer secara ATOMIK & idempoten. Guard baca-cek-tulis dalam satu transaksi:
     * (1) tolak bila id_transfer sudah ada — ketukan kedua (id dibangkitkan sekali saat dialog
     * dibuka) tidak menambah baris maupun mengurangi stok lagi; (2) pastikan stok proyek asal
     * cukup; (3) kurangi stok (PENDING) lalu simpan transfer. Ini pelengkap penjaga sinkron di
     * ViewModel — tetap aman walau guard UI terlewat (rekomposisi / mati proses).
     */
    @Transaction
    open suspend fun buatTransferAtomik(t: TransferProyekEntity): HasilBuatTransfer {
        if (getById(t.id_transfer) != null) return HasilBuatTransfer.DUPLIKAT
        val stok = stokKatalog(t.sku_id) ?: return HasilBuatTransfer.STOK_KURANG
        if (stok < t.jumlah) return HasilBuatTransfer.STOK_KURANG
        tambahStokKatalog(t.sku_id, -t.jumlah)   // kurangi stok proyek asal
        insert(t)
        return HasilBuatTransfer.SUKSES
    }

    /**
     * Konfirmasi penerimaan transfer secara ATOMIK: baca status, pastikan masih IN_TRANSIT,
     * tambah stok ke katalog proyek penerima (buat entri baru bila belum ada), lalu ubah status
     * jadi SELESAI — semuanya dalam satu transaksi. Guard baca-cek-tulis ini mencegah stok dobel
     * akibat double-submit maupun konfirmasi ulang transfer yang sama (mis. tertarik pull).
     *
     * @return true bila benar-benar dikonfirmasi; false bila transfer tak ada / bukan IN_TRANSIT.
     */
    @Transaction
    open suspend fun konfirmasiTerimaAtomik(
        idTransfer: String,
        idProyekPenerima: String,
        now: Long,
        skuBaru: String
    ): Boolean {
        val t = getById(idTransfer) ?: return false
        if (t.status_transfer != "IN_TRANSIT") return false   // sudah SELESAI/DIBATALKAN → tolak
        if (t.nama_barang.isBlank()) {
            // Transfer lama tanpa snapshot: tambah stok pada sku asal (perilaku lama).
            tambahStokKatalog(t.sku_id, t.jumlah)
        } else {
            val existing = cariKatalogProyekNama(idProyekPenerima, t.nama_barang)
            if (existing != null) {
                tambahStokKatalog(existing.sku_id, t.jumlah)
            } else {
                ensureProyekAda(idProyekPenerima, t.proyek_tujuan)
                insertKatalog(
                    MasterKatalogEntity(
                        sku_id = skuBaru,
                        kategori = t.kategori,
                        nama_barang = t.nama_barang,
                        satuan = t.satuan,
                        stok_lokal = t.jumlah,
                        stok_minimum = 0,
                        id_proyek = idProyekPenerima,
                        sync_status = "PENDING",
                        local_timestamp = now
                    )
                )
            }
        }
        updateStatus(idTransfer, "SELESAI", now)
        return true
    }

    /**
     * Batalkan (tolak) transfer secara ATOMIK di sisi PENERIMA: pastikan masih IN_TRANSIT, lalu
     * ubah status jadi DIBATALKAN. @return false bila sudah bukan IN_TRANSIT.
     *
     * Stok TIDAK dikembalikan di sini: katalog proyek asal tidak ada di Room perangkat penerima
     * (katalog ditarik per proyek), jadi menambah stok ke sku_id asal dari sini tidak berdampak.
     * Pengembalian stok dilakukan oleh perangkat PENGIRIM saat menarik status DIBATALKAN — lihat
     * [terapkanTransferRemote].
     */
    @Transaction
    open suspend fun batalkanAtomik(idTransfer: String, now: Long): Boolean {
        val t = getById(idTransfer) ?: return false
        if (t.status_transfer != "IN_TRANSIT") return false
        updateStatus(idTransfer, "DIBATALKAN", now)
        return true
    }

    /**
     * Terapkan versi server satu transfer ke Room secara ATOMIK (dipanggil saat pull, setelah lolos
     * aturan LWW). Bila transfer milik proyek aktif sebagai ASAL berubah IN_TRANSIT → DIBATALKAN
     * (penerima menolak), stok dikembalikan ke SKU asal dalam transaksi yang sama.
     *
     * Guard "hanya sekali": pengembalian hanya terjadi bila status LOKAL masih IN_TRANSIT. Setelah
     * baris ditimpa menjadi DIBATALKAN, tarikan berikutnya tidak memenuhi syarat lagi.
     *
     * @return true bila stok proyek asal dikembalikan.
     */
    @Transaction
    open suspend fun terapkanTransferRemote(remote: TransferProyekEntity, namaProyekAktif: String): Boolean {
        val local = getById(remote.id_transfer)
        val kembalikanStok = local != null &&
            local.status_transfer == "IN_TRANSIT" &&
            remote.status_transfer == "DIBATALKAN" &&
            namaProyekAktif.isNotBlank() &&
            local.proyek_asal.equals(namaProyekAktif, ignoreCase = true)
        if (kembalikanStok) tambahStokKatalog(local!!.sku_id, local.jumlah)
        insert(remote)
        return kembalikanStok
    }
}
