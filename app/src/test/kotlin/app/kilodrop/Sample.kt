// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import app.kilodrop.domain.AppState
import app.kilodrop.domain.Goal
import app.kilodrop.domain.Profile
import app.kilodrop.domain.Setup
import app.kilodrop.domain.Sex
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.ui.KiloActions
import java.time.LocalDate
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Invented history matching the design: 92.0 on 1 October down to 84.6 on 4 December. */
object Sample {
    val today: LocalDate = LocalDate.of(2026, 12, 4)
    val start: LocalDate = LocalDate.of(2026, 10, 1)
    val profile = Profile(Sex.MALE, LocalDate.of(1994, 3, 15), 178)
    val goal = Goal(start, 92.0, 78.0, LocalDate.of(2027, 3, 1))
    val setup = Setup(profile, goal)

    val entries: List<WeightEntry> = run {
        val weights = MutableList(65) { i ->
            val k = i / 64.0
            val noise = (sin(i * 1.7) * 0.32 + sin(i * 0.53) * 0.28) * min(1.0, min(i / 4.0, (64 - i) / 5.0))
            Math.round((92 - 7.4 * (1 - (1 - k).pow(1.35)) + noise) * 10) / 10.0
        }
        listOf(85.4, 85.2, 85.9, 85.5, 85.2, 84.8, 84.9, 84.6).forEachIndexed { j, w -> weights[57 + j] = w }
        weights.mapIndexed { i, w ->
            when (i) {
                59 -> WeightEntry(start.plusDays(59), w, setOf(Tag.PARTY, Tag.PIZZA, Tag.SWEETS), "День народження друга: піца і тортик")
                62 -> WeightEntry(start.plusDays(62), w, setOf(Tag.WALK), "Гуляв парком майже дві години")
                64 -> WeightEntry(start.plusDays(64), w, setOf(Tag.GYM, Tag.WALK), "Силове тренування. Після 20:00 не їв")
                else -> WeightEntry(start.plusDays(i.toLong()), w)
            }
        }
    }

    val state = AppState(setup, entries)
}

/** For screens that are only looked at. */
object NoActions : KiloActions {
    override fun saveSetup(setup: Setup, todayWeight: WeightEntry?) = Unit
    override fun saveEntry(entry: WeightEntry) = Unit
    override fun saveHistory(setup: Setup?, entries: List<WeightEntry>) = Unit
    override fun deleteEntry(date: LocalDate) = Unit
}
