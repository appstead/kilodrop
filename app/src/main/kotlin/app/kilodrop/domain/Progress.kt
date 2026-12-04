// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

data class Point(val date: LocalDate, val weightKg: Double)

data class Progress(
    val current: Point,
    /** Positive when weight went down since the start. */
    val lostKg: Double,
    val remainingKg: Double,
    /** 0..1 share of the way from start to target. */
    val fraction: Float,
    /** Change against the previous weigh-in, negative means lighter. */
    val lastChangeKg: Double?,
    val previousDate: LocalDate?,
    val weekChangeKg: Double?,
    /** Trend over the last four weeks, negative means losing. */
    val weeklyRateKg: Double?,
    val forecast: LocalDate?,
    val reached: Boolean,
    val streakDays: Int,
)

enum class Pace { COMFORTABLE, FAST, TOO_FAST }

data class Plan(val totalKg: Double, val days: Long?, val kgPerWeek: Double?, val pace: Pace?)

object ProgressCalculator {
    private const val RATE_WINDOW_DAYS = 28L
    private const val RATE_MIN_SPAN_DAYS = 7L
    private const val RATE_MIN_POINTS = 3
    private const val MAX_FORECAST_DAYS = 730L

    /** The weight history: the goal's starting point followed by every later weigh-in. */
    fun series(goal: Goal, entries: List<WeightEntry>): List<Point> =
        listOf(Point(goal.startDate, goal.startWeightKg)) +
            entries.filter { it.date > goal.startDate }.sortedBy { it.date }.map { Point(it.date, it.weightKg) }

    /** Past days since the start that have no weigh-in. Today is added with the "+" button. */
    fun missingDays(goal: Goal, entries: List<WeightEntry>, today: LocalDate): Int {
        val between = ChronoUnit.DAYS.between(goal.startDate, today) - 1
        if (between <= 0) return 0
        val filled = entries.map { it.date }.distinct().count { it > goal.startDate && it < today }
        return (between - filled).toInt()
    }

    /**
     * The start weight to show after another start date was picked: the weight already known
     * for that day, or nothing, so a weight of a different day is never carried over.
     */
    fun startWeightFor(date: LocalDate, saved: Goal?, entries: List<WeightEntry>, todayWeightKg: Double?, today: LocalDate): Double? =
        when {
            date == saved?.startDate -> saved.startWeightKg
            else -> entries.firstOrNull { it.date == date }?.weightKg ?: todayWeightKg.takeIf { date == today }
        }

    fun calculate(goal: Goal, entries: List<WeightEntry>, today: LocalDate): Progress {
        val series = series(goal, entries)
        val current = series.last()
        val previous = series.getOrNull(series.size - 2)
        val total = goal.startWeightKg - goal.targetWeightKg
        val lost = round1(goal.startWeightKg - current.weightKg)
        val remaining = round1((current.weightKg - goal.targetWeightKg).coerceAtLeast(0.0))
        val reached = current.weightKg <= goal.targetWeightKg
        val fraction = when {
            reached -> 1f
            total <= 0 -> 0f
            else -> ((goal.startWeightKg - current.weightKg) / total).toFloat().coerceIn(0f, 1f)
        }
        val weekAgo = current.date.minusDays(7)
        val weekBase = series.lastOrNull { it.date <= weekAgo } ?: series.first().takeIf { series.size > 1 }
        val rate = weeklyRate(series)
        return Progress(
            current = current,
            lostKg = lost,
            remainingKg = remaining,
            fraction = fraction,
            lastChangeKg = previous?.let { round1(current.weightKg - it.weightKg) },
            previousDate = previous?.date,
            weekChangeKg = weekBase?.let { round1(current.weightKg - it.weightKg) },
            weeklyRateKg = rate,
            forecast = forecast(current, remaining, rate, reached),
            reached = reached,
            streakDays = streak(entries, today),
        )
    }

    /** Least-squares slope, which is far less jumpy than comparing two single weigh-ins. */
    private fun weeklyRate(series: List<Point>): Double? {
        val last = series.last().date
        val window = series.filter { it.date >= last.minusDays(RATE_WINDOW_DAYS) }
        if (window.size < RATE_MIN_POINTS) return null
        if (ChronoUnit.DAYS.between(window.first().date, last) < RATE_MIN_SPAN_DAYS) return null
        val xs = window.map { ChronoUnit.DAYS.between(window.first().date, it.date).toDouble() }
        val ys = window.map { it.weightKg }
        val mx = xs.average()
        val my = ys.average()
        val slope = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / xs.sumOf { (it - mx) * (it - mx) }
        return slope * 7
    }

    private fun forecast(current: Point, remaining: Double, rate: Double?, reached: Boolean): LocalDate? {
        if (reached || rate == null || rate > -0.05) return null
        val days = ceil(remaining / -rate * 7).toLong()
        return if (days > MAX_FORECAST_DAYS) null else current.date.plusDays(days)
    }

    /** Consecutive days with a weigh-in. A day that is not over yet does not break the streak. */
    private fun streak(entries: List<WeightEntry>, today: LocalDate): Int {
        val days = entries.mapTo(HashSet()) { it.date }
        var day = if (today in days) today else today.minusDays(1)
        var count = 0
        while (day in days) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun plan(goal: Goal): Plan {
        val total = round1(goal.startWeightKg - goal.targetWeightKg)
        val days = goal.deadline?.let { ChronoUnit.DAYS.between(goal.startDate, it) }?.takeIf { it > 0 }
        val perWeek = days?.let { total / (it / 7.0) }
        val pace = perWeek?.let {
            when {
                it <= 0.75 -> Pace.COMFORTABLE
                it <= 1.0 -> Pace.FAST
                else -> Pace.TOO_FAST
            }
        }
        return Plan(total, days, perWeek, pace)
    }
}
