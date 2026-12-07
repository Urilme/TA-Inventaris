package com.ta.konstruksi.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ta.konstruksi.domain.model.LogMutasi
import com.ta.konstruksi.domain.model.TransferProyek
import com.ta.konstruksi.domain.repository.KatalogRepository
import com.ta.konstruksi.domain.repository.MutasiRepository
import com.ta.konstruksi.domain.repository.TransferRepository
import com.ta.konstruksi.sync.SyncScheduler
import com.ta.konstruksi.util.JenisMutasi
import com.ta.konstruksi.util.SyncStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

sealed class RiwayatItem {
    data class Mutasi(
        val data: LogMutasi,
        val namaBarang: String = "",
        val kategori: String = "",
        val satuan: String = ""
    ) : RiwayatItem()
    data class Transfer(val data: TransferProyek, val namaBarang: String = "", val satuan: String = data.satuan) : RiwayatItem()

    val timestamp: Long get() = when (this) {
        is Mutasi -> data.local_timestamp
        is Transfer -> data.local_timestamp
    }
    val syncStatus: SyncStatus get() = when (this) {
        is Mutasi -> data.sync_status
        is Transfer -> data.sync_status
    }
    val label: String get() = when (this) {
        is Mutasi -> namaBarang.ifBlank { "Barang tidak dikenal" }
        is Transfer -> namaBarang.ifBlank { "Barang tidak dikenal" }
    }
}

data class RentangTanggal(val mulai: LocalDate? = null, val akhir: LocalDate? = null)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RiwayatViewModel @Inject constructor(
    private val mutasiRepository: MutasiRepository,
    private val transferRepository: TransferRepository,
    private val katalogRepository: KatalogRepository,
    private val syncScheduler: SyncScheduler
) : ViewModel() {

    val filterState = MutableStateFlow<SyncStatus?>(null)
    private val _rentangTanggal = MutableStateFlow(RentangTanggal())
    val rentangTanggal: StateFlow<RentangTanggal> = _rentangTanggal

    // Jumlah data yang belum tersinkron (PENDING/IN_TRANSIT), reaktif langsung dari Room —
    // ditampilkan sebagai lencana di Riwayat dan berkurang sendiri saat sinkronisasi berhasil.
    val pendingCount: StateFlow<Int> = combine(
        mutasiRepository.getAllMutasi(),
        transferRepository.getAllTransfer()
    ) { mutasi, transfer ->
        mutasi.count { it.sync_status != SyncStatus.SYNCED } +
            transfer.count { it.sync_status != SyncStatus.SYNCED }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Status sinkronisasi yang sedang berjalan. */
    val isRefreshing: StateFlow<Boolean> = syncScheduler.observeSyncing()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // Umpan balik hasil tarik-untuk-menyegarkan (event sekali-pakai → Snackbar di UI).
    private val _syncFeedback = MutableSharedFlow<SyncFeedback>(extraBufferCapacity = 1)
    val syncFeedback: SharedFlow<SyncFeedback> = _syncFeedback

    private var refreshJob: Job? = null

    /**
     * Dipicu gestur tarik-untuk-menyegarkan. Sinkronisasi tetap otomatis; ini hanya mempercepat
     * pemicunya lalu melaporkan hasilnya lewat [syncFeedback]. Jumlah data terkirim dihitung dari
     * penurunan [pendingCount] (reaktif dari Room) setelah sinkronisasi berjalan.
     */
    fun refresh(isOnline: Boolean) {
        if (refreshJob?.isActive == true) return
        // Luring: data lokal tidak hilang; beri tahu akan dikirim otomatis, dan tetap antre.
        if (!isOnline) {
            _syncFeedback.tryEmit(SyncFeedback.NoConnection)
            syncScheduler.requestSync()
            return
        }
        val sebelum = pendingCount.value
        if (sebelum == 0) {
            syncScheduler.requestSync()   // tetap tarik pembaruan terbaru dari server
            _syncFeedback.tryEmit(SyncFeedback.AllSynced)
            return
        }
        refreshJob = viewModelScope.launch {
            syncScheduler.requestSync()
            // Tunggu (reaktif dari Room) hingga ada data berpindah ke SYNCED, atau timeout.
            val turun = withTimeoutOrNull(SYNC_WAIT_MS) { pendingCount.first { it < sebelum } }
            _syncFeedback.tryEmit(
                if (turun != null) SyncFeedback.Synced(sebelum - turun)
                else SyncFeedback.NoConnection   // belum tuntas/gagal → data tetap aman
            )
        }
    }
    // Filter jenis mutasi (CHECK_IN/CHECK_OUT). null = semua jenis.
    val jenisFilter = MutableStateFlow<JenisMutasi?>(null)

    // Filter "hanya transfer" — saling eksklusif dengan [jenisFilter] (keduanya filter jenis riwayat).
    val hanyaTransfer = MutableStateFlow(false)

    // Paginasi (B2): batas baris termuat, bertambah PAGE_SIZE tiap "Muat lebih banyak".
    private val _limit = MutableStateFlow(PAGE_SIZE)

    // true bila salah satu sumber (mutasi/transfer) menyentuh batas — kemungkinan masih ada sisa.
    private val _canLoadMore = MutableStateFlow(false)
    val canLoadMore: StateFlow<Boolean> = _canLoadMore

    // Menandai emisi pertama agar bisa membedakan "sedang memuat" vs "riwayat kosong"
    private val _initialLoaded = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _initialLoaded
        .map { !it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val riwayatList: StateFlow<List<RiwayatItem>> = combine(_limit, rentangTanggal, ::Pair)
        .flatMapLatest { (limit, tanggal) ->
            val zona = ZoneId.systemDefault()
            val dari = tanggal.mulai?.atStartOfDay(zona)?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE
            val sampai = tanggal.akhir?.plusDays(1)?.atStartOfDay(zona)?.toInstant()
                ?.toEpochMilli()?.minus(1) ?: Long.MAX_VALUE
            combine(
                // Riwayat difilter per proyek aktif (B3) & dibatasi LIMIT (B2) di lapisan repo/DAO.
                mutasiRepository.getRiwayatMutasi(limit, dari, sampai),
                transferRepository.getRiwayatTransfer(limit, dari, sampai),
                katalogRepository.getAllKatalog(),
                filterState,
                combine(jenisFilter, hanyaTransfer) { j, t -> j to t }
            ) { mutasiList, transferList, katalogList, filter, (jenis, transferSaja) ->
                // Bila salah satu sumber penuh sampai LIMIT, kemungkinan masih ada baris lebih lama.
                _canLoadMore.value = mutasiList.size >= limit || transferList.size >= limit
                // Peta SKU -> nama barang agar riwayat menampilkan nama, bukan UUID
                val katalogBySku = katalogList.associateBy { it.sku_id }
                val items = mutableListOf<RiwayatItem>()
                mutasiList.forEach {
                    val barang = katalogBySku[it.sku_id]
                    items.add(RiwayatItem.Mutasi(it, barang?.nama_barang.orEmpty(), barang?.kategori.orEmpty(), barang?.satuan.orEmpty()))
                }
                // Transfer bersifat self-describing: bila SKU asal tidak ada di katalog proyek ini
                // (mis. transfer antar-proyek yang diterima), pakai snapshot nama_barang dari TransferProyek
                // agar tidak tampil "Barang tidak dikenal". Konsisten dgn TransferMasuk/TransferDetail.
                transferList.forEach {
                    val barang = katalogBySku[it.sku_id]
                    val nama = barang?.nama_barang.orEmpty().ifBlank { it.nama_barang }
                    val satuan = it.satuan.ifBlank { barang?.satuan.orEmpty() }
                    items.add(RiwayatItem.Transfer(it, nama, satuan))
                }
                var hasil: List<RiwayatItem> = items.sortedByDescending { it.timestamp }
                if (filter != null) hasil = hasil.filter { it.syncStatus == filter }
                // Filter jenis mutasi hanya berlaku bagi mutasi; transfer (tak punya jenis_mutasi)
                // disembunyikan saat filter jenis aktif — filter ini khusus arah gerak stok.
                if (jenis != null) hasil = hasil.filter { it is RiwayatItem.Mutasi && it.data.jenis_mutasi == jenis }
                if (transferSaja) hasil = hasil.filter { it is RiwayatItem.Transfer }
                hasil
            }
        }.onEach { _initialLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setFilter(status: SyncStatus?) {
        filterState.value = status
    }

    fun setJenisFilter(jenis: JenisMutasi?) {
        jenisFilter.value = jenis
        if (jenis != null) hanyaTransfer.value = false
    }

    fun setHanyaTransfer(aktif: Boolean) {
        hanyaTransfer.value = aktif
        if (aktif) jenisFilter.value = null
    }

    fun setRentangTanggal(rentang: RentangTanggal) {
        if (rentang.mulai != null && rentang.akhir != null && rentang.mulai > rentang.akhir) return
        _rentangTanggal.value = rentang
    }

    /** Kosongkan filter status sinkron, jenis, dan tanggal. */
    fun resetFilter() {
        filterState.value = null
        _rentangTanggal.value = RentangTanggal()
        jenisFilter.value = null
        hanyaTransfer.value = false
    }

    /** Muat halaman berikutnya (menambah batas baris termuat). */
    fun loadMore() {
        _limit.value += PAGE_SIZE
    }

    companion object {
        const val PAGE_SIZE = 100

        // Batas tunggu (ms) hasil sinkronisasi sebelum umpan balik dianggap "belum tuntas".
        private const val SYNC_WAIT_MS = 12_000L
    }
}
