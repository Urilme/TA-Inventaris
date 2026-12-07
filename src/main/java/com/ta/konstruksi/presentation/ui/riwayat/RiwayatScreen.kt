package com.ta.konstruksi.presentation.ui.riwayat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import com.ta.konstruksi.presentation.ui.component.AppPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.ta.konstruksi.domain.model.TransferProyek
import com.ta.konstruksi.presentation.navigation.Screen
import com.ta.konstruksi.presentation.ui.component.AppBottomBar
import com.ta.konstruksi.presentation.ui.component.ListSkeleton
import com.ta.konstruksi.presentation.ui.component.SyncStatusBadge
import com.ta.konstruksi.presentation.ui.theme.AmberBg
import com.ta.konstruksi.presentation.ui.theme.AmberBorder
import com.ta.konstruksi.presentation.ui.theme.AmberMain
import com.ta.konstruksi.presentation.ui.theme.AmberText
import com.ta.konstruksi.presentation.ui.theme.AppBackground
import com.ta.konstruksi.presentation.ui.theme.BorderLight
import com.ta.konstruksi.presentation.ui.theme.GreenBg
import com.ta.konstruksi.presentation.ui.theme.GreenBorder
import com.ta.konstruksi.presentation.ui.theme.GreenMain
import com.ta.konstruksi.presentation.ui.theme.Navy
import com.ta.konstruksi.presentation.ui.theme.RedBg
import com.ta.konstruksi.presentation.ui.theme.RedBorder
import com.ta.konstruksi.presentation.ui.theme.RedMain
import com.ta.konstruksi.presentation.ui.theme.TextSecondary
import com.ta.konstruksi.presentation.ui.theme.TextSubtle
import com.ta.konstruksi.presentation.viewmodel.RentangTanggal
import com.ta.konstruksi.presentation.viewmodel.RiwayatItem
import com.ta.konstruksi.presentation.viewmodel.RiwayatViewModel
import com.ta.konstruksi.util.JenisMutasi
import com.ta.konstruksi.util.KondisiBarang
import com.ta.konstruksi.util.SearchFilter
import com.ta.konstruksi.util.StatusTransfer
import com.ta.konstruksi.util.SyncStatus
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RiwayatScreen(
    navController: NavController,
    isOnline: Boolean = false,
    viewModel: RiwayatViewModel = hiltViewModel()
) {
    val riwayatList by viewModel.riwayatList.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val jenisFilter by viewModel.jenisFilter.collectAsStateWithLifecycle()
    val hanyaTransfer by viewModel.hanyaTransfer.collectAsStateWithLifecycle()
    val rentangTanggal by viewModel.rentangTanggal.collectAsStateWithLifecycle()
    var showFilterSheet by remember { mutableStateOf(false) }
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val canLoadMore by viewModel.canLoadMore.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingCount.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }
    val adaFilterTanggal = rentangTanggal.mulai != null || rentangTanggal.akhir != null
    val jumlahFilterAktif = listOf(filterState != null, jenisFilter != null || hanyaTransfer, adaFilterTanggal).count { it }
    val adaFilterAktif = jumlahFilterAktif > 0

    val filtered = riwayatList.filter {
        val sku = when (it) {
            is RiwayatItem.Mutasi -> it.data.sku_id
            is RiwayatItem.Transfer -> it.data.sku_id
        }
        SearchFilter.matchesRiwayat(it.label, sku, searchQuery)
    }

    Box(modifier = Modifier.fillMaxSize().background(AppBackground)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Navy header with search
            Column(modifier = Modifier.fillMaxWidth().background(Navy).statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Riwayat Mutasi", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                        // Lencana jumlah data menunggu sinkron — reaktif dari Room, berkurang sendiri
                        // saat sinkronisasi berhasil (0 → disembunyikan).
                        if (pendingCount > 0) {
                            Spacer(Modifier.width(10.dp))
                            PendingSyncBadge(pendingCount)
                        }
                    }
                    // Network badge (inline DARING/LURING)
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(999.dp))
                            .background(if (isOnline) Color(0x295fe39a) else Color(0x1AFFFFFF))
                            .border(1.dp, if (isOnline) Color(0x595fe39a) else Color(0x2DFFFFFF), RoundedCornerShape(999.dp))
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(Modifier.size(8.dp).clip(CircleShape).background(if (isOnline) GreenMain else AmberMain))
                        Spacer(Modifier.width(7.dp))
                        Text(if (isOnline) "ONLINE" else "OFFLINE", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Color.White)
                    }
                }
                Spacer(Modifier.height(12.dp))
                // Search bar
                Row(
                    modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color.White).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, null, tint = TextSubtle, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = searchQuery, onValueChange = { searchQuery = it },
                        modifier = Modifier.weight(1f),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = Navy),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) Text("Cari barang…", fontSize = 15.sp, color = TextSubtle)
                            inner()
                        }
                    )
                    // Tombol filter: membuka bottom sheet. Titik penanda tampil bila ada filter aktif.
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).clickable { showFilterSheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = "Filter riwayat", tint = Navy, modifier = Modifier.size(22.dp))
                        if (jumlahFilterAktif > 0) {
                            Box(
                                modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 2.dp)
                                    .size(16.dp).clip(CircleShape).background(AmberMain),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$jumlahFilterAktif", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }

            // Ringkasan filter aktif (hanya tampil bila ada filter) — ketuk × untuk melepas.
            if (adaFilterAktif) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().background(AppBackground).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    filterState?.let { st ->
                        item {
                            ActiveFilterChip(
                                label = st.labelFilterRiwayat(),
                                onRemove = { viewModel.setFilter(null) }
                            )
                        }
                    }
                    jenisFilter?.let { j ->
                        item {
                            ActiveFilterChip(
                                label = if (j == JenisMutasi.CHECK_IN) "Masuk" else "Keluar",
                                onRemove = { viewModel.setJenisFilter(null) }
                            )
                        }
                    }
                    if (hanyaTransfer) {
                        item { ActiveFilterChip(label = "Transfer", onRemove = { viewModel.setHanyaTransfer(false) }) }
                    }
                    if (adaFilterTanggal) {
                        item {
                            ActiveFilterChip(
                                label = rentangTanggal.labelFilterRiwayat(),
                                onRemove = { viewModel.setRentangTanggal(RentangTanggal()) }
                            )
                        }
                    }
                    item {
                        Text(
                            "Hapus semua", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Navy,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { viewModel.resetFilter() }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }

            Box(modifier = Modifier.weight(1f)) {
                AppPullToRefreshBox(
                    isRefreshing = isRefreshing,
                    isOnline = isOnline,
                    onRefresh = { viewModel.refresh(isOnline) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (isLoading) {
                        ListSkeleton(modifier = Modifier.fillMaxSize(), rows = 7)
                    } else if (filtered.isEmpty()) {
                        // Beri ruang navbar (118dp) agar konten benar-benar terpusat di area terlihat
                        Box(
                            modifier = Modifier.fillMaxSize().padding(bottom = 118.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 40.dp)) {
                                Box(
                                    modifier = Modifier.size(96.dp).clip(CircleShape).background(Color(0xFFeef1f3)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.History, null, tint = Color(0xFFa7b2bc), modifier = Modifier.size(46.dp))
                                }
                                Spacer(Modifier.height(18.dp))
                                Text(
                                    if (!adaFilterAktif) "Belum ada riwayat" else "Tidak ada riwayat pada filter ini",
                                    fontSize = 17.sp, fontWeight = FontWeight.Black, color = Navy
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    if (!adaFilterAktif) "Semua mutasi & transfer yang kamu catat akan muncul di sini."
                                    else "Coba ubah filter untuk melihat riwayat lainnya.",
                                    fontSize = 13.sp, color = TextSubtle,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 19.sp
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered) { item ->
                                RiwayatCard(item = item)
                            }
                            // Paginasi (B2): muat halaman berikutnya bila masih ada sisa riwayat lebih lama.
                            if (canLoadMore) {
                                item {
                                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            "Muat lebih banyak",
                                            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Navy,
                                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color.White)
                                                .border(1.5.dp, BorderLight, RoundedCornerShape(999.dp))
                                                .clickable { viewModel.loadMore() }
                                                .padding(horizontal = 20.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(118.dp)) }
                        }
                    }
                }
            }
        }

        // Navbar bawah bersama
        AppBottomBar(
            navController = navController,
            currentRoute = Screen.Riwayat.route,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showFilterSheet) {
        RiwayatFilterSheet(
            status = filterState,
            jenis = jenisFilter,
            hanyaTransfer = hanyaTransfer,
            rentangTanggal = rentangTanggal,
            onRentangTanggal = viewModel::setRentangTanggal,
            onStatus = { viewModel.setFilter(it) },
            onJenis = { viewModel.setJenisFilter(it) },
            onSemuaJenis = { viewModel.setJenisFilter(null); viewModel.setHanyaTransfer(false) },
            onTransfer = { viewModel.setHanyaTransfer(true) },
            onReset = { viewModel.resetFilter() },
            onDismiss = { showFilterSheet = false }
        )
    }
}

/** Lencana kecil "N menunggu sinkron" di header — jumlah data PENDING/IN_TRANSIT dari Room. */
@Composable
private fun PendingSyncBadge(count: Int) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(AmberBg)
            .border(1.dp, AmberBorder, RoundedCornerShape(999.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.HourglassEmpty, null, tint = AmberMain, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(5.dp))
        Text("$count menunggu sinkron", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AmberText)
    }
}

@Composable
private fun RiwayatCard(item: RiwayatItem) {
    val formatter = SimpleDateFormat("HH:mm", Locale("id"))
    val fullFormatter = SimpleDateFormat("dd MMM yyyy", Locale("id"))
    val nowCal = Calendar.getInstance()

    fun timeLabel(ts: Long): String {
        val itemCal = Calendar.getInstance().apply { timeInMillis = ts }
        val sameYear = itemCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
        val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - itemCal.get(Calendar.DAY_OF_YEAR)
        return when {
            sameYear && dayDiff == 0 -> formatter.format(Date(ts))
            sameYear && dayDiff == 1 -> "Kemarin ${formatter.format(Date(ts))}"
            else -> fullFormatter.format(Date(ts))
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White)
            .border(1.5.dp, BorderLight, RoundedCornerShape(16.dp)).padding(14.dp)
    ) {
        when (item) {
            is RiwayatItem.Mutasi -> {
                val mutasi = item.data
                val barangKeluar = mutasi.jenis_mutasi == JenisMutasi.CHECK_OUT
                val accent = if (barangKeluar) RedMain else GreenMain
                val iconBackground = if (barangKeluar) RedBg else GreenBg
                val jenis = if (barangKeluar) "Keluar" else "Masuk"
                val satuan = item.satuan.ifBlank { "unit" }
                val tanda = if (barangKeluar) "−" else "+"

                RiwayatCardHeader(
                    nama = item.label,
                    jenis = jenis,
                    waktu = timeLabel(item.timestamp),
                    jumlah = "$tanda${mutasi.jumlah} $satuan",
                    icon = if (barangKeluar) Icons.AutoMirrored.Filled.Logout else Icons.AutoMirrored.Filled.Login,
                    accent = accent,
                    iconBackground = iconBackground
                )
                val kondisi = mutasi.kondisi_barang
                val penanggungJawab = mutasi.penanggungjawab
                RiwayatCardStatusRow(item.syncStatus) {
                    when {
                        kondisi != null -> KondisiBadge(kondisi)
                        penanggungJawab.isNotBlank() -> {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Penanggung jawab", fontSize = 11.sp, color = TextSecondary)
                                Text(penanggungJawab, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Navy)
                            }
                        }
                    }
                }

                if (mutasi.lokasi_penggunaan.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    MetaRow(Icons.Default.Place, "Lokasi", mutasi.lokasi_penggunaan)
                }
                if (kondisi != null && penanggungJawab.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    MetaRow(Icons.Default.Person, "Penanggung jawab", penanggungJawab)
                }
                mutasi.catatan?.takeIf { it.isNotBlank() }?.let { catatan ->
                    Spacer(Modifier.height(6.dp))
                    MetaRow(Icons.Default.Info, "Catatan", catatan)
                }
            }
            is RiwayatItem.Transfer -> {
                val t: TransferProyek = item.data
                // Aksen ikon mengikuti status transfer (bukan navy statis) agar sejalan dgn
                // semantik warna mutasi (masuk hijau / keluar merah).
                val iconBg = when (t.status_transfer) {
                    StatusTransfer.IN_TRANSIT -> AmberBg
                    StatusTransfer.SELESAI -> GreenBg
                    StatusTransfer.DIBATALKAN -> RedBg
                }
                val iconTint = when (t.status_transfer) {
                    StatusTransfer.IN_TRANSIT -> AmberMain
                    StatusTransfer.SELESAI -> GreenMain
                    StatusTransfer.DIBATALKAN -> RedMain
                }
                RiwayatCardHeader(
                    nama = item.label,
                    jenis = "Transfer",
                    waktu = timeLabel(item.timestamp),
                    jumlah = "${t.jumlah} ${item.satuan.ifBlank { "unit" }}",
                    icon = Icons.Default.LocalShipping,
                    accent = iconTint,
                    iconBackground = iconBg,
                    jumlahColor = Navy
                )
                RiwayatCardStatusRow(item.syncStatus) {
                    StatusTransferBadge(t.status_transfer)
                }

                // Rute dipecah jadi dua MetaRow penuh (Dari / Ke) — konsisten dgn Lokasi/PJ mutasi
                if (t.proyek_asal.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    MetaRow(Icons.Default.Home, "Dari", t.proyek_asal)
                }
                if (t.proyek_tujuan.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    MetaRow(Icons.Default.Place, "Ke", t.proyek_tujuan)
                }
            }
        }
    }
}

@Composable
private fun RiwayatCardHeader(
    nama: String,
    jenis: String,
    waktu: String,
    jumlah: String,
    icon: ImageVector,
    accent: Color,
    iconBackground: Color,
    jumlahColor: Color = accent
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(CircleShape).background(iconBackground),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(nama, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Navy)
            Text(
                "$jenis · $waktu",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            jumlah,
            modifier = Modifier.widthIn(max = 108.dp),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = jumlahColor,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun RiwayatCardStatusRow(status: SyncStatus, statusTransaksi: @Composable () -> Unit) {
    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = BorderLight)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) { statusTransaksi() }
        SyncStatusBadge(status = status, modifier = Modifier.widthIn(max = 150.dp), shortLabel = true)
    }
}

@Composable
private fun MetaRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = TextSubtle, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text("$label: ", fontSize = 12.sp, color = TextSubtle)
        Text(value, fontSize = 12.sp, color = Navy, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun KondisiBadge(kondisi: KondisiBarang) {
    val (label, bg, border, fg) = when (kondisi) {
        KondisiBarang.BAIK -> Quad("Baik", GreenBg, GreenBorder, GreenMain)
        KondisiBarang.RUSAK_RINGAN -> Quad("Rusak Ringan", AmberBg, AmberBorder, AmberMain)
        KondisiBarang.RUSAK_BERAT -> Quad("Rusak Berat", RedBg, RedMain, RedMain)
    }
    Row(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(bg)
            .border(1.dp, border, RoundedCornerShape(999.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.size(7.dp).clip(CircleShape).background(fg))
        Spacer(Modifier.width(6.dp))
        Text("Kondisi: $label", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fg)
    }
}

private data class Quad(val label: String, val bg: Color, val border: Color, val fg: Color)

@Composable
private fun StatusTransferBadge(status: StatusTransfer) {
    // Warna, ikon & label mengikuti TransferDetailScreen agar konsisten lintas layar
    val (label, bg, border, fg) = when (status) {
        StatusTransfer.IN_TRANSIT -> Quad("Dalam Perjalanan", AmberBg, AmberBorder, AmberText)
        StatusTransfer.SELESAI -> Quad("Selesai", GreenBg, GreenBorder, GreenMain)
        StatusTransfer.DIBATALKAN -> Quad("Ditolak / Dibatalkan", RedBg, RedBorder, RedMain)
    }
    val icon = when (status) {
        StatusTransfer.IN_TRANSIT -> Icons.Default.HourglassEmpty
        StatusTransfer.SELESAI -> Icons.Default.CheckCircle
        StatusTransfer.DIBATALKAN -> Icons.Default.Info
    }
    Row(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(bg)
            .border(1.dp, border, RoundedCornerShape(999.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fg)
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(999.dp))
            .background(if (selected) Navy else Color.White)
            .border(if (selected) 0.dp else 1.5.dp, if (selected) Color.Transparent else BorderLight, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else TextSubtle)
    }
}

@Composable
private fun FilterChipWithDot(label: String, dotColor: Color, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(999.dp))
            .background(if (selected) Navy else Color.White)
            .border(if (selected) 0.dp else 1.5.dp, if (selected) Color.Transparent else BorderLight, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.size(7.dp).clip(CircleShape).background(if (selected) Color.White else dotColor))
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else TextSubtle)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RiwayatFilterSheet(
    status: SyncStatus?,
    jenis: JenisMutasi?,
    hanyaTransfer: Boolean,
    rentangTanggal: RentangTanggal,
    onRentangTanggal: (RentangTanggal) -> Unit,
    onStatus: (SyncStatus?) -> Unit,
    onJenis: (JenisMutasi?) -> Unit,
    onSemuaJenis: () -> Unit,
    onTransfer: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var batasTanggal by remember { mutableStateOf<BatasTanggal?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Filter Riwayat", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Navy, modifier = Modifier.weight(1f))
                Text(
                    "Reset", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Navy,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onReset).padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.height(18.dp))

            Text("STATUS SINKRON", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = TextSubtle)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(label = "Semua", selected = status == null, onClick = { onStatus(null) })
                FilterChipWithDot(label = "Menunggu", dotColor = AmberMain, selected = status == SyncStatus.PENDING, onClick = { onStatus(SyncStatus.PENDING) })
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChipWithDot(label = "Sedang Sinkron", dotColor = Navy, selected = status == SyncStatus.IN_TRANSIT, onClick = { onStatus(SyncStatus.IN_TRANSIT) })
                FilterChipWithDot(label = "Sinkron", dotColor = GreenMain, selected = status == SyncStatus.SYNCED, onClick = { onStatus(SyncStatus.SYNCED) })
            }
            Spacer(Modifier.height(20.dp))

            Text("JENIS", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = TextSubtle)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(label = "Semua", selected = jenis == null && !hanyaTransfer, onClick = onSemuaJenis)
                FilterChipWithDot(label = "Masuk", dotColor = GreenMain, selected = jenis == JenisMutasi.CHECK_IN, onClick = { onJenis(JenisMutasi.CHECK_IN) })
                FilterChipWithDot(label = "Keluar", dotColor = RedMain, selected = jenis == JenisMutasi.CHECK_OUT, onClick = { onJenis(JenisMutasi.CHECK_OUT) })
                FilterChipWithDot(label = "Transfer", dotColor = Navy, selected = hanyaTransfer, onClick = onTransfer)
            }
            Spacer(Modifier.height(20.dp))

            Text("TANGGAL TRANSAKSI", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = TextSubtle)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { batasTanggal = BatasTanggal.MULAI }
                ) {
                    Text(rentangTanggal.mulai?.format(formatTanggalRiwayat)?.let { "Dari $it" } ?: "Tanggal mulai")
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { batasTanggal = BatasTanggal.AKHIR }
                ) {
                    Text(rentangTanggal.akhir?.format(formatTanggalRiwayat)?.let { "Sampai $it" } ?: "Tanggal akhir")
                }
            }

            Spacer(Modifier.height(24.dp))

            Box(
                modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(Navy)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Text("Tampilkan Hasil", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }

    batasTanggal?.let { batas ->
        val memilihAwal = batas == BatasTanggal.MULAI
        RiwayatDatePicker(
            title = if (memilihAwal) "Tanggal mulai" else "Tanggal akhir",
            selected = if (memilihAwal) rentangTanggal.mulai else rentangTanggal.akhir,
            earliest = if (memilihAwal) null else rentangTanggal.mulai,
            latest = if (memilihAwal) rentangTanggal.akhir else null,
            onDismiss = { batasTanggal = null },
            onSelect = { tanggal ->
                onRentangTanggal(
                    if (memilihAwal) rentangTanggal.copy(mulai = tanggal)
                    else rentangTanggal.copy(akhir = tanggal)
                )
                batasTanggal = null
            }
        )
    }
}

private enum class BatasTanggal { MULAI, AKHIR }

private val formatTanggalRiwayat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale("id"))

private fun RentangTanggal.labelFilterRiwayat(): String = when {
    mulai != null && akhir != null && mulai == akhir -> mulai.format(formatTanggalRiwayat)
    mulai != null && akhir != null -> "${mulai.format(formatTanggalRiwayat)} – ${akhir.format(formatTanggalRiwayat)}"
    mulai != null -> "Dari ${mulai.format(formatTanggalRiwayat)}"
    akhir != null -> "Sampai ${akhir.format(formatTanggalRiwayat)}"
    else -> "Semua tanggal"
}

private fun SyncStatus.labelFilterRiwayat(): String = when (this) {
    SyncStatus.PENDING -> "Menunggu"
    SyncStatus.IN_TRANSIT -> "Sedang Sinkron"
    SyncStatus.SYNCED -> "Sinkron"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RiwayatDatePicker(
    title: String,
    selected: LocalDate?,
    earliest: LocalDate?,
    latest: LocalDate?,
    onDismiss: () -> Unit,
    onSelect: (LocalDate) -> Unit
) {
    val selectableDates = remember(earliest, latest) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val date = Instant.ofEpochMilli(utcTimeMillis).atOffset(ZoneOffset.UTC).toLocalDate()
                return (earliest == null || date >= earliest) && (latest == null || date <= latest)
            }
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = selected?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        initialDisplayedMonthMillis = (selected ?: earliest ?: latest)
            ?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        selectableDates = selectableDates
    )
    val selectedMillis = state.selectedDateMillis
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = selectedMillis != null && selectableDates.isSelectableDate(selectedMillis),
                onClick = {
                    selectedMillis?.let { onSelect(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()) }
                }
            ) { Text("Pilih") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    ) {
        DatePicker(
            state = state,
            title = { Text(title, modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
            showModeToggle = false
        )
    }
}

@Composable
private fun ActiveFilterChip(label: String, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Navy)
            .clickable(onClick = onRemove).padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Default.Close, contentDescription = "Hapus filter $label", tint = Color.White, modifier = Modifier.size(14.dp))
    }
}
