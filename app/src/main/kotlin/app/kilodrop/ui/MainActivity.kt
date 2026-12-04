// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kilodrop.reminder.Reminders
import app.kilodrop.sync.DriveSync

class MainActivity : ComponentActivity() {
    private val model: KiloViewModel by viewModels()
    private var screen by mutableStateOf(Screen.PROGRESS)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Opening the app is a good moment to pick up changes from another phone.
        if (savedInstanceState == null) {
            DriveSync.onAppOpened(this)
            Reminders.onAppOpened(this)
        }
        screen = savedInstanceState?.getString(STATE_SCREEN)?.let(Screen::valueOf) ?: requested(intent)
        setContent {
            KiloTheme {
                val state by model.state.collectAsStateWithLifecycle()
                KiloApp(
                    state, rememberToday(), model, screen, { screen = it },
                    backup = { BackupRoute(it) }, settings = { SettingsRoute(it) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        screen = requested(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_SCREEN, screen.name)
    }

    private fun requested(intent: Intent): Screen =
        if (intent.action == ACTION_BODY) Screen.BODY else Screen.PROGRESS

    companion object {
        const val ACTION_BODY = "app.kilodrop.action.BODY"
        private const val STATE_SCREEN = "screen"
    }
}
