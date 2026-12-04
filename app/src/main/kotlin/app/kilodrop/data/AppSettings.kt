// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.data

import android.content.Context
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

data class DeviceSettings(
    val reminderOn: Boolean,
    val reminderAt: LocalTime,
    /** The home screen widget shows only how far along the way is. */
    val privateWidget: Boolean = false,
)

/** Choices that belong to this phone: they are neither backed up nor synced. */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("device", Context.MODE_PRIVATE)

    val current: DeviceSettings
        get() = DeviceSettings(
            reminderOn = prefs.getBoolean(REMINDER_ON, false),
            reminderAt = LocalTime.ofSecondOfDay(prefs.getInt(REMINDER_MINUTE, DEFAULT_MINUTE) * 60L),
            privateWidget = prefs.getBoolean(PRIVATE_WIDGET, false),
        )

    val changes: Flow<DeviceSettings> = prefs.observe { current }

    fun setReminder(on: Boolean, at: LocalTime) {
        prefs.edit().putBoolean(REMINDER_ON, on).putInt(REMINDER_MINUTE, at.hour * 60 + at.minute).apply()
    }

    fun setPrivateWidget(on: Boolean) {
        prefs.edit().putBoolean(PRIVATE_WIDGET, on).apply()
    }

    private companion object {
        const val PRIVATE_WIDGET = "privateWidget"
        const val REMINDER_ON = "reminderOn"
        const val REMINDER_MINUTE = "reminderMinute"
        const val DEFAULT_MINUTE = 8 * 60
    }
}
