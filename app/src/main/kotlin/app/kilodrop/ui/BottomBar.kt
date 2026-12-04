// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kilodrop.R

/** The tabs of the main screens, with the weigh-in button in the middle. */
@Composable
fun BottomBar(current: Screen, onScreen: (Screen) -> Unit, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(colors.card).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Tab("📉", R.string.progress, Screen.PROGRESS, current, onScreen)
        Tab("📔", R.string.diary_title, Screen.DIARY, current, onScreen)
        val add = stringResource(R.string.add_weight)
        Box(
            Modifier.padding(horizontal = 6.dp).size(60.dp).clip(CircleShape).background(colors.mint).clickable(onClick = onAdd)
                .semantics { contentDescription = add },
            contentAlignment = Alignment.Center,
        ) { Label("+", 32.sp, FontWeight.Medium, colors.onMint) }
        Tab("🔍", R.string.insights_title, Screen.INSIGHTS, current, onScreen)
        Tab("⚙️", R.string.data_short, Screen.DATA, current, onScreen)
    }
}

@Composable
private fun RowScope.Tab(emoji: String, title: Int, screen: Screen, current: Screen, onScreen: (Screen) -> Unit) {
    val selected = screen == current
    Column(
        Modifier.weight(1f).clickable(enabled = !selected) { onScreen(screen) }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Label(emoji, 18.sp)
        Label(
            stringResource(title), 11.sp, if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            if (selected) colors.mint else colors.muted,
        )
    }
}
