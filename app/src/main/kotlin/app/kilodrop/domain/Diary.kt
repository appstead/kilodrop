// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.domain

import java.time.LocalDate
import java.time.YearMonth

object Diary {
    /** The days of [month] in a grid that starts on Monday; nulls fill the cells before the 1st. */
    fun monthGrid(month: YearMonth): List<LocalDate?> =
        List<LocalDate?>(month.atDay(1).dayOfWeek.value - 1) { null } + (1..month.lengthOfMonth()).map(month::atDay)

    /** The months that can be browsed: from the first thing recorded to [today], both included. */
    fun months(goal: Goal, entries: List<WeightEntry>, today: LocalDate): ClosedRange<YearMonth> {
        val first = (entries.map { it.date } + goal.startDate).min()
        return YearMonth.from(minOf(first, today))..YearMonth.from(today)
    }

    /** Days that have a tag or a note, newest first. */
    fun described(entries: List<WeightEntry>): List<WeightEntry> =
        entries.filter { it.note.isNotEmpty() || it.dayTags.isNotEmpty() }.sortedByDescending { it.date }

    /**
     * Days whose note or tags contain [query], case ignored, newest first.
     *
     * @param tagName the name of a built-in tag as the user sees it.
     */
    fun search(entries: List<WeightEntry>, query: String, tagName: (Tag) -> String): List<WeightEntry> {
        val wanted = query.trim()
        if (wanted.isEmpty()) return emptyList()
        return described(entries).filter { entry ->
            (entry.tags.map(tagName) + entry.customTags + entry.note).any { it.contains(wanted, ignoreCase = true) }
        }
    }
}
