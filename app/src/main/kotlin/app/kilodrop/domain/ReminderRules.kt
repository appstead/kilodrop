// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.domain

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

object ReminderRules {
    /**
     * How long from [now] until the clock next shows [at], skipping anything closer than
     * [notBefore]. Follows the calendar, so a change of daylight saving time does not shift it.
     */
    fun delay(now: ZonedDateTime, at: LocalTime, notBefore: Duration = Duration.ZERO): Duration {
        val earliest = now.plus(notBefore)
        val today = earliest.toLocalDate().atTime(at).atZone(earliest.zone)
        val next = if (today > earliest) today else earliest.toLocalDate().plusDays(1).atTime(at).atZone(earliest.zone)
        return Duration.between(now, next)
    }

    /** A reminder makes sense once there is a goal and no weight for [today] yet. */
    fun isDue(state: AppState, today: LocalDate): Boolean {
        val setup = state.setup ?: return false
        // The start weight is the weigh-in of the start day.
        return ProgressCalculator.series(setup.goal, state.entries).none { it.date == today }
    }
}
