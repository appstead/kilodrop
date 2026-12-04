// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.data

import app.kilodrop.domain.AppState
import app.kilodrop.domain.CustomTags
import app.kilodrop.domain.Goal
import app.kilodrop.domain.Profile
import app.kilodrop.domain.Setup
import app.kilodrop.domain.Sex
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.sync.EntryRecord
import app.kilodrop.sync.SetupRecord
import app.kilodrop.sync.Snapshot
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class WeightRepository(
    private val dao: KiloDao,
    /** Runs after any change of the data, used to refresh home screen widgets. */
    private val onDataChanged: suspend () -> Unit = {},
    /** Runs after changes made on this device, used to schedule an upload. */
    private val onLocalEdit: () -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val state: Flow<AppState> = combine(dao.setup(), dao.entries()) { setup, entries ->
        AppState(setup?.toDomain(), entries.map { it.toDomain() })
    }

    suspend fun saveSetup(setup: Setup) = save(setup, emptyList())

    suspend fun saveEntry(entry: WeightEntry) = save(null, listOf(entry))

    /**
     * Stores a changed setup and any number of days at once: all or nothing, with a single
     * widget refresh and sync. The setup goes first, so the days win over what it leaves behind.
     */
    suspend fun save(setup: Setup?, entries: List<WeightEntry>) {
        if (setup == null && entries.isEmpty()) return
        dao.inTransaction {
            setup?.let { writeSetup(it) }
            writeEntries(entries)
        }
        edited()
    }

    private suspend fun writeSetup(setup: Setup) {
        val old = dao.currentSetup()
        val startDay = setup.goal.startDate.toEpochDay()
        // Moving the start further back must not lose the weight of the previous start day.
        if (old != null && startDay < old.startEpochDay) {
            val stored = dao.entry(old.startEpochDay)
            if (stored == null || stored.deleted) {
                val kept = WeightEntry(LocalDate.ofEpochDay(old.startEpochDay), old.startWeightKg)
                dao.upsertEntry(kept.toRow(stamp(stored?.updatedAt)))
            }
        }
        // A weigh-in on the start day and the start weight are the same fact.
        dao.entry(startDay)?.takeIf { !it.deleted && it.weightKg != setup.goal.startWeightKg }?.let {
            dao.upsertEntry(it.copy(weightKg = setup.goal.startWeightKg, updatedAt = stamp(it.updatedAt)))
        }
        dao.upsertSetup(setup.toRow(stamp(old?.updatedAt)))
    }

    private suspend fun writeEntries(entries: List<WeightEntry>) {
        if (entries.isEmpty()) return
        entries.forEach { dao.upsertEntry(it.toRow(stamp(dao.entry(it.date.toEpochDay())?.updatedAt))) }
        val setup = dao.currentSetup() ?: return
        val onStart = entries.lastOrNull { it.date.toEpochDay() == setup.startEpochDay } ?: return
        if (onStart.weightKg != setup.startWeightKg) {
            dao.upsertSetup(setup.copy(startWeightKg = onStart.weightKg, updatedAt = stamp(setup.updatedAt)))
        }
    }

    suspend fun deleteEntry(date: LocalDate) {
        val stored = dao.entry(date.toEpochDay()) ?: return
        dao.upsertEntry(EntryRow(stored.epochDay, 0.0, "", "", stamp(stored.updatedAt), deleted = true))
        edited()
    }

    suspend fun snapshot(): Snapshot = Snapshot(
        dao.currentSetup()?.let { SetupRecord(it.toDomain(), it.updatedAt) },
        dao.allEntries().map {
            EntryRecord(LocalDate.ofEpochDay(it.epochDay), if (it.deleted) null else it.toDomain(), it.updatedAt)
        },
    )

    /** Brings in a backup or a remote copy. Newer local data stays. */
    suspend fun merge(snapshot: Snapshot) {
        val changed = dao.mergeNewer(
            snapshot.setup?.let { it.setup.toRow(it.updatedAt) },
            snapshot.entries.map {
                it.entry?.toRow(it.updatedAt)
                    ?: EntryRow(it.date.toEpochDay(), 0.0, "", "", it.updatedAt, deleted = true)
            },
        )
        if (changed) onDataChanged()
    }

    /** An edit always ends up newer than what it replaces, even if the device clock went back. */
    private fun stamp(previous: Long?): Long = maxOf(clock(), (previous ?: 0) + 1)

    private suspend fun edited() {
        onLocalEdit()
        onDataChanged()
    }
}

private fun EntryRow.toDomain() = WeightEntry(
    date = LocalDate.ofEpochDay(epochDay),
    weightKg = weightKg,
    // Unknown names are skipped so a removed tag never breaks reading old data.
    tags = tags.split(',').mapNotNull { name -> Tag.entries.firstOrNull { it.name == name } }.toSet(),
    note = note,
    customTags = customTags.split('\n').mapNotNull(CustomTags::clean).toSet(),
)

private fun WeightEntry.toRow(updatedAt: Long) = EntryRow(
    epochDay = date.toEpochDay(),
    weightKg = weightKg,
    tags = tags.sorted().joinToString(",") { it.name },
    note = note.trim(),
    updatedAt = updatedAt,
    customTags = customTags.mapNotNull(CustomTags::clean).sorted().joinToString("\n"),
)

private fun SetupRow.toDomain() = Setup(
    Profile(Sex.valueOf(sex), LocalDate.ofEpochDay(birthEpochDay), heightCm, showBmiCategoryOnWidget),
    Goal(
        startDate = LocalDate.ofEpochDay(startEpochDay),
        startWeightKg = startWeightKg,
        targetWeightKg = targetWeightKg,
        deadline = deadlineEpochDay?.let(LocalDate::ofEpochDay),
    ),
)

private fun Setup.toRow(updatedAt: Long) = SetupRow(
    sex = profile.sex.name,
    birthEpochDay = profile.birthDate.toEpochDay(),
    heightCm = profile.heightCm,
    showBmiCategoryOnWidget = profile.showBmiCategoryOnWidget,
    startEpochDay = goal.startDate.toEpochDay(),
    startWeightKg = goal.startWeightKg,
    targetWeightKg = goal.targetWeightKg,
    deadlineEpochDay = goal.deadline?.toEpochDay(),
    updatedAt = updatedAt,
)
