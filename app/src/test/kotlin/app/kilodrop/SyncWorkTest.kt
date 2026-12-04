// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.kilodrop.sync.DriveHttpException
import app.kilodrop.sync.DriveSync
import app.kilodrop.sync.RemoteStore
import app.kilodrop.sync.SyncOutcome
import app.kilodrop.sync.SyncProblem
import app.kilodrop.sync.SyncSettings
import app.kilodrop.sync.backgroundSync
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncWorkTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = SyncSettings(context)

    @Before
    fun workManager() = WorkManagerTestInitHelper.initializeTestWorkManager(context)

    private fun waiting(name: String): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().filterNot { it.state.isFinished }

    @Test
    fun `a burst of edits leaves a single waiting upload`() {
        settings.setEnabled(true)
        repeat(10) { DriveSync.requestSync(context) }
        assertEquals(1, waiting("drive-sync").size)
    }

    @Test
    fun `nothing is scheduled while sync is off`() {
        DriveSync.requestSync(context)
        DriveSync.onAppOpened(context)
        assertEquals(0, waiting("drive-sync").size + waiting("drive-sync-periodic").size)
    }

    @Test
    fun `the periodic sync needs a network and a battery that is not low`() {
        settings.setEnabled(true)
        DriveSync.onAppOpened(context)
        val constraints = waiting("drive-sync-periodic").single().constraints
        assertTrue(constraints.requiresBatteryNotLow())
        assertEquals(NetworkType.CONNECTED, constraints.requiredNetworkType)
    }

    @Test
    fun `turning sync off cancels everything`() {
        settings.setEnabled(true)
        DriveSync.onAppOpened(context)
        DriveSync.cancel(context)
        assertEquals(0, waiting("drive-sync").size + waiting("drive-sync-periodic").size)
    }

    private fun failing(error: Exception) = object : RemoteStore {
        override suspend fun read(): List<String> = throw error
        override suspend fun write(content: String) = Unit
    }

    private fun outcome(remote: RemoteStore) = runBlocking { DriveSync.run(context, "token", remote) }

    @Test
    fun `each kind of failure is reported as what the user can do about it`() {
        assertEquals(SyncOutcome.OFFLINE, outcome(failing(IOException("no network"))))
        assertEquals(SyncOutcome.OFFLINE, outcome(failing(DriveHttpException(503, ""))))
        assertEquals(SyncOutcome.OFFLINE, outcome(failing(DriveHttpException(429, ""))))
        assertEquals(SyncOutcome.FAILED, outcome(failing(DriveHttpException(403, ""))))
        assertEquals(SyncOutcome.FAILED, outcome(failing(IllegalStateException())))
        assertEquals(SyncProblem.FAILED, settings.current.problem)
        assertNull(settings.current.lastSync)
    }

    @Test
    fun `a good sync records its time and a damaged backup is left alone`() {
        var written = 0
        fun remote(content: String?) = object : RemoteStore {
            override suspend fun read() = listOfNotNull(content)
            override suspend fun write(content: String) {
                written++
            }
        }
        assertEquals(SyncOutcome.BAD_BACKUP, outcome(remote("{broken")))
        assertEquals(0, written)
        assertEquals(SyncOutcome.DONE, outcome(remote(null)))
        assertEquals(1, written)
        assertNotNull(settings.current.lastSync)
        assertEquals(SyncProblem.NONE, settings.current.problem)
    }

    private fun background(attempt: Int = 0, outcome: SyncOutcome = SyncOutcome.DONE, authorize: suspend () -> String? = { "token" }) =
        runBlocking { backgroundSync(context, attempt, authorize) { outcome } }

    @Test
    fun `a background run retries what may pass and gives up on what will not`() {
        settings.setEnabled(true)
        assertEquals(Result.success(), background())
        assertEquals(Result.retry(), background(outcome = SyncOutcome.OFFLINE))
        assertEquals(Result.failure(), background(attempt = 5, outcome = SyncOutcome.OFFLINE))
        assertEquals(Result.failure(), background(outcome = SyncOutcome.BAD_BACKUP))
        assertEquals(Result.retry(), background(authorize = { throw IOException("no play services") }))
    }

    @Test
    fun `a background run that needs consent asks for it on screen later`() {
        settings.setEnabled(true)
        assertEquals(Result.success(), background(authorize = { null }))
        assertEquals(SyncProblem.NEEDS_LOGIN, settings.current.problem)
    }

    @Test
    fun `a background run does nothing when sync is off`() {
        assertEquals(Result.success(), background(authorize = { error("must not be asked") }))
    }
}
