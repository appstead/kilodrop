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
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import app.kilodrop.data.AppSettings
import app.kilodrop.ui.KiloTheme
import app.kilodrop.ui.SettingsRoute
import app.kilodrop.widget.WidgetContent
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class PrivateWidgetTest {
    /** Everything the widget says, including what only a screen reader hears. */
    private fun said(name: String, width: Int, height: Int): List<String> = runBlocking {
        RuntimeEnvironment.setQualifiers("+night")
        val context: Context = ApplicationProvider.getApplicationContext()
        val result = GlanceRemoteViews().compose(context, DpSize(width.dp, height.dp)) {
            WidgetContent(Sample.state, Sample.today, private = true)
        }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val parent = FrameLayout(activity)
        parent.addView(result.remoteViews.apply(activity, parent))
        val d = activity.resources.displayMetrics.density
        activity.setContentView(parent, FrameLayout.LayoutParams((width * d).toInt(), (height * d).toInt()))
        shadowOf(Looper.getMainLooper()).idle()
        parent.captureRoboImage("build/screenshots/$name.png")

        fun words(view: View): List<String> =
            listOfNotNull(view.contentDescription?.toString(), (view as? TextView)?.text?.toString()) +
                if (view is ViewGroup) (0 until view.childCount).flatMap { words(view.getChildAt(it)) } else emptyList()
        words(parent).filter { it.isNotEmpty() }
    }

    private fun check(words: List<String>) {
        assertTrue(words.toString(), "••.• кг" in words && "53% шляху" in words)
        // The percentage is the only number a passer-by may see.
        assertFalse(words.toString(), words.any { it != "53% шляху" && it.any(Char::isDigit) })
        assertFalse(words.toString(), "Графік ваги" in words)
    }

    @Test
    fun `the small widget hides the numbers`() = check(said("w-private-small", 152, 152))

    @Test
    fun `the medium widget hides the numbers and keeps the add button`() {
        val words = said("w-private-medium", 328, 150)
        check(words)
        assertTrue(words.toString(), "+ Вага" in words)
    }

    @Test
    fun `the large widget hides the numbers`() = check(said("w-private-large", 328, 300))
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-night-xhdpi")
class PrivateWidgetSettingTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the switch is remembered on this phone`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        compose.setContent { KiloTheme { SettingsRoute {} } }
        compose.onNodeWithTag("private").assertIsOff().performClick()
        compose.onNodeWithTag("private").assertIsOn()
        assertTrue(AppSettings(context).current.privateWidget)
    }
}
