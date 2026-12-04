// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.kilodrop.R
import app.kilodrop.sync.SyncProblem
import app.kilodrop.sync.SyncStatus
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

@Composable
fun BackupRoute(onBack: () -> Unit, model: BackupViewModel = viewModel()) {
    val status by model.status.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) model.onConsent(it.data) else model.onConsentCancelled()
    }
    LaunchedEffect(model) {
        model.consentRequests.collect { consent.launch(IntentSenderRequest.Builder(it).build()) }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(model::export)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::restore) }

    BackupScreen(
        status, busy, message, onBack,
        onSync = model::syncWithDrive,
        onDisconnect = model::disconnect,
        onExport = { export.launch("kilodrop-${LocalDate.now()}.json") },
        // Drive and some file managers report JSON files with a generic type.
        onRestore = { restore.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
    )
}

@Composable
fun BackupScreen(
    status: SyncStatus,
    busy: Boolean,
    message: Int?,
    onBack: () -> Unit,
    onSync: () -> Unit,
    onDisconnect: () -> Unit,
    onExport: () -> Unit,
    onRestore: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(10.dp)) {
        TextButton(onClick = onBack) { Label("‹ " + stringResource(R.string.back), 14.sp, FontWeight.Bold) }
        Heading(stringResource(R.string.backup_title), Modifier.padding(start = 8.dp))

        KiloCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("Google Drive", 16.sp, FontWeight.ExtraBold)
                Label(stringResource(R.string.drive_explainer), 12.sp, color = colors.muted)
                if (status.enabled) {
                    val last = status.lastSync?.let {
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.forLanguageTag("uk")).format(Date(it))
                    }
                    Label(
                        last?.let { stringResource(R.string.drive_last_sync, it) } ?: stringResource(R.string.drive_on),
                        12.sp, FontWeight.Bold, colors.mint,
                    )
                    when (status.problem) {
                        SyncProblem.NEEDS_LOGIN -> Label(stringResource(R.string.sync_needs_login), 12.sp, FontWeight.Bold, colors.goal)
                        SyncProblem.FAILED -> Label(stringResource(R.string.drive_last_failed), 12.sp, FontWeight.Bold, colors.goal)
                        SyncProblem.NONE -> Unit
                    }
                }
                PrimaryButton(
                    stringResource(if (status.enabled) R.string.drive_sync_now else R.string.drive_connect),
                    onSync, enabled = !busy,
                )
                if (status.enabled) {
                    TextButton(onClick = onDisconnect, enabled = !busy) {
                        Label(stringResource(R.string.drive_disconnect), 13.sp, FontWeight.Bold, colors.muted)
                    }
                }
            }
        }

        KiloCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(stringResource(R.string.file_title), 16.sp, FontWeight.ExtraBold)
                Label(stringResource(R.string.file_explainer), 12.sp, color = colors.muted)
                OutlinedButton(onExport, Modifier.fillMaxWidth(), enabled = !busy) {
                    Label(stringResource(R.string.file_export), 13.sp, FontWeight.Bold)
                }
                OutlinedButton(onRestore, Modifier.fillMaxWidth(), enabled = !busy) {
                    Label(stringResource(R.string.file_restore), 13.sp, FontWeight.Bold)
                }
            }
        }

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Label(stringResource(it), 13.sp, FontWeight.Bold, modifier = Modifier.padding(8.dp)) }
        VersionLabel()
    }
}
