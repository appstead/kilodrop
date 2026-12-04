// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.kilodrop.data.KiloDatabase
import app.kilodrop.data.WeightRepository
import app.kilodrop.domain.AppState
import app.kilodrop.domain.Goal
import app.kilodrop.domain.ProgressCalculator
import app.kilodrop.domain.Setup
import app.kilodrop.domain.WeightEntry
import app.kilodrop.ui.KiloActions
import app.kilodrop.ui.KiloApp
import app.kilodrop.ui.KiloTheme
import app.kilodrop.ui.Screen
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole path a user takes after setting up "from today" and then remembering an earlier start. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xhdpi")
class PastStartTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `move the start into the past and fill the days from the main screen`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder<KiloDatabase>(context).setDriver(AndroidSQLiteDriver()).build()
        val repository = WeightRepository(db.dao())
        val today = Sample.today
        runBlocking { repository.saveSetup(Setup(Sample.profile, Goal(today, 85.0, 78.0))) }
        val actions = object : KiloActions {
            override fun saveSetup(setup: Setup, todayWeight: WeightEntry?) = runBlocking { repository.saveSetup(setup) }
            override fun saveEntry(entry: WeightEntry) = runBlocking { repository.saveEntry(entry) }
            override fun deleteEntry(date: LocalDate) = runBlocking { repository.deleteEntry(date) }
            override fun saveHistory(setup: Setup?, entries: List<WeightEntry>) = runBlocking { repository.save(setup, entries) }
        }
        compose.setContent {
            KiloTheme {
                val state: AppState? by repository.state.collectAsState(null)
                var screen by remember { mutableStateOf(Screen.PROGRESS) }
                KiloApp(state, today, actions, screen, { screen = it }, backup = {}, settings = {})
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Дата старту й минулі дні", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Дата старту й минулі дні", substring = true).performClick()

        compose.onNodeWithText("Дата старту (натисни, щоб змінити)").performClick()
        compose.onNodeWithText("December 1, 2026", substring = true).performClick()
        compose.onNodeWithText("Гаразд").performClick()

        compose.onNodeWithText("Впиши вагу на 1 грудня 2026", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("day-2026-12-02").performTextReplacement("86.4")
        compose.onNodeWithText("Зберегти (змін: 1)").assertIsNotEnabled()
        compose.onNodeWithTag("day-2026-12-01").performTextReplacement("87")
        compose.onNodeWithText("Зберегти (змін: 2)").assertIsEnabled().performClick()

        compose.waitUntil(5_000) { runBlocking { repository.state.first().setup!!.goal.startDate } == today.minusDays(3) }
        compose.waitUntil(5_000) { runBlocking { repository.state.first().entries.size } == 2 }
        val state = runBlocking { repository.state.first() }
        // The weight entered "today" at setup stays as today's weigh-in.
        assertEquals(
            listOf(87.0, 86.4, 85.0),
            ProgressCalculator.series(state.setup!!.goal, state.entries).map { it.weightKg },
        )
        compose.onNodeWithText("Старт: 1 грудня 2026 · 87.0 кг", substring = true).assertIsDisplayed()
        db.close()
    }
}
