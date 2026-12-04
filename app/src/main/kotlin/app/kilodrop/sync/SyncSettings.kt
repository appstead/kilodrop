// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.sync

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class SyncProblem { NONE, NEEDS_LOGIN, FAILED }

data class SyncStatus(val enabled: Boolean, val lastSync: Long?, val problem: SyncProblem)

class SyncSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("drive-sync", Context.MODE_PRIVATE)

    val current: SyncStatus
        get() = SyncStatus(
            enabled = prefs.getBoolean(ENABLED, false),
            lastSync = prefs.getLong(LAST, 0).takeIf { it > 0 },
            problem = SyncProblem.valueOf(prefs.getString(PROBLEM, null) ?: SyncProblem.NONE.name),
        )

    val status: Flow<SyncStatus> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(current) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(current)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(ENABLED, enabled).putString(PROBLEM, SyncProblem.NONE.name).apply()
    }

    fun succeeded(at: Long) {
        prefs.edit().putLong(LAST, at).putString(PROBLEM, SyncProblem.NONE.name).apply()
    }

    fun failed(problem: SyncProblem) {
        prefs.edit().putString(PROBLEM, problem.name).apply()
    }

    private companion object {
        const val ENABLED = "enabled"
        const val LAST = "lastSync"
        const val PROBLEM = "problem"
    }
}
