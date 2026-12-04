// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.domain

/** A tag as the insights and the diary see it: a built-in one or the user's own. */
sealed interface DayTag {
    data class BuiltIn(val tag: Tag) : DayTag
    data class Own(val name: String) : DayTag
}

val WeightEntry.dayTags: List<DayTag>
    get() = tags.sorted().map(DayTag::BuiltIn) + customTags.sorted().map(DayTag::Own)

/**
 * Tags the user makes up. There is no separate list of them: a tag exists as long as some day
 * carries it, so it syncs and is backed up with the days and a mistyped one disappears by itself.
 */
object CustomTags {
    const val MAX_LENGTH = 24

    /** One trimmed line of at most [MAX_LENGTH] characters, or null when nothing is left. */
    fun clean(text: String): String? {
        var line = text.replace(Regex("\\s+"), " ").trim().take(MAX_LENGTH)
        // Never cut an emoji in half.
        if (line.lastOrNull()?.isHighSurrogate() == true) line = line.dropLast(1)
        return line.trim().ifEmpty { null }
    }

    /** The tag to store for what was typed: an existing one written in another case wins. */
    fun resolve(text: String, known: Collection<String>): String? =
        clean(text)?.let { typed -> known.firstOrNull { it.equals(typed, ignoreCase = true) } ?: typed }

    /** Every tag in use, the most used first. */
    fun known(entries: List<WeightEntry>): List<String> =
        entries.flatMap { it.customTags }.groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
}
