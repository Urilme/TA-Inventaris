package com.ta.konstruksi

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * BB-098 (Black-Box): aplikasi dibuka kembali dari latar belakang → sinkronisasi terpicu.
 *
 * MainActivity.onStart() memanggil SyncScheduler.requestSync(), yang meng-enqueue unique work
 * "auto_sync_on_write" dengan ExistingWorkPolicy.REPLACE — tiap pemicu menghasilkan WorkInfo ber-id
 * BARU. Test mensimulasikan latar belakang → latar depan lewat perpindahan lifecycle ActivityScenario
 * dan membuktikan munculnya id WorkInfo baru untuk unique work tersebut.
 *
 * Catatan: berjalan dengan Application ASLI (KonstruksiApp + Hilt) memakai runner default
 * (AndroidJUnitRunner), sehingga WorkManager.getInstance(context) adalah instance asli aplikasi
 * (BUKAN WorkManagerTestInitHelper — WorkManager sudah diinisialisasi aplikasi).
 *
 * Catatan izin: spesifikasi meminta GrantPermissionRule untuk POST_NOTIFICATIONS, tetapi
 * androidx.test:rules TIDAK ada di classpath proyek dan dependency baru dilarang. Maka izin
 * di-*grant* lewat UiAutomation.grantRuntimePermission (tanpa dependency tambahan) — efek sama:
 * dialog izin tidak muncul sehingga tidak mengganggu transisi lifecycle.
 *
 * Catatan API: snapshot WorkInfo dibaca via getWorkInfosForUniqueWorkFlow(...).first() (Flow, sama
 * seperti dipakai SyncScheduler.observeSyncing) — bukan ListenableFuture.get(), karena tipe Guava
 * ListenableFuture tidak tersedia di classpath kompilasi androidTest.
 */
@RunWith(AndroidJUnit4::class)
class AppForegroundSyncTriggerTest {

    private val uniqueWorkName = "auto_sync_on_write"   // sama dengan SyncScheduler.UNIQUE_SYNC_WORK
    private val allowedStates = setOf(
        WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.SUCCEEDED
    )

    private fun currentInfos(wm: WorkManager): List<WorkInfo> =
        runBlocking { wm.getWorkInfosForUniqueWorkFlow(uniqueWorkName).first() }

    private fun workIds(wm: WorkManager): Set<UUID> = currentInfos(wm).map { it.id }.toSet()

    @Test
    fun kembaliKeLatarDepanMemicuSinkronisasi() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Pra-grant POST_NOTIFICATIONS (API 33+) agar dialog izin tak mengganggu lifecycle.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }

        val wm = WorkManager.getInstance(context)

        // 2. Luncurkan MainActivity (blok sampai RESUMED). onStart pertama sudah memicu requestSync.
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            scenario.moveToState(Lifecycle.State.RESUMED)

            // 3. Himpunan id WorkInfo SEBELUM siklus latar belakang → latar depan.
            val before = workIds(wm)

            // 4. Simulasikan masuk latar belakang (onStop).
            scenario.moveToState(Lifecycle.State.CREATED)
            // 5. Simulasikan dibuka kembali (onStart → requestSync meng-enqueue id baru via REPLACE).
            scenario.moveToState(Lifecycle.State.RESUMED)

            // 6. Polling singkat (maks ±5 detik): minimal satu id BARU dengan state ENQUEUED/RUNNING/SUCCEEDED.
            var adaIdBaru = false
            val deadline = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < deadline) {
                if (currentInfos(wm).any { it.id !in before && it.state in allowedStates }) {
                    adaIdBaru = true
                    break
                }
                Thread.sleep(150)
            }

            assertTrue(
                "Kembali ke latar depan harus memicu sinkronisasi baru (WorkInfo id baru untuk " +
                    "'$uniqueWorkName' berstatus ENQUEUED/RUNNING/SUCCEEDED).",
                adaIdBaru
            )
        } finally {
            // 7. Tutup scenario.
            scenario.close()
        }
    }
}
