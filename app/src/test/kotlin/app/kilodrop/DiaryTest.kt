// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.kilodrop.domain.Diary
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.ui.DiaryScreen
import app.kilodrop.ui.KiloApp
import app.kilodrop.ui.KiloTheme
import app.kilodrop.ui.Screen
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class DiaryRulesTest {
    @Test
    fun `a month grid starts on Monday`() {
        // 1 December 2026 is a Tuesday.
        val grid = Diary.monthGrid(YearMonth.of(2026, 12))
        assertEquals(listOf(null, LocalDate.of(2026, 12, 1)), grid.take(2))
        assertEquals(32, grid.size)
    }

    @Test
    fun `the calendar reaches from the first record to today`() {
        val months = Diary.months(Sample.goal, Sample.entries, Sample.today)
        assertEquals(YearMonth.of(2026, 10)..YearMonth.of(2026, 12), months)
    }

    @Test
    fun `search looks through notes and the names of tags`() {
        val entries = listOf(
            WeightEntry(Sample.today, 84.0, note = "Піца ввечері"),
            WeightEntry(Sample.today.minusDays(1), 84.0, setOf(Tag.GYM)),
            WeightEntry(Sample.today.minusDays(2), 84.0, customTags = setOf("Кава")),
            WeightEntry(Sample.today.minusDays(3), 84.0),
        )
        fun found(query: String) = Diary.search(entries, query) { if (it == Tag.GYM) "Зал" else it.name }.map { it.date }
        assertEquals(listOf(Sample.today), found("піца"))
        assertEquals(listOf(Sample.today.minusDays(1)), found(" зал "))
        assertEquals(listOf(Sample.today.minusDays(2)), found("КАВ"))
        assertEquals(emptyList<LocalDate>(), found("  "))
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xhdpi")
class DiaryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var edited: LocalDate? = null

    private fun open() = compose.setContent {
        KiloTheme { DiaryScreen(Sample.goal, Sample.entries, Sample.today, { edited = it }, {}) }
    }

    @Test
    fun `a day is opened from the calendar and from its card`() {
        open()
        compose.onNodeWithText("Грудень 2026").assertIsDisplayed()
        compose.onNodeWithContentDescription("Наступний місяць").assertIsNotEnabled()
        compose.onNodeWithTag("cell-2026-12-02").performClick()
        assertEquals(LocalDate.of(2026, 12, 2), edited)
        compose.onNodeWithTag("cell-2026-12-05").assertIsNotEnabled()
        compose.onNodeWithText("Гуляв парком майже дві години").performClick()
        assertEquals(LocalDate.of(2026, 12, 2), edited)
    }

    @Test
    fun `earlier months show their own notes`() {
        open()
        compose.onNodeWithContentDescription("Попередній місяць").performClick()
        compose.onNodeWithText("Листопад 2026").assertIsDisplayed()
        compose.onNodeWithText("День народження друга: піца і тортик").assertIsDisplayed()
        compose.onNodeWithContentDescription("Попередній місяць").performClick()
        compose.onNodeWithContentDescription("Попередній місяць").assertIsNotEnabled()
    }

    @Test
    fun `search finds a note from another month`() {
        open()
        compose.onNodeWithTag("search").performTextInput("тортик")
        compose.onNodeWithText("Знайдено днів: 1").assertIsDisplayed()
        compose.onNodeWithText("День народження друга: піца і тортик").assertIsDisplayed()
        compose.onNodeWithTag("cell-2026-12-02").assertDoesNotExist()
        compose.onNodeWithContentDescription("Очистити пошук").performClick()
        compose.onNodeWithTag("cell-2026-12-02").assertIsDisplayed()
    }

    @Test
    fun `the tab opens the diary and a day opens the weigh-in form`() {
        compose.setContent {
            KiloTheme {
                var screen by remember { mutableStateOf(Screen.PROGRESS) }
                KiloApp(Sample.state, Sample.today, NoActions, screen, { screen = it }, backup = {}, settings = {})
            }
        }
        compose.onNodeWithText("Щоденник").performClick()
        compose.onNode(isRoot()).captureRoboImage("build/screenshots/10-diary.png")
        compose.onNodeWithTag("cell-2026-12-02").performClick()
        compose.onNodeWithText("Вага за день").assertIsDisplayed()
    }
}
