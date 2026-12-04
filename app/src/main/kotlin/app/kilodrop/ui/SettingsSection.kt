// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kilodrop.KiloDropApp
import app.kilodrop.R
import app.kilodrop.data.AppSettings
import app.kilodrop.data.DeviceSettings
import app.kilodrop.reminder.Reminders
import app.kilodrop.widget.KiloDropWidget
import java.time.LocalTime
import kotlinx.coroutines.launch

/** [SettingsSection] wired to this phone: stored choices, the notification permission, the schedule. */
@Composable
fun SettingsRoute(onBackup: () -> Unit) {
    val context = LocalContext.current
    val store = remember { AppSettings(context) }
    val settings by store.changes.collectAsStateWithLifecycle(store.current)
    var canNotify by remember { mutableStateOf(Reminders.canNotify(context)) }
    var refused by rememberSaveable { mutableStateOf(false) }
    // The user may have changed the permission in the system settings meanwhile.
    LifecycleResumeEffect(Unit) {
        canNotify = Reminders.canNotify(context)
        onPauseOrDispose { }
    }

    fun remind(on: Boolean, at: LocalTime) {
        store.setReminder(on, at)
        Reminders.apply(context)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = Reminders.canNotify(context)
        refused = !granted
        if (granted) remind(true, store.current.reminderAt)
    }

    SettingsSection(
        settings,
        notificationsBlocked = !canNotify && (settings.reminderOn || refused),
        onBackup = onBackup,
        onReminder = { on ->
            canNotify = Reminders.canNotify(context)
            when {
                !on || canNotify -> remind(on, settings.reminderAt)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> refused = true
            }
        },
        onReminderTime = { remind(settings.reminderOn, it) },
        onPrivateWidget = { on ->
            store.setPrivateWidget(on)
            val app = context.applicationContext as KiloDropApp
            app.scope.launch { KiloDropWidget().updateAll(app) }
        },
        onNotificationSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        },
    )
}

/** What is set up apart from the goal and the person, at the top of "Мої дані". Applies at once. */
@Composable
fun SettingsSection(
    settings: DeviceSettings,
    notificationsBlocked: Boolean,
    onBackup: () -> Unit,
    onReminder: (Boolean) -> Unit,
    onReminderTime: (LocalTime) -> Unit,
    onNotificationSettings: () -> Unit,
    onPrivateWidget: (Boolean) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KiloCard(Modifier.fillMaxWidth(), onClick = onBackup) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(R.drawable.ic_cloud, colors.aqua)
                Column(Modifier.weight(1f)) {
                    Label(stringResource(R.string.backup_title) + "  ›", weight = FontWeight.ExtraBold)
                    Label(stringResource(R.string.backup_hint), 11.sp, color = colors.muted)
                }
            }
        }
        KiloCard(Modifier.fillMaxWidth()) {
            SwitchRow(R.drawable.ic_bell, colors.goal, R.string.reminder_setting, settings.reminderOn, onReminder, "reminder")
            Label(stringResource(R.string.reminder_hint), 11.sp, color = colors.muted)
            if (settings.reminderOn) {
                Label(
                    stringResource(R.string.reminder_time, settings.reminderAt.toString()), 14.sp, FontWeight.ExtraBold, colors.mint,
                    Modifier.fillMaxWidth().clickable { picking = true }.padding(vertical = 10.dp),
                )
            }
            if (notificationsBlocked) {
                Label(stringResource(R.string.reminder_blocked), 12.sp, FontWeight.Bold, colors.goal, Modifier.padding(top = 6.dp))
                TextButton(onClick = onNotificationSettings) {
                    Label(stringResource(R.string.reminder_open_settings), 13.sp, FontWeight.Bold, colors.mint)
                }
            }
        }
        KiloCard(Modifier.fillMaxWidth()) {
            SwitchRow(R.drawable.ic_eye_off, colors.mint, R.string.private_widget, settings.privateWidget, onPrivateWidget, "private")
            Label(stringResource(R.string.private_widget_hint), 11.sp, color = colors.muted)
        }
    }
    if (picking) TimeDialog(settings.reminderAt, onReminderTime) { picking = false }
}

@Composable
private fun SwitchRow(icon: Int, tint: Color, title: Int, checked: Boolean, onChange: (Boolean) -> Unit, tag: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconBadge(icon, tint)
        Label(stringResource(title), weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        Switch(checked, onChange, Modifier.testTag(tag))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onPick(LocalTime.of(state.hour, state.minute)); onDismiss() }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.reminder_time_title)) },
        text = { TimeInput(state) },
    )
}
