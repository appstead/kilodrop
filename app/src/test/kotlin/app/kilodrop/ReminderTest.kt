// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import app.kilodrop.data.AppSettings
import app.kilodrop.data.DeviceSettings
import app.kilodrop.domain.AppState
import app.kilodrop.domain.Goal
import app.kilodrop.domain.ReminderRules
import app.kilodrop.domain.WeightEntry
import app.kilodrop.reminder.ReminderWorker
import app.kilodrop.reminder.Reminders
import app.kilodrop.ui.KiloTheme
import app.kilodrop.ui.SettingsRoute
import app.kilodrop.ui.SettingsSection
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val eight: LocalTime = LocalTime.of(8, 0)

class ReminderRulesTest {
    private val kyiv = ZoneId.of("Europe/Kyiv")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(kyiv)

    @Test
    fun `the next reminder is today before its time and tomorrow after`() {
        assertEquals(Duration.ofMinutes(30), ReminderRules.delay(at("2026-12-04T07:30"), eight))
        assertEquals(Duration.ofHours(24), ReminderRules.delay(at("2026-12-04T08:00"), eight))
        assertEquals(Duration.ofHours(23), ReminderRules.delay(at("2026-12-04T09:00"), eight))
    }

    @Test
    fun `a run that came early is not scheduled for the same morning`() {
        val delay = ReminderRules.delay(at("2026-12-04T07:59"), eight, Duration.ofMinutes(10))
        assertEquals(Duration.ofHours(24).plusMinutes(1), delay)
    }

    @Test
    fun `the time of day holds when the clocks move forward`() {
        // Kyiv skips an hour in the night to 28 March 2027.
        assertEquals(Duration.ofHours(23), ReminderRules.delay(at("2027-03-27T08:00"), eight))
    }

    @Test
    fun `only a day without a weight is reminded of`() {
        val today = Sample.today
        assertTrue(ReminderRules.isDue(Sample.state, today.plusDays(1)))
        assertFalse(ReminderRules.isDue(Sample.state, today))
        assertFalse(ReminderRules.isDue(AppState(null, emptyList()), today))
        val startsToday = Sample.setup.copy(goal = Goal(today, 90.0, 78.0))
        assertFalse(ReminderRules.isDue(AppState(startsToday, emptyList()), today))
    }
}

@RunWith(RobolectricTestRunner::class)
class ReminderWorkTest {
    private val context: KiloDropApp = ApplicationProvider.getApplicationContext()
    private val settings = AppSettings(context)
    private val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val today = LocalDate.now()

    @Before
    fun prepare() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking { context.repository.saveSetup(Sample.setup.copy(goal = Goal(today.minusDays(3), 90.0, 78.0))) }
    }

    private fun waiting(): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork("weigh-in-reminder").get().filterNot { it.state.isFinished }

    private fun run() = runBlocking { TestListenableWorkerBuilder<ReminderWorker>(context).build().doWork() }

    private fun shown() = shadowOf(notifications).allNotifications

    @Test
    fun `switching it on schedules one run and off cancels it`() {
        settings.setReminder(true, eight)
        Reminders.apply(context)
        Reminders.onAppOpened(context)
        assertEquals(1, waiting().size)
        settings.setReminder(false, eight)
        Reminders.apply(context)
        assertEquals(0, waiting().size)
    }

    @Test
    fun `a day without a weight is reminded and tomorrow is scheduled`() {
        settings.setReminder(true, eight)
        run()
        val notification = shown().single()
        assertEquals("Час зважитися", shadowOf(notification).contentTitle)
        assertFalse("no weight on the lock screen", shadowOf(notification).contentText.any(Char::isDigit))
        assertEquals(1, waiting().size)
    }

    @Test
    fun `a day already weighed stays quiet`() {
        settings.setReminder(true, eight)
        runBlocking { context.repository.saveEntry(WeightEntry(today, 88.0)) }
        run()
        assertEquals(0, shown().size)
        assertEquals(1, waiting().size)
    }

    @Test
    fun `nothing happens while it is off`() {
        run()
        assertEquals(0, shown().size + waiting().size)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xhdpi")
class ReminderSettingTest {
    @get:Rule
    val compose = createComposeRule()
    private val context: KiloDropApp = ApplicationProvider.getApplicationContext()

    @Test
    fun `the switch turns the reminder on and off`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        compose.setContent { KiloTheme { SettingsRoute {} } }
        compose.onNodeWithTag("reminder").assertIsOff().performClick()
        compose.onNodeWithTag("reminder").assertIsOn()
        compose.onNodeWithText("О 08:00", substring = true).assertIsDisplayed()
        compose.onNode(isRoot()).captureRoboImage("build/screenshots/11-settings.png")
        assertTrue(AppSettings(context).current.reminderOn)
        compose.onNodeWithTag("reminder").performClick()
        assertFalse(AppSettings(context).current.reminderOn)
    }

    @Test
    fun `blocked notifications are said out loud`() {
        var opened = false
        compose.setContent {
            KiloTheme { SettingsSection(DeviceSettings(true, eight), true, {}, {}, {}, { opened = true }, {}) }
        }
        compose.onNodeWithText("Відкрити налаштування сповіщень").performClick()
        assertTrue(opened)
    }
}
