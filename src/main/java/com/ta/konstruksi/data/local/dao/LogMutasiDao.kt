package com.ta.konstruksi.data.local.dao

import androidx.room.*
import com.ta.konstruksi.data.local.entity.LogMutasiEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class LogMutasiDao {
    @Query("SELECT * FROM log_mutasi ORDER BY local_timestamp DESC")
    abstract fun getAllMutasi(): Flow<List<LogMutasiEntity>>

    // Riwayat per proyek + berpaginasi (B2/B3): hanya mutasi proyek aktif, terbaru dulu, dibatasi LIMIT.
    @Query("SELECT * FROM log_mutasi WHERE id_proyek = :proyek AND local_timestamp BETWEEN :dari AND :sampai ORDER BY local_timestamp DESC LIMIT :limit")
    abstract fun getRiwayatMutasi(proyek: String, limit: Int, dari: Long, sampai: Long): Flow<List<LogMutasiEntity>>

    @Query("SELECT * FROM log_mutasi WHERE id_transaksi = :id")
    abstract suspend fun getById(id: String): LogMutasiEntity?

    // Jumlah riwayat mutasi untuk suatu barang — dipakai memblokir hapus katalog (FK RESTRICT).
    @Query("SELECT COUNT(*) FROM log_mutasi WHERE sku_id = :skuId")
    abstract suspend fun countBySku(skuId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(mutasi: LogMutasiEntity)

    // Jaga-jaga FK log_mutasi.id_proyek → proyek.id_proyek (MIGRATION_9_10): proyek aktif
    // perangkat bisa saja belum sempat tersinkron ke cache lokal (mis. mutasi pertama dicatat
    // sebelum registry proyek pernah ditarik). INSERT OR IGNORE — tidak menimpa baris yang sudah
    // ada, dan nama aslinya akan menimpa placeholder ini otomatis saat sinkronisasi berikutnya.
    @Query("INSERT OR IGNORE INTO proyek (id_proyek, nama_proyek) VALUES (:idProyek, :namaFallback)")
    abstract suspend fun ensureProyekAda(idProyek: String, namaFallback: String)

    // Sertakan IN_TRANSIT agar item yang tersinkron terputus dipulihkan pada siklus berikutnya
    @Query("SELECT * FROM log_mutasi WHERE sync_status IN ('PENDING', 'IN_TRANSIT')")
    abstract suspend fun getPending(): List<LogMutasiEntity>

    // Batch unggah terbatas (B1): cegah kehabisan waktu WorkManager saat antrean menumpuk.
    @Query("SELECT * FROM log_mutasi WHERE sync_status IN ('PENDING', 'IN_TRANSIT') ORDER BY local_timestamp ASC LIMIT :limit")
    abstract suspend fun getPendingBatch(limit: Int): List<LogMutasiEntity>

    @Query("SELECT COUNT(*) FROM log_mutasi WHERE sync_status IN ('PENDING', 'IN_TRANSIT')")
    abstract suspend fun countPending(): Int

    @Query("UPDATE log_mutasi SET sync_status = :status WHERE id_transaksi = :id")
    abstract suspend fun updateSyncStatus(id: String, status: String)

    @Query("UPDATE log_mutasi SET sync_status = 'SYNCED' WHERE id_transaksi = :id")
    abstract suspend fun markSynced(id: String)

    // --- Operasi atomik stok + mutasi (lihat recordMutasiAtomic) ---
    @Query("SELECT stok_lokal FROM master_katalog WHERE sku_id = :skuId")
    abstract suspend fun getStok(skuId: String): Int?

    @Query("UPDATE master_katalog SET stok_lokal = stok_lokal + :delta, sync_status = 'PENDING' WHERE sku_id = :skuId")
    abstract suspend fun updateStok(skuId: String, delta: Int)

    /**
     * Catat mutasi DAN perbarui stok dalam SATU transaksi atomik.
     *
     * Mencegah race condition (stok minus) saat dua CHECK_OUT bersamaan pada SKU yang sama:
     * pembacaan stok + validasi + penulisan terjadi di dalam transaksi yang sama, sehingga
     * transaksi kedua melihat stok yang sudah dikurangi oleh transaksi pertama.
     *
     * @param delta positif untuk CHECK_IN, negatif untuk CHECK_OUT.
     * @return true bila tersimpan; false bila stok tidak mencukupi (transaksi dibatalkan).
     */
    @Transaction
    open suspend fun recordMutasiAtomic(mutasi: LogMutasiEntity, delta: Int): Boolean {
        if (delta < 0) {
            val current = getStok(mutasi.sku_id) ?: return false
            if (current + delta < 0) return false   // stok tidak mencukupi → batalkan
        }
        updateStok(mutasi.sku_id, delta)
        insert(mutasi)
        return true
    }
}
