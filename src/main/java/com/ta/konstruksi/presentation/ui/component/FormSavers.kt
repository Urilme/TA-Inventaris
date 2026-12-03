package com.ta.konstruksi.presentation.ui.component

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.ta.konstruksi.domain.model.MasterKatalog
import com.ta.konstruksi.util.JenisMutasi
import com.ta.konstruksi.util.KondisiBarang
import com.ta.konstruksi.util.SyncStatus

/**
 * Saver kustom agar isian formulir yang tipenya tidak otomatis didukung `rememberSaveable`
 * (enum & data class) tetap bertahan melewati perubahan konfigurasi (mis. rotasi layar) —
 * memperbaiki skenario Black-Box No. 36. Nilai enum disimpan sebagai nama (bukan diubah jadi
 * String di seluruh kode), lalu dipulihkan lewat `valueOf`; data class disimpan per-field.
 */

/** Saver untuk enum jenis mutasi (CHECK_IN/CHECK_OUT). */
val JenisMutasiSaver: Saver<JenisMutasi, String> = Saver(
    save = { it.name },
    restore = { JenisMutasi.valueOf(it) }
)

/** Saver untuk enum kondisi barang (BAIK/RUSAK_RINGAN/RUSAK_BERAT). */
val KondisiBarangSaver: Saver<KondisiBarang, String> = Saver(
    save = { it.name },
    restore = { KondisiBarang.valueOf(it) }
)

/**
 * Saver untuk barang terpilih (`MasterKatalog?`). Nilai null diwakili daftar kosong agar
 * "belum memilih barang" ikut terpulihkan dengan benar. Semua field yang disimpan bertipe
 * primitif/String sehingga aman masuk Bundle saved instance state.
 */
val MasterKatalogSaver: Saver<MasterKatalog?, Any> = listSaver<MasterKatalog?, Any>(
    save = { item ->
        if (item == null) emptyList()
        else listOf(
            item.sku_id,
            item.kategori,
            item.nama_barang,
            item.satuan,
            item.stok_lokal,
            item.stok_minimum,
            item.id_proyek,
            item.sync_status.name,
            item.local_timestamp
        )
    },
    restore = { list ->
        if (list.isEmpty()) null
        else MasterKatalog(
            sku_id = list[0] as String,
            kategori = list[1] as String,
            nama_barang = list[2] as String,
            satuan = list[3] as String,
            stok_lokal = list[4] as Int,
            stok_minimum = list[5] as Int,
            id_proyek = list[6] as String,
            sync_status = SyncStatus.valueOf(list[7] as String),
            local_timestamp = list[8] as Long
        )
    }
)
