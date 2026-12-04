// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import app.kilodrop.domain.AppState
import app.kilodrop.domain.Goal
import app.kilodrop.domain.Setup
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.sync.SyncProblem
import app.kilodrop.sync.SyncStatus
import app.kilodrop.ui.BackupScreen
import app.kilodrop.ui.BodyScreen
import app.kilodrop.ui.DaysScreen
import app.kilodrop.ui.EntryForm
import app.kilodrop.ui.KiloApp
import app.kilodrop.ui.KiloTheme
import app.kilodrop.ui.LocalKiloColors
import app.kilodrop.ui.SetupScreen
import app.kilodrop.widget.WidgetContent
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w360dp-h800dp-night-xhdpi"
private const val SHOTS = "build/screenshots"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class SetupFlowTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `first launch asks about the person, then the goal`() {
        var saved: Pair<Setup, Double?>? = null
        compose.setContent {
            Screen { SetupScreen(null, null, emptyList(), Sample.today, { s, w, _ -> saved = s to w }, onClose = null, onRestore = {}) }
        }
        compose.onNodeWithText("Далі").assertIsNotEnabled()
        compose.onNodeWithTag("birth").performTextInput("15031994")
        compose.onNodeWithText("32 р 8 м").assertIsDisplayed()
        compose.onNodeWithTag("height").performScrollTo().performTextInput("178")
        compose.onNodeWithTag("current").performScrollTo().performTextInput("92")
        compose.onNodeWithText("Далі").assertIsEnabled()
        compose.onRoot().captureRoboImage("$SHOTS/1-profile.png")
        compose.onNodeWithText("Далі").performClick()

        compose.onNodeWithText("Зберегти ціль").assertIsNotEnabled()
        compose.onNodeWithTag("target").performScrollTo().performTextReplacement("95")
        compose.onNodeWithText("Бажана вага має бути меншою за стартову").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("target").performScrollTo().performTextReplacement("78")
        compose.onRoot().captureRoboImage("$SHOTS/2-goal.png")
        compose.onNodeWithText("Зберегти ціль").performClick()

        val (setup, weight) = saved!!
        assertEquals(Sample.profile, setup.profile)
        assertEquals(92.0, setup.goal.startWeightKg, 0.0)
        assertEquals(78.0, setup.goal.targetWeightKg, 0.0)
        assertEquals(92.0, weight!!, 0.0)
    }

    @Test
    fun `editing shows everything on one page`() {
        var saved: Setup? = null
        var fill = false
        compose.setContent {
            Screen { SetupScreen(Sample.setup, 84.6, Sample.entries, Sample.today, { s, _, f -> saved = s; fill = f }, onClose = {}) }
        }
        compose.onNodeWithText("Мої дані").assertIsDisplayed()
        compose.onRoot().captureRoboImage("$SHOTS/7-my-data.png")
        compose.onNodeWithTag("start").performScrollTo().performTextReplacement("93,4")
        compose.onNodeWithTag("height").performScrollTo().performTextReplacement("180")
        compose.onNodeWithText("Зберегти").performClick()
        assertEquals(93.4, saved!!.goal.startWeightKg, 0.0)
        assertEquals(180, saved!!.profile.heightCm)
        assertEquals(false, fill)
        compose.onNodeWithText("Зберегти й заповнити дні від старту").performScrollTo().performClick()
        assertEquals(true, fill)
    }

    @Test
    fun `days since the start are filled in one go`() {
        var saved = emptyList<WeightEntry>()
        val goal = Goal(Sample.today.minusDays(5), 88.0, 78.0)
        val known = listOf(WeightEntry(Sample.today.minusDays(2), 86.9, setOf(Tag.GYM), "зал"))
        compose.setContent { Screen { DaysScreen(goal, known, Sample.today, { _, days -> saved = days }, {}) } }
        fun field(daysAgo: Long) = compose.onNodeWithTag("day-${Sample.today.minusDays(daysAgo)}")

        compose.onNodeWithText("Зберегти").assertIsNotEnabled()
        field(4).performTextReplacement("87,6")
        field(3).performTextReplacement("8")
        compose.onNodeWithText("Зберегти (змін: 1)").assertIsNotEnabled()
        field(3).performTextReplacement("87.2")
        field(2).performTextReplacement("86.5")
        compose.onRoot().captureRoboImage("$SHOTS/8-days.png")
        compose.onNodeWithText("Зберегти (змін: 3)").assertIsEnabled().performClick()

        assertEquals(listOf(87.6, 87.2, 86.5), saved.map { it.weightKg })
        assertEquals("tags and note of an edited day stay", "зал", saved.last().note)
        assertEquals(setOf(Tag.GYM), saved.last().tags)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onRoot() =
        onNode(androidx.compose.ui.test.isRoot())
}

@Composable
private fun Screen(content: @Composable () -> Unit) = KiloTheme {
    Box(Modifier.fillMaxSize().background(LocalKiloColors.current.background)) { content() }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class ScreenshotTest {
    private fun shot(name: String, content: @Composable () -> Unit) =
        captureRoboImage("$SHOTS/$name.png") { Screen(content) }

    @Test
    fun progress() = shot("3-progress") {
        val gappy = AppState(Sample.setup, Sample.entries.filterIndexed { i, _ -> i < 20 || i > 24 })
        KiloApp(gappy, Sample.today, NoActions, app.kilodrop.ui.Screen.PROGRESS, {}, backup = {}, settings = {})
    }

    @Test
    fun reached() = shot("3-reached") {
        val done = AppState(Sample.setup, Sample.entries + WeightEntry(Sample.today.plusDays(1), 77.9, Tag.entries.toSet()))
        KiloApp(done, Sample.today.plusDays(1), NoActions, app.kilodrop.ui.Screen.PROGRESS, {}, backup = {}, settings = {})
    }

    @Test
    fun entry() = shot("4-entry") {
        Box(Modifier.background(LocalKiloColors.current.card).padding(top = 16.dp)) {
            EntryForm(Sample.goal, Sample.entries, Sample.today, Sample.today, {}, {})
        }
    }

    @Test
    fun body() = shot("5-body") { BodyScreen(Sample.setup, 84.6, Sample.today, {}, {}, {}) }

    @Test
    fun backup() = shot("6-backup") {
        BackupScreen(SyncStatus(true, 1_796_370_000_000, SyncProblem.NONE), false, R.string.sync_done, {}, {}, {}, {}, {})
    }
}

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class WidgetScreenshotTest {
    private fun shot(name: String, width: Int, height: Int, state: AppState = Sample.state) = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val result = GlanceRemoteViews().compose(context, DpSize(width.dp, height.dp)) { WidgetContent(state, Sample.today) }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val parent = FrameLayout(activity)
        parent.addView(result.remoteViews.apply(activity, parent))
        val d = activity.resources.displayMetrics.density
        activity.setContentView(parent, FrameLayout.LayoutParams((width * d).toInt(), (height * d).toInt()))
        shadowOf(Looper.getMainLooper()).idle()
        parent.captureRoboImage("$SHOTS/$name.png")
    }

    private fun night() = RuntimeEnvironment.setQualifiers("+night")

    @Test fun largeLight() { shot("w-large-light", 328, 300) }
    @Test fun largeDark() { night(); shot("w-large-dark", 328, 300) }
    @Test fun medium() { night(); shot("w-medium", 328, 150) }
    @Test fun small() { night(); shot("w-small", 152, 152) }
    @Test fun empty() { night(); shot("w-empty", 328, 150, AppState(null, emptyList())) }
    @Test fun reached() {
        night()
        shot("w-reached", 152, 152, AppState(Sample.setup, Sample.entries.dropLast(1) + WeightEntry(Sample.today, 77.9)))
    }
}
