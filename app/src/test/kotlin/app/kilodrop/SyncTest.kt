// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.kilodrop.data.KiloDatabase
import app.kilodrop.data.WeightRepository
import app.kilodrop.domain.ProgressCalculator
import app.kilodrop.domain.WeightEntry
import app.kilodrop.sync.BackupCodec
import app.kilodrop.sync.BackupFormatException
import app.kilodrop.sync.DriveHttpException
import app.kilodrop.sync.DriveStore
import app.kilodrop.sync.EntryRecord
import app.kilodrop.sync.RemoteStore
import app.kilodrop.sync.Snapshot
import app.kilodrop.sync.SyncEngine
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databases = mutableListOf<KiloDatabase>()
    private var now = 1_000L
    private val day = Sample.today

    private fun repository(): WeightRepository {
        val db = Room.inMemoryDatabaseBuilder<KiloDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
        databases += db
        return WeightRepository(db.dao(), clock = { now++ })
    }

    private class MemoryStore(var content: String? = null) : RemoteStore {
        var writes = 0
        override suspend fun read() = listOfNotNull(content)
        override suspend fun write(content: String) {
            this.content = content
            writes++
        }
    }

    @After
    fun close() = databases.forEach { it.close() }

    @Test
    fun `saved data is read back`() = runBlocking {
        val repo = repository()
        repo.saveSetup(Sample.setup)
        Sample.entries.forEach { repo.saveEntry(it) }
        assertEquals(Sample.state, repo.state.first())
    }

    @Test
    fun `start weight and the weigh-in of the start day stay equal`() = runBlocking {
        val repo = repository()
        repo.saveSetup(Sample.setup)
        repo.saveEntry(WeightEntry(Sample.start, 93.5, note = "перший день"))
        assertEquals(93.5, repo.state.first().setup!!.goal.startWeightKg, 0.0)
        repo.saveSetup(Sample.setup.copy(goal = Sample.goal.copy(startWeightKg = 94.0)))
        val entry = repo.state.first().entries.single()
        assertEquals(94.0, entry.weightKg, 0.0)
        assertEquals("перший день", entry.note)
    }

    @Test
    fun `moving the start further back keeps the previous start weight`() = runBlocking {
        val repo = repository()
        repo.saveSetup(Sample.setup)
        val earlier = Sample.goal.copy(startDate = Sample.start.minusDays(30), startWeightKg = 96.0)
        repo.saveSetup(Sample.setup.copy(goal = earlier))
        val state = repo.state.first()
        assertEquals(
            listOf(96.0, 92.0),
            ProgressCalculator.series(state.setup!!.goal, state.entries).map { it.weightKg },
        )
    }

    @Test
    fun `backup survives a round trip`() = runBlocking {
        val repo = repository()
        repo.saveSetup(Sample.setup)
        repo.saveEntry(Sample.entries.last())
        repo.saveEntry(Sample.entries.first())
        repo.deleteEntry(Sample.entries.first().date)
        val snapshot = repo.snapshot()
        assertEquals(snapshot, BackupCodec.decode(BackupCodec.encode(snapshot)))
        val other = repository()
        other.merge(snapshot)
        assertEquals(repo.state.first(), other.state.first())
    }

    @Test
    fun `unreadable backups are rejected`() {
        listOf("", "nonsense", "{}", """{"app":"KiloDrop","version":99,"entries":[]}""",
            """{"app":"KiloDrop","version":1,"entries":[{"date":"2026-12-04","updatedAt":1,"weightKg":5000}]}""",
        ).forEach { assertThrows(it, BackupFormatException::class.java) { BackupCodec.decode(it) } }
    }

    @Test
    fun `merge keeps the latest change of every day`() {
        val old = Snapshot(null, listOf(EntryRecord(day, WeightEntry(day, 90.0), 1), EntryRecord(day.minusDays(1), WeightEntry(day.minusDays(1), 91.0), 5)))
        val new = Snapshot(null, listOf(EntryRecord(day, WeightEntry(day, 89.0), 2), EntryRecord(day.minusDays(1), null, 4)))
        val merged = old.merge(new)
        assertEquals(merged, new.merge(old))
        assertEquals(listOf(91.0, 89.0), merged.entries.map { it.entry!!.weightKg })
    }

    @Test
    fun `two phones converge, including deletions`() = runBlocking {
        val store = MemoryStore()
        val first = repository()
        first.saveSetup(Sample.setup)
        first.saveEntry(WeightEntry(day.minusDays(1), 85.0))
        SyncEngine.sync(first, store)

        val second = repository()
        SyncEngine.sync(second, store)
        assertEquals(first.state.first(), second.state.first())

        second.saveEntry(WeightEntry(day, 84.6, note = "з другого телефону"))
        second.deleteEntry(day.minusDays(1))
        SyncEngine.sync(second, store)
        SyncEngine.sync(first, store)
        assertEquals(listOf(day), first.state.first().entries.map { it.date })

        val writes = store.writes
        SyncEngine.sync(first, store)
        assertEquals("nothing changed, nothing uploaded", writes, store.writes)
    }

    @Test
    fun `restoring an older copy never overwrites a newer edit`() = runBlocking {
        val repo = repository()
        repo.saveEntry(WeightEntry(day, 85.0))
        val backup = repo.snapshot()
        repo.saveEntry(WeightEntry(day, 84.0))
        repo.merge(backup)
        assertEquals(84.0, repo.state.first().entries.single().weightKg, 0.0)
    }

    @Test
    fun `an edit stays newest even when the clock goes back`() = runBlocking {
        val repo = repository()
        now = 5_000
        repo.saveEntry(WeightEntry(day, 85.0))
        val backup = repo.snapshot()
        now = 10
        repo.saveEntry(WeightEntry(day, 84.0))
        repo.merge(backup)
        assertEquals(84.0, repo.state.first().entries.single().weightKg, 0.0)
    }

    @Test
    fun `a damaged remote file is left untouched`() = runBlocking {
        val store = MemoryStore("{broken")
        val repo = repository()
        repo.saveSetup(Sample.setup)
        assertThrows(BackupFormatException::class.java) { runBlocking { SyncEngine.sync(repo, store) } }
        assertEquals("{broken", store.content)
        assertEquals(0, store.writes)
    }

    @Test
    fun `drive requests stay inside the app data folder`() = runBlocking {
        var content: String? = null
        val log = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().decodeToString()
            val path = exchange.requestURI.toString()
            val override = exchange.requestHeaders.getFirst("X-HTTP-Method-Override")
            log += "${override ?: exchange.requestMethod} ${exchange.requestURI.path}"
            assertEquals("Bearer token", exchange.requestHeaders.getFirst("Authorization"))
            val answer = when {
                path.startsWith("/drive/v3/files?") -> {
                    assertTrue(path.contains("spaces=appDataFolder"))
                    if (content == null) """{"files":[]}""" else """{"files":[{"id":"f1"}]}"""
                }
                path.startsWith("/drive/v3/files/f1") -> content!!
                path.contains("uploadType=multipart") -> {
                    assertTrue(body.contains("\"parents\":[\"appDataFolder\"]"))
                    content = "first"
                    """{"id":"f1"}"""
                }
                else -> {
                    content = body
                    "{}"
                }
            }.toByteArray()
            exchange.sendResponseHeaders(200, answer.size.toLong())
            exchange.responseBody.use { it.write(answer) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            val store = DriveStore("token", url)
            assertEquals(emptyList<String>(), store.read())
            store.write("first")
            store.write("second")
            assertEquals(listOf("second"), DriveStore("token", url).read())
            assertEquals(
                listOf("GET /drive/v3/files", "POST /upload/drive/v3/files", "PATCH /upload/drive/v3/files/f1", "GET /drive/v3/files", "GET /drive/v3/files/f1"),
                log,
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `drive errors carry the status code`() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { it.sendResponseHeaders(401, -1); it.close() }
        server.start()
        try {
            val error = assertThrows(DriveHttpException::class.java) {
                runBlocking { DriveStore("old", "http://127.0.0.1:${server.address.port}").read() }
            }
            assertEquals(401, error.code)
        } finally {
            server.stop(0)
        }
    }
}
