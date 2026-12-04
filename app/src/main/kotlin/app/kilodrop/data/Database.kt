// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "entries")
data class EntryRow(
    @PrimaryKey val epochDay: Long,
    val weightKg: Double,
    /** Comma separated tag names. */
    val tags: String,
    val note: String,
    /** Wall clock millis of the last change, used to merge copies from different devices. */
    val updatedAt: Long,
    /** Deleted days are kept as markers so a sync does not bring them back. */
    val deleted: Boolean = false,
    /** The user's own tags, one per line. Added in version 2. */
    @ColumnInfo(defaultValue = "") val customTags: String = "",
)

/** Single row table holding the profile and the current goal. */
@Entity(tableName = "setup")
data class SetupRow(
    @PrimaryKey val id: Int = 0,
    val sex: String,
    val birthEpochDay: Long,
    val heightCm: Int,
    val showBmiCategoryOnWidget: Boolean,
    val startEpochDay: Long,
    val startWeightKg: Double,
    val targetWeightKg: Double,
    val deadlineEpochDay: Long?,
    val updatedAt: Long,
)

@Dao
interface KiloDao {
    @Query("SELECT * FROM entries WHERE deleted = 0 ORDER BY epochDay")
    fun entries(): Flow<List<EntryRow>>

    @Query("SELECT * FROM entries ORDER BY epochDay")
    suspend fun allEntries(): List<EntryRow>

    @Query("SELECT * FROM entries WHERE epochDay = :epochDay")
    suspend fun entry(epochDay: Long): EntryRow?

    @Query("SELECT * FROM setup WHERE id = 0")
    suspend fun currentSetup(): SetupRow?

    @Query("SELECT * FROM setup WHERE id = 0")
    fun setup(): Flow<SetupRow?>

    @Upsert
    suspend fun upsertEntry(row: EntryRow)

    @Upsert
    suspend fun upsertSetup(row: SetupRow)

    /** Runs several statements as one transaction: all of them are stored, or none. */
    @Transaction
    suspend fun inTransaction(block: suspend () -> Unit) {
        block()
    }

    /** Applies only rows that are newer than what is stored, so a concurrent edit is never lost. */
    @Transaction
    suspend fun mergeNewer(setup: SetupRow?, entries: List<EntryRow>): Boolean {
        var changed = false
        if (setup != null && setup.updatedAt > (currentSetup()?.updatedAt ?: Long.MIN_VALUE)) {
            upsertSetup(setup)
            changed = true
        }
        entries.forEach {
            if (it.updatedAt > (entry(it.epochDay)?.updatedAt ?: Long.MIN_VALUE)) {
                upsertEntry(it)
                changed = true
            }
        }
        return changed
    }
}

@Database(
    entities = [EntryRow::class, SetupRow::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class KiloDatabase : RoomDatabase() {
    abstract fun dao(): KiloDao

    companion object {
        fun create(context: Context): KiloDatabase =
            Room.databaseBuilder<KiloDatabase>(context.applicationContext, "kilodrop.db")
                .setDriver(AndroidSQLiteDriver())
                .build()
    }
}
