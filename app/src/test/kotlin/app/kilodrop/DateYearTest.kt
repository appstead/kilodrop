// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import app.kilodrop.domain.AppState
import app.kilodrop.domain.Goal
import app.kilodrop.domain.Setup
import app.kilodrop.domain.WeightEntry
import app.kilodrop.ui.KiloTheme
import app.kilodrop.ui.ProgressScreen
import app.kilodrop.widget.WidgetContent
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A history that began two calendar years ago: dates of other years must say which year. */
private val oldStart: LocalDate = LocalDate.of(2024, 10, 1)
private val longSetup = Setup(Sample.profile, Goal(oldStart, 98.0, 78.0))
private val longHistory = listOf(
    WeightEntry(oldStart.plusDays(1), 97.8),
    WeightEntry(LocalDate.of(2025, 6, 10), 90.0),
    WeightEntry(Sample.today.minusDays(1), 84.9),
    WeightEntry(Sample.today, 84.6),
)

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h1600dp-night-xhdpi")
class DateYearTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a start in an earlier year is shown with its year under the chart and in the history`() {
        compose.setContent {
            KiloTheme { ProgressScreen(longSetup, longHistory, Sample.today, {}, {}, {}, {}, {}, {}) }
        }
        compose.onNodeWithText("1 жовт 2024").assertIsDisplayed()
        compose.onNodeWithText("Вт, 10 червня 2025").assertIsDisplayed()
        // Dates of the current year stay short.
        compose.onNodeWithText("Чт, 3 грудня").assertIsDisplayed()
    }

    @Test
    fun `the large widget shows the year of an earlier start`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val state = AppState(longSetup, longHistory)
        val result = GlanceRemoteViews().compose(context, DpSize(328.dp, 300.dp)) { WidgetContent(state, Sample.today) }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val parent = FrameLayout(activity)
        parent.addView(result.remoteViews.apply(activity, parent))
        val d = activity.resources.displayMetrics.density
        activity.setContentView(parent, FrameLayout.LayoutParams((328 * d).toInt(), (300 * d).toInt()))
        shadowOf(Looper.getMainLooper()).idle()
        parent.captureRoboImage("build/screenshots/w-large-long-history.png")

        fun texts(view: View): List<String> = when (view) {
            is TextView -> listOf(view.text.toString())
            is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
            else -> emptyList()
        }
        assertTrue(texts(parent).toString(), "1 жовт 2024" in texts(parent))
    }
}
