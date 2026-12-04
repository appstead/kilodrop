// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.kilodrop.domain.AppState
import app.kilodrop.domain.DayTag
import app.kilodrop.domain.Goal
import app.kilodrop.domain.InsightsCalculator
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.ui.KiloApp
import app.kilodrop.ui.KiloTheme
import app.kilodrop.ui.Screen
import app.kilodrop.ui.SettingsRoute
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val start = Sample.today.minusDays(30)
private val goal = Goal(start, 90.0, 78.0)

/** One weigh-in a day; [special] days change the weight by their own amount and carry tags. */
private fun history(special: Map<Int, Pair<Double, WeightEntry.() -> WeightEntry>>): List<WeightEntry> {
    var tenths = 900
    return (1..30).map { day ->
        val plain: Pair<Double, WeightEntry.() -> WeightEntry> = -0.1 to { this }
        val (change, decorate) = special[day] ?: plain
        tenths += Math.round(change * 10).toInt()
        WeightEntry(start.plusDays(day.toLong()), tenths / 10.0).decorate()
    }
}

private fun tagged(change: Double, vararg tags: Tag): Pair<Double, WeightEntry.() -> WeightEntry> =
    change to { copy(tags = tags.toSet()) }

private fun own(change: Double, name: String): Pair<Double, WeightEntry.() -> WeightEntry> =
    change to { copy(customTags = setOf(name)) }

private val invented = history(
    mapOf(
        3 to tagged(0.7, Tag.PARTY), 10 to tagged(0.5, Tag.PARTY), 17 to tagged(0.6, Tag.PARTY),
        5 to tagged(0.4, Tag.PIZZA), 12 to tagged(0.6, Tag.PIZZA), 19 to tagged(0.5, Tag.PIZZA),
        6 to tagged(-0.4, Tag.GYM), 13 to tagged(-0.3, Tag.GYM), 20 to tagged(-0.4, Tag.GYM), 24 to tagged(-0.3, Tag.GYM),
        8 to own(0.0, "Кава"), 15 to own(0.0, "Кава"), 22 to own(0.0, "Кава"),
        26 to tagged(0.2, Tag.SALTY),
    ),
)

class InsightsRulesTest {
    private fun effect(entries: List<WeightEntry>) = InsightsCalculator.calculate(goal, entries)

    @Test
    fun `tags are sorted by where the weight went the next morning`() {
        val insights = effect(invented)
        assertEquals(listOf(DayTag.BuiltIn(Tag.PARTY), DayTag.BuiltIn(Tag.PIZZA)), insights.pushingUp.map { it.tag })
        assertEquals(0.6, insights.pushingUp.first().averageChangeKg, 1e-9)
        assertEquals(listOf(DayTag.BuiltIn(Tag.GYM)), insights.helping.map { it.tag })
        assertEquals(-0.35, insights.helping.single().averageChangeKg, 1e-9)
        assertEquals(listOf(DayTag.Own("Кава")), insights.noEffect.map { it.tag })
        assertEquals(listOf(DayTag.BuiltIn(Tag.SALTY) to 1), insights.tooFew.map { it.tag to it.mornings })
        assertEquals(-0.1, insights.untaggedAverageKg!!, 1e-9)
    }

    @Test
    fun `a morning after a gap says nothing about one day`() {
        val gappy = listOf(
            WeightEntry(start.plusDays(1), 90.0),
            WeightEntry(start.plusDays(5), 92.0, setOf(Tag.PIZZA)),
        )
        assertTrue(effect(gappy).isEmpty)
    }

    @Test
    fun `the first day after the start is compared with the start weight`() {
        val first = listOf(WeightEntry(start.plusDays(1), 90.4, setOf(Tag.PIZZA)))
        assertEquals(0.4, effect(first).tooFew.single().averageChangeKg, 1e-9)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xhdpi")
class InsightsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val state = AppState(Sample.setup.copy(goal = goal), invented)

    private fun open(first: Screen) = compose.setContent {
        KiloTheme {
            var screen by remember { mutableStateOf(first) }
            KiloApp(state, Sample.today, NoActions, screen, { screen = it }, backup = {}, settings = {})
        }
    }

    @Test
    fun `the tab shows what pushes the weight and what helps`() {
        open(Screen.PROGRESS)
        compose.onNodeWithText("Причини").performClick()
        compose.onNodeWithText("Тягне вгору").assertIsDisplayed()
        compose.onNodeWithText("+0.6 кг").assertIsDisplayed()
        compose.onNodeWithText("−0.3 кг", substring = true).assertExists()
        compose.onNode(isRoot()).captureRoboImage("build/screenshots/9-insights.png")
        compose.onNodeWithText("Прогрес").performClick()
        compose.onNodeWithText("Прогноз цілі").assertExists()
    }

    @Test
    fun `the backup is reached from my data`() {
        var opened: Screen? = null
        compose.setContent {
            KiloTheme {
                var screen by remember { mutableStateOf(Screen.PROGRESS) }
                KiloApp(state, Sample.today, NoActions, screen, { screen = it; opened = it }, backup = {}, settings = { SettingsRoute(it) })
            }
        }
        compose.onNodeWithText("Дані").performClick()
        compose.onNodeWithText("Резервна копія", substring = true).performClick()
        assertEquals(Screen.BACKUP, opened)
    }
}
