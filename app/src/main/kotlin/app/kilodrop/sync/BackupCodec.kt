// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.sync

import app.kilodrop.domain.CustomTags
import app.kilodrop.domain.Goal
import app.kilodrop.domain.Limits
import app.kilodrop.domain.Profile
import app.kilodrop.domain.Setup
import app.kilodrop.domain.Sex
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

class BackupFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The JSON file written to Google Drive and to exported backups. */
object BackupCodec {
    private const val APP = "KiloDrop"
    /** 2 added the user's own tags. Older files are still read. */
    const val VERSION = 2

    fun encode(snapshot: Snapshot): String {
        val root = JSONObject().put("app", APP).put("version", VERSION)
        snapshot.setup?.let { record ->
            val (profile, goal) = record.setup
            root.put(
                "setup",
                JSONObject()
                    .put("updatedAt", record.updatedAt)
                    .put("sex", profile.sex.name)
                    .put("birthDate", profile.birthDate.toString())
                    .put("heightCm", profile.heightCm)
                    .put("showBmiCategoryOnWidget", profile.showBmiCategoryOnWidget)
                    .put("startDate", goal.startDate.toString())
                    .put("startWeightKg", goal.startWeightKg)
                    .put("targetWeightKg", goal.targetWeightKg)
                    .put("deadline", goal.deadline?.toString()),
            )
        }
        val entries = JSONArray()
        snapshot.entries.forEach { record ->
            val json = JSONObject().put("date", record.date.toString()).put("updatedAt", record.updatedAt)
            val entry = record.entry
            if (entry == null) {
                json.put("deleted", true)
            } else {
                json.put("weightKg", entry.weightKg)
                    .put("tags", JSONArray(entry.tags.sorted().map { it.name }))
                    .put("customTags", JSONArray(entry.customTags.sorted()))
                    .put("note", entry.note)
            }
            entries.put(json)
        }
        return root.put("entries", entries).toString(2)
    }

    /** Throws [BackupFormatException] for anything that must not be merged or overwritten. */
    fun decode(text: String): Snapshot = try {
        val root = JSONObject(text)
        if (root.optString("app") != APP) throw BackupFormatException("Not a KiloDrop backup")
        val version = root.getInt("version")
        if (version > VERSION) throw BackupFormatException("Backup was made by a newer app version")
        val setup = root.optJSONObject("setup")?.let(::setup)
        val array = root.getJSONArray("entries")
        Snapshot(setup, (0 until array.length()).map { entry(array.getJSONObject(it)) })
    } catch (e: BackupFormatException) {
        throw e
    } catch (e: Exception) {
        throw BackupFormatException("Damaged backup", e)
    }

    private fun setup(json: JSONObject) = SetupRecord(
        Setup(
            Profile(
                Sex.valueOf(json.getString("sex")),
                LocalDate.parse(json.getString("birthDate")),
                json.getInt("heightCm").also { require(it in Limits.heightCm) },
                json.optBoolean("showBmiCategoryOnWidget", true),
            ),
            Goal(
                LocalDate.parse(json.getString("startDate")),
                weight(json, "startWeightKg"),
                weight(json, "targetWeightKg"),
                if (json.isNull("deadline")) null else LocalDate.parse(json.getString("deadline")),
            ),
        ),
        json.getLong("updatedAt"),
    )

    private fun entry(json: JSONObject): EntryRecord {
        val date = LocalDate.parse(json.getString("date"))
        val updatedAt = json.getLong("updatedAt")
        if (json.optBoolean("deleted")) return EntryRecord(date, null, updatedAt)
        val names = strings(json, "tags")
        val tags = Tag.entries.filter { it.name in names }.toSet()
        val custom = strings(json, "customTags").mapNotNull(CustomTags::clean).toSet()
        val entry = WeightEntry(date, weight(json, "weightKg"), tags, json.optString("note"), custom)
        return EntryRecord(date, entry, updatedAt)
    }

    private fun strings(json: JSONObject, key: String): List<String> =
        json.optJSONArray(key)?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty()

    private fun weight(json: JSONObject, key: String): Double =
        json.getDouble(key).also { require(it in Limits.weightKg) { "$key out of range" } }
}
