package com.ta.konstruksi

import com.ta.konstruksi.data.local.KatalogPushRaceTest
import com.ta.konstruksi.data.local.MutasiConcurrencyTest
import com.ta.konstruksi.data.local.PullDuringFormTest
import com.ta.konstruksi.data.local.TransferConfirmAtomicTest
import com.ta.konstruksi.data.local.TransferMutasiConcurrencyTest
import org.junit.runner.RunWith
import org.junit.runners.Suite

/**
 * Kelompok Concurrency Testing di emulator — CT-02, CT-06, CT-07, CT-08, CT-10.
 * Jalankan kelas ini (atau run config `CT_Emulator`) agar seluruh hasilnya tampil
 * dalam satu panel Test Results untuk satu screenshot.
 */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    MutasiConcurrencyTest::class,          // CT-02
    KatalogPushRaceTest::class,            // CT-06
    TransferMutasiConcurrencyTest::class,  // CT-07
    PullDuringFormTest::class,             // CT-08
    TransferConfirmAtomicTest::class       // CT-10
)
class KelompokConcurrencySuite
