// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.sync.BackupCodec
import app.kilodrop.sync.SyncProblem
import app.kilodrop.sync.SyncStatus
import app.kilodrop.ui.BackupScreen
import app.kilodrop.ui.BackupViewModel
import app.kilodrop.ui.BodyScreen
import app.kilodrop.ui.EntryActivity
import app.kilodrop.ui.EntryForm
import app.kilodrop.ui.KiloTheme
import app.kilodrop.ui.MainActivity
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TALL = "w360dp-h1600dp-xhdpi"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = TALL)
class ScreenBehaviourTest {
    @get:Rule
    val compose = createComposeRule()

    private fun entryForm(date: LocalDate, onSave: (WeightEntry) -> Unit = {}, onDelete: (LocalDate) -> Unit = {}) {
        compose.setContent { KiloTheme { EntryForm(Sample.goal, Sample.entries, date, Sample.today, onSave, onDelete) } }
    }

    @Test
    fun `a weigh-in is saved with its weight, tags and note`() {
        var saved: WeightEntry? = null
        entryForm(Sample.today, onSave = { saved = it })
        compose.onNodeWithContentDescription("Менше на 0.1").performClick()
        compose.onNodeWithText("${Tag.PIZZA.emoji} ", substring = true).performClick()
        compose.onNodeWithTag("note").performTextReplacement("вечеря")
        compose.onNodeWithText("Зберегти").performScrollTo().performClick()
        assertEquals(WeightEntry(Sample.today, 84.5, setOf(Tag.GYM, Tag.WALK, Tag.PIZZA), "вечеря"), saved)
    }

    @Test
    fun `an unreadable weight cannot be saved`() {
        entryForm(Sample.today)
        compose.onNodeWithTag("weight").performTextReplacement("8")
        compose.onNodeWithText("Зберегти").assertIsNotEnabled()
    }

    @Test
    fun `an existing day can be deleted`() {
        var deleted: LocalDate? = null
        val day = Sample.today.minusDays(5)
        entryForm(day, onDelete = { deleted = it })
        compose.onNodeWithText("Видалити запис").performScrollTo().performClick()
        assertEquals(day, deleted)
    }

    @Test
    fun `the body screen shows BMI and switches the widget category`() {
        var show: Boolean? = null
        var edit = false
        compose.setContent {
            KiloTheme { BodyScreen(Sample.setup, 84.6, Sample.today, {}, { edit = true }, { show = it }) }
        }
        compose.onNodeWithText("26.7").assertIsDisplayed()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("178 см", substring = true).performScrollTo().performClick()
        assertEquals(false, show)
        assertEquals(true, edit)
    }

    @Test
    fun `backup buttons do what they say`() {
        val pressed = mutableListOf<String>()
        compose.setContent {
            KiloTheme {
                BackupScreen(
                    SyncStatus(true, null, SyncProblem.NEEDS_LOGIN), false, null, { pressed += "back" },
                    { pressed += "sync" }, { pressed += "off" }, { pressed += "export" }, { pressed += "restore" },
                )
            }
        }
        compose.onNodeWithText("Синхронізувати зараз").performClick()
        compose.onNodeWithText("Вимкнути синхронізацію").performClick()
        compose.onNodeWithText("Зберегти копію у файл").performClick()
        compose.onNodeWithText("Відновити з файлу").performClick()
        assertEquals(listOf("sync", "off", "export", "restore"), pressed)
    }
}

@RunWith(RobolectricTestRunner::class)
class BackupFileTest {
    private val app: KiloDropApp = ApplicationProvider.getApplicationContext()
    private val file = File(app.cacheDir, "backup.json")

    @Before
    fun workManager() = WorkManagerTestInitHelper.initializeTestWorkManager(app)

    private fun BackupViewModel.finish() {
        val deadline = System.currentTimeMillis() + 10_000
        while (busy.value) {
            check(System.currentTimeMillis() < deadline) { "still busy" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.yield()
        }
    }

    @Test
    fun `an exported file restores the history`() {
        runBlocking { app.repository.save(Sample.setup, Sample.entries) }
        val model = BackupViewModel(app)

        model.export(Uri.fromFile(file))
        model.finish()
        assertEquals(R.string.export_done, model.message.value)
        assertEquals(Sample.entries.size, BackupCodec.decode(file.readText()).entries.size)

        runBlocking { app.repository.deleteEntry(Sample.today) }
        model.restore(Uri.fromFile(file))
        model.finish()
        assertEquals(R.string.restore_done, model.message.value)
        // The deletion is newer than the file, so the older copy must not bring the day back.
        assertEquals(Sample.entries.size - 1, runBlocking { app.repository.state.first().entries.size })
    }

    @Test
    fun `a damaged file changes nothing`() {
        runBlocking { app.repository.save(Sample.setup, Sample.entries) }
        file.writeText("{\"app\":\"KiloDrop\",\"version\":99}")
        val model = BackupViewModel(app)
        model.restore(Uri.fromFile(file))
        model.finish()
        assertEquals(R.string.backup_unreadable, model.message.value)
        assertEquals(Sample.state, runBlocking { app.repository.state.first() })
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = TALL)
class ActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()
    private val app: KiloDropApp = ApplicationProvider.getApplicationContext()

    @Before
    fun data() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        runBlocking { app.repository.save(Sample.setup, emptyList()) }
    }

    private fun waitFor(text: String) = compose.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun `the quick weigh-in from the widget saves today and closes`() {
        ActivityScenario.launch(EntryActivity::class.java).use { scenario ->
            waitFor("Вага сьогодні")
            var activity: EntryActivity? = null
            scenario.onActivity { activity = it }
            compose.onNodeWithTag("weight").performTextReplacement("90.4")
            compose.onNodeWithText("Зберегти").performScrollTo().performClick()
            compose.waitUntil(10_000) {
                shadowOf(Looper.getMainLooper()).idle()
                runBlocking { app.repository.state.first().entries.isNotEmpty() }
            }
            assertEquals(90.4, runBlocking { app.repository.state.first().entries.single().weightKg }, 0.0)
            assertEquals(true, activity!!.let { it.isFinishing || it.isDestroyed })
        }
    }

    @Test
    fun `the widget BMI chip opens the body screen`() {
        val intent = Intent(app, MainActivity::class.java).setAction(MainActivity.ACTION_BODY)
        ActivityScenario.launch<MainActivity>(intent).use {
            waitFor("Твоє тіло")
        }
    }
}
