// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop

import app.kilodrop.chart.WeightChart
import app.kilodrop.domain.Age
import app.kilodrop.domain.Bmi
import app.kilodrop.domain.BmiCategory
import app.kilodrop.domain.Format
import app.kilodrop.domain.Goal
import app.kilodrop.domain.Pace
import app.kilodrop.domain.ProgressCalculator
import app.kilodrop.domain.Sex
import app.kilodrop.domain.WeightEntry
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {
    private val day = Sample.start

    @Test
    fun `progress of the sample history`() {
        val p = ProgressCalculator.calculate(Sample.goal, Sample.entries, Sample.today)
        assertEquals(84.6, p.current.weightKg, 0.0)
        assertEquals(7.4, p.lostKg, 0.0)
        assertEquals(6.6, p.remainingKg, 0.0)
        assertEquals(0.5286f, p.fraction, 0.001f)
        assertEquals(-0.3, p.lastChangeKg!!, 0.0)
        assertEquals(-0.8, p.weekChangeKg!!, 0.0)
        assertEquals(65, p.streakDays)
        assertTrue(p.forecast!! > Sample.today)
    }

    @Test
    fun `empty history stays at the start`() {
        val p = ProgressCalculator.calculate(Sample.goal, emptyList(), Sample.today)
        assertEquals(92.0, p.current.weightKg, 0.0)
        assertEquals(0f, p.fraction, 0f)
        assertNull(p.lastChangeKg)
        assertNull(p.weekChangeKg)
        assertNull(p.weeklyRateKg)
        assertNull(p.forecast)
        assertEquals(0, p.streakDays)
    }

    @Test
    fun `steady loss gives its weekly rate and a forecast`() {
        val goal = Goal(day, 90.0, 80.0)
        val entries = (0..28).map { WeightEntry(day.plusDays(it.toLong()), 90.0 - it * 0.1) }
        val p = ProgressCalculator.calculate(goal, entries, day.plusDays(28))
        assertEquals(-0.7, p.weeklyRateKg!!, 0.001)
        // 7.2 kg left at 0.1 kg a day.
        assertEquals(day.plusDays(28 + 72).toEpochDay().toDouble(), p.forecast!!.toEpochDay().toDouble(), 1.0)
    }

    @Test
    fun `gaining weight has no forecast and no negative progress`() {
        val goal = Goal(day, 90.0, 80.0)
        val entries = (1..14).map { WeightEntry(day.plusDays(it.toLong()), 90.0 + it * 0.1) }
        val p = ProgressCalculator.calculate(goal, entries, day.plusDays(14))
        assertEquals(0f, p.fraction, 0f)
        assertEquals(-1.4, p.lostKg, 0.0)
        assertNull(p.forecast)
    }

    @Test
    fun `reaching the target completes the progress`() {
        val p = ProgressCalculator.calculate(Goal(day, 90.0, 80.0), listOf(WeightEntry(day.plusDays(90), 79.5)), day.plusDays(90))
        assertTrue(p.reached)
        assertEquals(1f, p.fraction, 0f)
        assertEquals(0.0, p.remainingKg, 0.0)
    }

    @Test
    fun `streak survives until today is over`() {
        val entries = listOf(1L, 2L, 3L).map { WeightEntry(day.plusDays(it), 90.0) }
        fun streak(today: LocalDate) = ProgressCalculator.calculate(Goal(day, 91.0, 80.0), entries, today).streakDays
        assertEquals(3, streak(day.plusDays(3)))
        assertEquals(3, streak(day.plusDays(4)))
        assertEquals(0, streak(day.plusDays(5)))
    }

    @Test
    fun `the series begins with the start weight and ignores older days`() {
        val series = ProgressCalculator.series(Goal(day, 92.0, 78.0), listOf(WeightEntry(day, 91.5), WeightEntry(day.minusDays(1), 99.0)))
        assertEquals(listOf(92.0), series.map { it.weightKg })
    }

    @Test
    fun `a date of another year says which year`() {
        val today = LocalDate.of(2026, 12, 4)
        assertEquals("3 груд", Format.shortDate(LocalDate.of(2026, 12, 3), today))
        assertEquals("31 груд 2025", Format.shortDate(LocalDate.of(2025, 12, 31), today))
        assertEquals("1 бер 2027", Format.shortDate(LocalDate.of(2027, 3, 1), today))
        assertEquals("Чт, 3 грудня", Format.mediumDate(LocalDate.of(2026, 12, 3), today))
        assertEquals("Вт, 10 червня 2025", Format.mediumDate(LocalDate.of(2025, 6, 10), today))
    }

    @Test
    fun `missing days are the empty ones between start and today`() {
        val goal = Goal(day, 92.0, 78.0)
        assertEquals(0, ProgressCalculator.missingDays(goal, emptyList(), day))
        assertEquals(0, ProgressCalculator.missingDays(goal, emptyList(), day.plusDays(1)))
        assertEquals(9, ProgressCalculator.missingDays(goal, emptyList(), day.plusDays(10)))
        val entries = listOf(0L, 3L, 4L, 10L).map { WeightEntry(day.plusDays(it), 90.0) }
        assertEquals(7, ProgressCalculator.missingDays(goal, entries, day.plusDays(10)))
    }

    @Test
    fun `picking another start date never carries over a weight of a different day`() {
        val today = day.plusDays(30)
        val saved = Goal(day.plusDays(10), 91.0, 78.0)
        val entries = listOf(WeightEntry(day.plusDays(5), 93.0))
        fun weight(offset: Long, current: Double? = null) =
            ProgressCalculator.startWeightFor(day.plusDays(offset), saved, entries, current, today)
        assertEquals(91.0, weight(10)!!, 0.0)
        assertEquals(93.0, weight(5)!!, 0.0)
        assertNull(weight(2, current = 85.0))
        assertEquals(85.0, weight(30, current = 85.0)!!, 0.0)
    }

    @Test
    fun `plan pace`() {
        assertEquals(Pace.COMFORTABLE, ProgressCalculator.plan(Sample.goal).pace)
        assertEquals(Pace.TOO_FAST, ProgressCalculator.plan(Sample.goal.copy(deadline = day.plusDays(30))).pace)
        assertNull(ProgressCalculator.plan(Sample.goal.copy(deadline = null)).pace)
    }

    @Test
    fun `body mass index`() {
        assertEquals(26.70, Bmi.value(84.6, 178), 0.01)
        assertEquals(BmiCategory.OVERWEIGHT, Bmi.category(26.7))
        assertEquals(BmiCategory.NORMAL, Bmi.category(24.94))
        assertEquals(BmiCategory.OVERWEIGHT, Bmi.category(24.96))
        assertEquals(BmiCategory.UNDERWEIGHT, Bmi.category(18.4))
        assertEquals(BmiCategory.OBESITY_3, Bmi.category(55.0))
        assertEquals(58.6..78.9, Bmi.healthyWeightKg(178))
        assertEquals(-5.7, Bmi.toHealthyKg(84.6, 178), 0.0)
        assertEquals(0.0, Bmi.toHealthyKg(70.0, 178), 0.0)
        assertEquals(23, Bmi.bodyFatPercent(84.6, 178, 32, Sex.MALE))
        assertEquals(1800, Bmi.basalKcal(84.6, 178, 32, Sex.MALE))
    }

    @Test
    fun `age in years and full months`() {
        val born = LocalDate.of(1990, 3, 15)
        assertEquals(Age(36, 8), Age.between(born, LocalDate.of(2026, 12, 4)))
        assertEquals(Age(36, 8), Age.between(born, LocalDate.of(2026, 12, 14)))
        assertEquals(Age(36, 9), Age.between(born, LocalDate.of(2026, 12, 15)))
    }

    @Test
    fun `birth date input`() {
        val today = Sample.today
        assertEquals(LocalDate.of(1990, 3, 15), Format.parseBirthDate("15031990", today))
        assertEquals(LocalDate.of(1990, 3, 15), Format.parseBirthDate("150390", today))
        assertEquals(LocalDate.of(2005, 3, 15), Format.parseBirthDate("150305", today))
        assertNull("unfinished year", Format.parseBirthDate("150319", today))
        assertNull("unfinished year", Format.parseBirthDate("1503199", today))
        assertNull("no such day", Format.parseBirthDate("31022000", today))
        assertNull("too young", Format.parseBirthDate("01012025", today))
        assertNull(Format.parseBirthDate("", today))
        assertEquals("15031990", Format.birthDigits(LocalDate.of(1990, 3, 15)))
    }

    @Test
    fun `chart trend keeps both ends exact`() {
        val points = ProgressCalculator.series(Sample.goal, Sample.entries)
        val trend = WeightChart.trend(points)
        assertEquals(points.first().weightKg, trend.first(), 0.0)
        assertEquals(points.last().weightKg, trend.last(), 0.0)
        assertEquals(points.size, trend.size)
        assertEquals(points.take(10).map { it.weightKg }, WeightChart.trend(points.take(10)))
    }

    @Test
    fun `weight input and output`() {
        assertEquals(84.6, Format.parseWeight(" 84,6 ")!!, 0.0)
        assertNull(Format.parseWeight("8"))
        assertNull(Format.parseWeight("abc"))
        assertEquals("▼ 0.3", Format.change(-0.3))
        assertEquals("▲ 0.1", Format.change(0.1))
        assertEquals("−7.4", Format.signed(-7.4))
    }
}
