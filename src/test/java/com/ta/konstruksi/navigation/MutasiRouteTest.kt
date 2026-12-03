package com.ta.konstruksi.navigation

import com.google.common.truth.Truth.assertThat
import com.ta.konstruksi.presentation.navigation.Screen
import com.ta.konstruksi.util.JenisMutasi
import org.junit.Test
import org.junit.experimental.categories.Category
import com.ta.konstruksi.kelompok.KelompokMutasi

/**
 * BB-084: tombol "Catat Cepat" di Dashboard membuka form Mutasi dengan jenis mutasi SUDAH terpilih.
 * Mekanismenya: DashboardScreen menavigasi ke Screen.Mutasi.createRoute(jenis); AppNavigation
 * mem-parse argumen itu kembali ke initialJenis (JenisMutasi.valueOf) yang dipakai MutasiScreen
 * sebagai keadaan awal toggle. Diuji murni pada logika rute (JVM).
 */
class MutasiRouteTest {

    @Test
    @Category(KelompokMutasi::class)
    fun `Catat Cepat menyandikan jenis mutasi pada rute dan dapat diurai kembali`() {
        // Dashboard → rute membawa jenis terpilih
        assertThat(Screen.Mutasi.createRoute(JenisMutasi.CHECK_OUT)).isEqualTo("mutasi?jenis=CHECK_OUT")
        assertThat(Screen.Mutasi.createRoute(JenisMutasi.CHECK_IN)).isEqualTo("mutasi?jenis=CHECK_IN")
        // Tanpa jenis → rute default (MutasiScreen memakai default CHECK_IN)
        assertThat(Screen.Mutasi.createRoute(null)).isEqualTo("mutasi")

        // AppNavigation mengurai argumen kembali ke JenisMutasi untuk initialJenis
        assertThat(JenisMutasi.valueOf("CHECK_OUT")).isEqualTo(JenisMutasi.CHECK_OUT)
        assertThat(JenisMutasi.valueOf("CHECK_IN")).isEqualTo(JenisMutasi.CHECK_IN)
    }
}
