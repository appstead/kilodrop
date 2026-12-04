// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.kilodrop.R

/** What is set up apart from the goal and the person, at the top of "Мої дані". */
@Composable
fun SettingsSection(onBackup: () -> Unit) {
    KiloCard(Modifier.fillMaxWidth(), onClick = onBackup) {
        Label("☁️  " + stringResource(R.string.backup_title) + "  ›", weight = FontWeight.ExtraBold)
        Label(stringResource(R.string.backup_hint), 11.sp, color = colors.muted)
    }
}
