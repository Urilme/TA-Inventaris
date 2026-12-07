package com.ta.konstruksi.presentation.navigation

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ta.konstruksi.presentation.ui.auth.LoginScreen
import com.ta.konstruksi.presentation.ui.component.AppLoading
import com.ta.konstruksi.presentation.ui.theme.AppBackground
import com.ta.konstruksi.presentation.viewmodel.AuthViewModel
import com.ta.konstruksi.presentation.ui.dashboard.DashboardScreen
import com.ta.konstruksi.presentation.ui.katalog.DetailBarangScreen
import com.ta.konstruksi.presentation.ui.katalog.KatalogScreen
import com.ta.konstruksi.presentation.ui.katalog.TambahKatalogScreen
import com.ta.konstruksi.presentation.ui.mutasi.MutasiScreen
import com.ta.konstruksi.presentation.ui.profile.ProfileScreen
import com.ta.konstruksi.presentation.ui.riwayat.RiwayatScreen
import com.ta.konstruksi.presentation.ui.transfer.TransferDetailScreen
import com.ta.konstruksi.presentation.ui.transfer.TransferMasukScreen
import com.ta.konstruksi.presentation.ui.transfer.TransferScreen

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Dashboard : Screen("dashboard")
    object Katalog : Screen("katalog")
    object TambahKatalog : Screen("tambah_katalog")
    object DetailBarang : Screen("detail_barang/{skuId}") {
        fun createRoute(skuId: String) = "detail_barang/$skuId"
    }
    object Mutasi : Screen("mutasi?jenis={jenis}") {
        const val ARG_JENIS = "jenis"
        /** Buka form Mutasi; [jenis] mem-preset toggle Masuk/Keluar (null = default Masuk). */
        fun createRoute(jenis: com.ta.konstruksi.util.JenisMutasi? = null) =
            if (jenis == null) "mutasi" else "mutasi?jenis=${jenis.name}"
    }
    object Transfer : Screen("transfer")
    object TransferMasuk : Screen("transfer_masuk")
    object TransferDetail : Screen("transfer_detail/{transferId}") {
        fun createRoute(transferId: String) = "transfer_detail/$transferId"
    }
    object Riwayat : Screen("riwayat")
    object Profil : Screen("profil")
}

@Composable
fun AppNavigation(
    authViewModel: AuthViewModel = hiltViewModel(),
    openTransferMasuk: Boolean = false,
    onOpenTransferMasukConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val isOnline = rememberIsOnline()

    // Cek sesi tersimpan sebelum menentukan layar awal (dukungan luring: lewati Login bila sudah masuk)
    val startupLoggedIn by authViewModel.startupLoggedIn.collectAsStateWithLifecycle()
    if (startupLoggedIn == null) {
        Box(modifier = Modifier.fillMaxSize().background(AppBackground), contentAlignment = Alignment.Center) {
            AppLoading()
        }
        return
    }
    val startDestination = if (startupLoggedIn == true) Screen.Dashboard.route else Screen.Login.route

    // Notifikasi "aset masuk" diketuk → buka Transfer Masuk (hanya bila sudah masuk). Konsumsi
    // sinyal setelah navigasi agar tidak berulang saat rekomposisi.
    LaunchedEffect(openTransferMasuk, startupLoggedIn) {
        if (openTransferMasuk && startupLoggedIn == true) {
            navController.navigate(Screen.TransferMasuk.route) { launchSingleTop = true }
            onOpenTransferMasukConsumed()
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.background(AppBackground),
        enterTransition = { pageEnter(back = false) },
        exitTransition = { pageExit(back = false) },
        popEnterTransition = { pageEnter(back = true) },
        popExitTransition = { pageExit(back = true) }
    ) {

        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                },
                isOnline = isOnline
            )
        }

        composable(Screen.Dashboard.route) {
            DashboardScreen(navController = navController, isOnline = isOnline)
        }

        composable(Screen.Katalog.route) {
            KatalogScreen(navController = navController, isOnline = isOnline)
        }

        composable(Screen.TambahKatalog.route) {
            TambahKatalogScreen(
                onBack = { navController.popBackStack() },
                isOnline = isOnline
            )
        }

        composable(
            route = Screen.DetailBarang.route,
            arguments = listOf(navArgument("skuId") { type = NavType.StringType })
        ) { backStackEntry ->
            val skuId = backStackEntry.arguments?.getString("skuId") ?: ""
            DetailBarangScreen(
                skuId = skuId,
                onBack = { navController.popBackStack() },
                isOnline = isOnline
            )
        }

        composable(
            route = Screen.Mutasi.route,
            arguments = listOf(navArgument(Screen.Mutasi.ARG_JENIS) {
                type = NavType.StringType
                defaultValue = com.ta.konstruksi.util.JenisMutasi.CHECK_IN.name
            })
        ) { backStackEntry ->
            val jenisArg = backStackEntry.arguments?.getString(Screen.Mutasi.ARG_JENIS)
            val initialJenis = runCatching {
                com.ta.konstruksi.util.JenisMutasi.valueOf(jenisArg ?: "")
            }.getOrDefault(com.ta.konstruksi.util.JenisMutasi.CHECK_IN)
            MutasiScreen(
                onBack = { navController.popBackStack() },
                isOnline = isOnline,
                initialJenis = initialJenis
            )
        }

        composable(Screen.Transfer.route) {
            TransferScreen(
                onBack = { navController.popBackStack() },
                navController = navController,
                isOnline = isOnline
            )
        }

        composable(Screen.TransferMasuk.route) {
            TransferMasukScreen(navController = navController, isOnline = isOnline)
        }

        composable(
            route = Screen.TransferDetail.route,
            arguments = listOf(navArgument("transferId") { type = NavType.StringType })
        ) { backStackEntry ->
            val transferId = backStackEntry.arguments?.getString("transferId") ?: ""
            TransferDetailScreen(
                idTransfer = transferId,
                onBack = { navController.popBackStack() },
                isOnline = isOnline
            )
        }

        composable(Screen.Riwayat.route) {
            RiwayatScreen(navController = navController, isOnline = isOnline)
        }

        composable(Screen.Profil.route) {
            ProfileScreen(
                onBack = { navController.popBackStack() },
                onLoggedOut = {
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0)
                    }
                }
            )
        }
    }
}

private val bottomTabRoutes = setOf(
    Screen.Dashboard.route,
    Screen.Katalog.route,
    Screen.Transfer.route,
    Screen.Riwayat.route
)

private const val FADE_DURATION_MS = 120
private const val PAGE_DURATION_MS = 220

private fun AnimatedContentTransitionScope<NavBackStackEntry>.useFadeOnly(): Boolean {
    val from = initialState.destination.route
    val to = targetState.destination.route
    return from == Screen.Login.route || to == Screen.Login.route ||
        (from in bottomTabRoutes && to in bottomTabRoutes)
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.pageEnter(back: Boolean): EnterTransition {
    if (useFadeOnly()) return fadeIn(tween(FADE_DURATION_MS))

    return fadeIn(tween(PAGE_DURATION_MS)) +
        slideInHorizontally(tween(PAGE_DURATION_MS)) { width ->
            if (back) -width / 9 else width / 6
        }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.pageExit(back: Boolean): ExitTransition {
    if (useFadeOnly()) return fadeOut(tween(FADE_DURATION_MS))

    return fadeOut(tween(PAGE_DURATION_MS)) +
        slideOutHorizontally(tween(PAGE_DURATION_MS)) { width ->
            if (back) width / 6 else -width / 9
        }
}

/**
 * Memantau konektivitas jaringan secara reaktif lewat ConnectivityManager.
 * Mengembalikan true hanya jika ada jaringan dengan internet yang tervalidasi.
 */
@Composable
private fun rememberIsOnline(): Boolean {
    val context = LocalContext.current
    val connectivityManager = remember {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    fun currentlyOnline(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    var isOnline by remember { mutableStateOf(currentlyOnline()) }

    DisposableEffect(connectivityManager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { isOnline = currentlyOnline() }
            override fun onLost(network: Network) { isOnline = currentlyOnline() }
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                isOnline = currentlyOnline()
            }
        }
        connectivityManager.registerDefaultNetworkCallback(callback)
        onDispose { connectivityManager.unregisterNetworkCallback(callback) }
    }

    return isOnline
}
