// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The quick weigh-in opened by the widget, because widgets cannot contain text fields. */
class EntryActivity : ComponentActivity() {
    private val model: KiloViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KiloTheme {
                val state by model.state.collectAsStateWithLifecycle()
                val today = rememberToday()
                val loaded = state ?: return@KiloTheme
                val setup = loaded.setup
                if (setup == null) {
                    LaunchedEffect(Unit) {
                        startActivity(Intent(this@EntryActivity, MainActivity::class.java))
                        finish()
                    }
                } else {
                    EntrySheet(
                        setup.goal, loaded.entries, today, today,
                        onSave = { model.saveEntry(it); finish() },
                        onDelete = { model.deleteEntry(it); finish() },
                        onDismiss = { finish() },
                    )
                }
            }
        }
    }
}
