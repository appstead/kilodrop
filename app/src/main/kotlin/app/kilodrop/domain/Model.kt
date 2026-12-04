// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.domain

import java.time.LocalDate
import java.time.Period

enum class Sex { MALE, FEMALE }

/** What happened on the day before a morning weigh-in. Persisted by [name]. */
enum class Tag(val emoji: String) {
    PIZZA("🍕"),
    SWEETS("🍰"),
    PARTY("🎉"),
    GYM("🏋️"),
    WALK("🚶"),
    ALCOHOL("🍺"),
    LOW_SLEEP("😴"),
    SALTY("🧂"),
}

data class Profile(
    val sex: Sex,
    val birthDate: LocalDate,
    val heightCm: Int,
    val showBmiCategoryOnWidget: Boolean = true,
) {
    fun age(today: LocalDate): Age = Age.between(birthDate, today)
}

/** Whole years plus whole months since birth. */
data class Age(val years: Int, val months: Int) {
    companion object {
        fun between(birthDate: LocalDate, today: LocalDate): Age =
            Period.between(birthDate, today).let { Age(it.years, it.months) }
    }
}

data class Goal(
    val startDate: LocalDate,
    val startWeightKg: Double,
    val targetWeightKg: Double,
    val deadline: LocalDate? = null,
)

/** A morning weigh-in. [tags], [customTags] and [note] describe the day before. */
data class WeightEntry(
    val date: LocalDate,
    val weightKg: Double,
    val tags: Set<Tag> = emptySet(),
    val note: String = "",
    /** The user's own tags, as typed. See [CustomTags]. */
    val customTags: Set<String> = emptySet(),
)

data class Setup(val profile: Profile, val goal: Goal)

data class AppState(val setup: Setup?, val entries: List<WeightEntry>)

object Limits {
    val weightKg = 30.0..300.0
    val heightCm = 100..230
    val age = 10..100
}
