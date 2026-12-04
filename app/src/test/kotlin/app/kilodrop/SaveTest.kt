// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.content.Context
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.kilodrop.data.KiloDatabase
import app.kilodrop.data.WeightRepository
import app.kilodrop.domain.WeightEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SaveTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder<KiloDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
    private var refreshes = 0
    private var uploads = 0
    private val repository = WeightRepository(db.dao(), onDataChanged = { refreshes++ }, onLocalEdit = { uploads++ })

    @After
    fun close() = db.close()

    @Test
    fun `many days with a new setup cause one refresh and one upload`() = runBlocking {
        repository.save(Sample.setup, Sample.entries)
        assertEquals(1, refreshes)
        assertEquals(1, uploads)
        assertEquals(Sample.state, repository.state.first())
    }

    @Test
    fun `a failed save stores nothing at all`() = runBlocking {
        db.useWriterConnection { connection ->
            connection.usePrepared(
                "CREATE TRIGGER refuse BEFORE INSERT ON entries WHEN NEW.weightKg = 66.6 " +
                    "BEGIN SELECT RAISE(ABORT, 'refused'); END",
            ) { it.step() }
        }
        val days = listOf(WeightEntry(Sample.start.plusDays(1), 91.0), WeightEntry(Sample.start.plusDays(2), 66.6))

        val failure = runCatching { repository.save(Sample.setup, days) }

        assertTrue(failure.isFailure)
        val state = repository.state.first()
        assertEquals(null, state.setup)
        assertEquals(emptyList<WeightEntry>(), state.entries)
        assertEquals(0, refreshes + uploads)
    }
}
