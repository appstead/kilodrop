// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.data

import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** What [read] returns now and again after every change of these preferences. */
fun <T> SharedPreferences.observe(read: () -> T): Flow<T> = callbackFlow {
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
    registerOnSharedPreferenceChangeListener(listener)
    trySend(read())
    awaitClose { unregisterOnSharedPreferenceChangeListener(listener) }
}
