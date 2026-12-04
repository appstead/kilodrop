// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.domain

/** How the weight moved, on average, on the mornings after days with [tag]. */
data class TagEffect(val tag: DayTag, val mornings: Int, val averageChangeKg: Double)

data class Insights(
    /** Strongest first. */
    val pushingUp: List<TagEffect>,
    /** Strongest first. */
    val helping: List<TagEffect>,
    val noEffect: List<TagEffect>,
    /** Tags seen on too few mornings to say anything. */
    val tooFew: List<TagEffect>,
    /** The average change after days with no tags at all, to compare with. */
    val untaggedAverageKg: Double?,
) {
    val isEmpty get() = pushingUp.isEmpty() && helping.isEmpty() && noEffect.isEmpty() && tooFew.isEmpty()
}

object InsightsCalculator {
    const val MIN_MORNINGS = 3
    private const val NOTICEABLE_KG = 0.05

    fun calculate(goal: Goal, entries: List<WeightEntry>): Insights {
        // Only weigh-ins one day apart say what a single day did; gaps are not guessed.
        val changes = ProgressCalculator.series(goal, entries).zipWithNext()
            .filter { (before, after) -> before.date.plusDays(1) == after.date }
            .associate { (before, after) -> after.date to after.weightKg - before.weightKg }
        val measured = entries.mapNotNull { entry -> changes[entry.date]?.let { entry to it } }
        val effects = measured
            .flatMap { (entry, change) -> entry.dayTags.map { it to change } }
            .groupBy({ it.first }, { it.second })
            .map { (tag, values) -> TagEffect(tag, values.size, values.average()) }
        val (enough, few) = effects.partition { it.mornings >= MIN_MORNINGS }
        return Insights(
            pushingUp = enough.filter { it.averageChangeKg > NOTICEABLE_KG }.sortedByDescending { it.averageChangeKg },
            helping = enough.filter { it.averageChangeKg < -NOTICEABLE_KG }.sortedBy { it.averageChangeKg },
            noEffect = enough.filter { it.averageChangeKg in -NOTICEABLE_KG..NOTICEABLE_KG }.sortedByDescending { it.mornings },
            tooFew = few.sortedByDescending { it.mornings },
            untaggedAverageKg = measured.filter { it.first.dayTags.isEmpty() }.map { it.second }
                .takeIf { it.size >= MIN_MORNINGS }?.average(),
        )
    }
}
