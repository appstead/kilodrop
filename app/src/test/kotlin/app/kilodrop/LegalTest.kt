// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.kilodrop.ui.KiloTheme
import app.kilodrop.ui.VersionLabel
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xhdpi")
class LegalTest {
    @get:Rule
    val compose = createComposeRule()

    private fun asset(name: String) =
        ApplicationProvider.getApplicationContext<Context>().assets.open("legal/$name").bufferedReader().use { it.readText() }

    @Test
    fun `every copy of the app carries the license, the additional terms and third-party texts`() {
        assertTrue(asset("LICENSE").contains("GNU AFFERO GENERAL PUBLIC LICENSE"))
        assertTrue(asset("NOTICE").contains("ADDITIONAL TERMS UNDER SECTION 7"))
        assertTrue(asset("Apache-2.0.txt").contains("Apache License"))
        assertTrue(asset("OFL-Manrope.txt").contains("SIL OPEN FONT LICENSE", ignoreCase = true))
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun `the user can open the legal notices and reach the source`() {
        compose.setContent { KiloTheme { VersionLabel() } }
        compose.onNodeWithText("Ліцензія та вихідний код ›").performClick()
        compose.onNodeWithText("© 2026 appstead.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Відкрити вихідний код").assertIsDisplayed()
        captureScreenRoboImage("build/screenshots/9-legal.png")
        compose.onNodeWithTag("legal").performScrollToNode(hasText("GNU AFFERO GENERAL PUBLIC LICENSE", substring = true))
    }
}
