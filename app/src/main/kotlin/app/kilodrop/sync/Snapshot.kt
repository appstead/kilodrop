// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.sync

import app.kilodrop.domain.Setup
import app.kilodrop.domain.WeightEntry
import java.time.LocalDate

data class SetupRecord(val setup: Setup, val updatedAt: Long)

/** A day in the history. A null [entry] remembers that the day was deleted. */
data class EntryRecord(val date: LocalDate, val entry: WeightEntry?, val updatedAt: Long)

/** Everything that is backed up. */
data class Snapshot(val setup: SetupRecord?, val entries: List<EntryRecord>) {

    /** Combines two histories: for every day, and for the setup, the latest change wins. */
    fun merge(other: Snapshot): Snapshot {
        val setup = listOfNotNull(setup, other.setup).maxByOrNull { it.updatedAt }
        val entries = (entries + other.entries)
            .groupBy { it.date }
            .map { (_, versions) -> versions.maxBy { it.updatedAt } }
            .sortedBy { it.date }
        return Snapshot(setup, entries)
    }

    companion object {
        val empty = Snapshot(null, emptyList())
    }
}
