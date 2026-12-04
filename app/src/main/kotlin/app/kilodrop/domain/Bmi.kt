// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.domain

import kotlin.math.roundToInt

/** WHO adult categories. [from] is inclusive, [until] exclusive. */
enum class BmiCategory(val from: Double, val until: Double) {
    UNDERWEIGHT(0.0, 18.5),
    NORMAL(18.5, 25.0),
    OVERWEIGHT(25.0, 30.0),
    OBESITY_1(30.0, 35.0),
    OBESITY_2(35.0, 40.0),
    OBESITY_3(40.0, Double.POSITIVE_INFINITY),
}

object Bmi {
    const val ADULT_AGE = 18

    fun value(weightKg: Double, heightCm: Int): Double {
        val m = heightCm / 100.0
        return weightKg / (m * m)
    }

    /** Classifies the value as it is displayed (one decimal), so "25.0" is never labelled normal. */
    fun category(bmi: Double): BmiCategory {
        val shown = round1(bmi)
        return BmiCategory.entries.first { shown < it.until }
    }

    fun healthyWeightKg(heightCm: Int): ClosedFloatingPointRange<Double> {
        val m2 = (heightCm / 100.0).let { it * it }
        return round1(18.5 * m2)..round1(24.9 * m2)
    }

    /** Negative: kilograms to lose to reach the healthy range. Positive: to gain. Zero: inside it. */
    fun toHealthyKg(weightKg: Double, heightCm: Int): Double {
        val range = healthyWeightKg(heightCm)
        return when {
            weightKg > range.endInclusive -> round1(range.endInclusive - weightKg)
            weightKg < range.start -> round1(range.start - weightKg)
            else -> 0.0
        }
    }

    /** Deurenberg estimate, adults only. */
    fun bodyFatPercent(weightKg: Double, heightCm: Int, age: Int, sex: Sex): Int {
        val male = if (sex == Sex.MALE) 1 else 0
        val fat = 1.2 * value(weightKg, heightCm) + 0.23 * age - 10.8 * male - 5.4
        return fat.coerceIn(3.0, 70.0).roundToInt()
    }

    /** Mifflin–St Jeor basal metabolic rate, rounded to 10 kcal. */
    fun basalKcal(weightKg: Double, heightCm: Int, age: Int, sex: Sex): Int {
        val base = 10 * weightKg + 6.25 * heightCm - 5 * age + if (sex == Sex.MALE) 5 else -161
        return (base / 10).roundToInt() * 10
    }
}

fun round1(value: Double): Double = (value * 10).roundToInt() / 10.0
