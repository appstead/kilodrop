// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.domain

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object Format {
    private val uk = Locale.forLanguageTag("uk")
    private val long = DateTimeFormatter.ofPattern("d MMMM yyyy", uk)
    private val medium = DateTimeFormatter.ofPattern("EE, d MMMM", uk)
    private val short = DateTimeFormatter.ofPattern("d MMM", uk)

    fun kg(value: Double): String = String.format(Locale.US, "%.1f", value)

    /** "▼ 0.3" for weight lost, "▲ 0.1" for weight gained. */
    fun change(deltaKg: Double): String {
        val d = round1(deltaKg)
        val arrow = if (d < 0) "▼" else if (d > 0) "▲" else "•"
        return "$arrow ${kg(abs(d))}"
    }

    /** Signed amount with a typographic minus: "−7.4", "+0.5". */
    fun signed(valueKg: Double): String {
        val v = round1(valueKg)
        val sign = if (v < 0) "−" else if (v > 0) "+" else ""
        return sign + kg(abs(v))
    }

    fun longDate(date: LocalDate): String = long.format(date)
    /** "Чт, 3 грудня", with the year when it is not the year of [today]. */
    fun mediumDate(date: LocalDate, today: LocalDate): String =
        medium.format(date).replaceFirstChar { it.uppercase(uk) } + yearUnlessSame(date, today)

    /** "3 груд", with the year when it is not the year of [today]. */
    fun shortDate(date: LocalDate, today: LocalDate): String =
        short.format(date).removeSuffix(".") + yearUnlessSame(date, today)

    private fun yearUnlessSame(date: LocalDate, today: LocalDate) = if (date.year == today.year) "" else " ${date.year}"

    /**
     * Reads a birth date typed as digits: "ddMMyyyy", or "ddMMyy" for a two digit year.
     * Six digits ending in "19" or "20" are treated as an unfinished four digit year.
     */
    fun parseBirthDate(digits: String, today: LocalDate): LocalDate? {
        if (digits.any { !it.isDigit() } || (digits.length != 6 && digits.length != 8)) return null
        val typedYear = digits.substring(4)
        if (typedYear == "19" || typedYear == "20") return null
        var year = typedYear.toInt()
        if (typedYear.length == 2) year += if (year <= today.year % 100) 2000 else 1900
        return runCatching {
            LocalDate.of(year, digits.substring(2, 4).toInt(), digits.substring(0, 2).toInt())
        }.getOrNull()?.takeIf { Age.between(it, today).years in Limits.age && it < today }
    }

    private val birth = DateTimeFormatter.ofPattern("ddMMyyyy")

    fun birthDigits(date: LocalDate): String = birth.format(date)

    /** Accepts both decimal separators. */
    fun parseWeight(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in Limits.weightKg }?.let(::round1)
}
