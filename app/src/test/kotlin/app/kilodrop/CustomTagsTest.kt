// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.kilodrop.data.KiloDatabase
import app.kilodrop.data.WeightRepository
import app.kilodrop.domain.CustomTags
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.sync.BackupCodec
import app.kilodrop.sync.EntryRecord
import app.kilodrop.sync.Snapshot
import app.kilodrop.ui.EntryForm
import app.kilodrop.ui.KiloTheme
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class CustomTagRulesTest {
    @Test
    fun `a tag is one short trimmed line`() {
        assertEquals("Пізня вечеря", CustomTags.clean("  Пізня \n  вечеря "))
        assertEquals(null, CustomTags.clean("   "))
        assertEquals("а".repeat(24), CustomTags.clean("а".repeat(40)))
        assertEquals("a".repeat(23), CustomTags.clean("a".repeat(23) + "🥗"))
    }

    @Test
    fun `typing an existing tag in another case reuses it`() {
        assertEquals("Кава", CustomTags.resolve("кава", listOf("Кава")))
        assertEquals("Чай", CustomTags.resolve("Чай", listOf("Кава")))
    }

    @Test
    fun `known tags are those in use, the most used first`() {
        val entries = listOf(
            WeightEntry(Sample.start, 90.0, customTags = setOf("Чай")),
            WeightEntry(Sample.start.plusDays(1), 90.0, customTags = setOf("Кава", "Чай")),
        )
        assertEquals(listOf("Чай", "Кава"), CustomTags.known(entries))
    }
}

@RunWith(RobolectricTestRunner::class)
class CustomTagBackupTest {
    @Test
    fun `own tags survive a backup`() {
        val entry = WeightEntry(Sample.today, 84.6, setOf(Tag.GYM), "н", setOf("Кава", "🥗 Салат"))
        val snapshot = Snapshot(null, listOf(EntryRecord(Sample.today, entry, 5)))
        val text = BackupCodec.encode(snapshot)
        assertEquals(2, JSONObject(text).getInt("version"))
        assertEquals(snapshot, BackupCodec.decode(text))
    }

    @Test
    fun `a backup of the first format is still read`() {
        val old = """{"app":"KiloDrop","version":1,"entries":
            [{"date":"2026-12-04","updatedAt":5,"weightKg":84.6,"tags":["GYM"],"note":"н"}]}"""
        val entry = BackupCodec.decode(old).entries.single().entry
        assertEquals(WeightEntry(Sample.today, 84.6, setOf(Tag.GYM), "н"), entry)
    }
}

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Builds the database exactly as version 1 shipped it, from the exported schema. */
    private fun createVersion1() {
        val schema = JSONObject(File("schemas/app.kilodrop.data.KiloDatabase/1.json").readText()).getJSONObject("database")
        val file = context.getDatabasePath("kilodrop.db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                db.execSQL(table.getString("createSql").replace("${'$'}{TABLE_NAME}", table.getString("tableName")))
            }
            val setupQueries = schema.getJSONArray("setupQueries")
            for (i in 0 until setupQueries.length()) db.execSQL(setupQueries.getString(i))
            db.execSQL(
                "INSERT INTO entries (epochDay, weightKg, tags, note, updatedAt, deleted) VALUES (?, 84.6, 'GYM', 'зал', 7, 0)",
                arrayOf(Sample.today.toEpochDay()),
            )
            db.execSQL(
                "INSERT INTO setup VALUES (0, 'MALE', ?, 178, 1, ?, 92.0, 78.0, NULL, 3)",
                arrayOf(Sample.profile.birthDate.toEpochDay(), Sample.start.toEpochDay()),
            )
            db.version = 1
        }
    }

    @Test
    fun `an update from version 1 keeps every day and the goal`() = runBlocking {
        createVersion1()
        val db = KiloDatabase.create(context)
        try {
            val repository = WeightRepository(db.dao())
            val state = repository.state.first()
            assertEquals(listOf(WeightEntry(Sample.today, 84.6, setOf(Tag.GYM), "зал")), state.entries)
            assertEquals(92.0, state.setup!!.goal.startWeightKg, 0.0)

            repository.saveEntry(state.entries.single().copy(customTags = setOf("Кава")))
            assertEquals(setOf("Кава"), repository.state.first().entries.single().customTags)
        } finally {
            db.close()
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h1200dp-night-xhdpi")
class CustomTagFormTest {
    @get:Rule
    val compose = createComposeRule()

    private var saved: WeightEntry? = null
    private val earlier = WeightEntry(Sample.today.minusDays(1), 84.9, customTags = setOf("Кава"))

    private fun open() = compose.setContent {
        KiloTheme { EntryForm(Sample.goal, listOf(earlier), Sample.today, Sample.today, { saved = it }, {}) }
    }

    @Test
    fun `a used tag is offered again and a new one can be made`() {
        open()
        compose.onNodeWithText("Кава").assertIsDisplayed().performClick()
        compose.onNodeWithText("+ свій тег").performClick()
        compose.onNodeWithTag("new-tag").performTextInput(" Пізня вечеря ")
        compose.onNodeWithText("Додати").performClick()
        compose.onNodeWithText("Пізня вечеря").assertIsDisplayed()
        compose.onNodeWithText("Зберегти").performScrollTo().performClick()
        assertEquals(setOf("Кава", "Пізня вечеря"), saved!!.customTags)
    }

    @Test
    fun `the field for a new tag is ready for typing at once`() {
        open()
        compose.onNodeWithText("+ свій тег").performClick()
        compose.onNodeWithTag("new-tag").assertIsFocused()
    }

    @Test
    fun `saving keeps a tag that was typed but not confirmed`() {
        open()
        compose.onNodeWithText("+ свій тег").performClick()
        compose.onNodeWithTag("new-tag").performTextInput("кава")
        compose.onNodeWithText("Зберегти").performScrollTo().performClick()
        assertEquals(setOf("Кава"), saved!!.customTags)
    }
}
