// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kilodrop.R

private const val SOURCE_URL = "https://github.com/appstead/kilodrop"

/** Bundled at build time from the files in the repository root. */
private val documents = listOf("NOTICE", "LICENSE", "Apache-2.0.txt", "OFL-Manrope.txt", "OFL-Unbounded.txt")

/** The legal notices the license asks the app to show: owner, no warranty, terms and source. */
@Composable
fun LegalDialog(onClose: () -> Unit) {
    val assets = LocalContext.current.assets
    val links = LocalUriHandler.current
    // Split into paragraphs so the long texts are laid out only as they scroll into view.
    val paragraphs = remember {
        documents.flatMap { name -> assets.open("legal/$name").bufferedReader().use { it.readText() }.split("\n\n") }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding().padding(16.dp)) {
            TextButton(onClick = onClose) { Label(stringResource(R.string.legal_close), 14.sp, FontWeight.Bold) }
            LazyColumn(Modifier.weight(1f).testTag("legal"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Heading(stringResource(R.string.legal_title)) }
                item { Label(stringResource(R.string.legal_summary), 13.sp) }
                item {
                    TextButton(onClick = { links.openUri(SOURCE_URL) }) {
                        Label(stringResource(R.string.legal_source), 13.sp, FontWeight.Bold, colors.mint)
                    }
                }
                items(paragraphs) { Label(it, 10.sp, color = colors.muted, modifier = Modifier.fillMaxWidth(), family = FontFamily.Monospace) }
            }
        }
    }
}
