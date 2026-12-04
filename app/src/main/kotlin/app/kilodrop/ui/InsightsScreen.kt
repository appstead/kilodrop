// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kilodrop.R
import app.kilodrop.domain.Format
import app.kilodrop.domain.Goal
import app.kilodrop.domain.InsightsCalculator
import app.kilodrop.domain.TagEffect
import app.kilodrop.domain.WeightEntry
import kotlin.math.abs

/** What tends to happen to the weight after days with each tag. */
@Composable
fun InsightsScreen(goal: Goal, entries: List<WeightEntry>, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val insights = remember(goal, entries) { InsightsCalculator.calculate(goal, entries) }
    // All bars share one scale, so their lengths can be compared.
    val largest = (insights.pushingUp + insights.helping + insights.noEffect).maxOfOrNull { abs(it.averageChangeKg) } ?: 0.0

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("insights").padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Heading(stringResource(R.string.insights_title), Modifier.padding(horizontal = 8.dp))
        Label(stringResource(R.string.insights_subtitle), 12.sp, color = colors.muted, modifier = Modifier.padding(horizontal = 8.dp))
        if (insights.isEmpty) {
            KiloCard(Modifier.fillMaxWidth()) {
                Label(stringResource(R.string.insights_empty, InsightsCalculator.MIN_MORNINGS))
            }
        }
        insights.untaggedAverageKg?.let {
            KiloCard(Modifier.fillMaxWidth(), color = colors.card2) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Label(stringResource(R.string.insights_untagged), modifier = Modifier.weight(1f))
                    Label(stringResource(R.string.value_kg, Format.signed(it)), weight = FontWeight.ExtraBold)
                }
            }
        }
        Section(R.string.insights_up, insights.pushingUp, largest, colors.up)
        Section(R.string.insights_helps, insights.helping, largest, colors.mint)
        Section(R.string.insights_no_effect, insights.noEffect, largest, colors.muted)
        if (insights.tooFew.isNotEmpty()) {
            SectionTitle(R.string.insights_too_few)
            KiloCard(Modifier.fillMaxWidth()) {
                insights.tooFew.forEach {
                    IconText(it.tag.icon, it.tag.tint, Modifier.padding(vertical = 3.dp)) {
                        Label(
                            stringResource(R.string.insights_progress, it.tag.title(), it.mornings, InsightsCalculator.MIN_MORNINGS),
                            12.sp, color = colors.muted,
                        )
                    }
                }
            }
        }
        Label(stringResource(R.string.insights_how), 11.sp, color = colors.muted, modifier = Modifier.padding(8.dp))
    }
}

@Composable
private fun SectionTitle(title: Int) =
    Label(stringResource(title), 15.sp, FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp, top = 8.dp))

@Composable
private fun Section(title: Int, effects: List<TagEffect>, largest: Double, color: Color) {
    if (effects.isEmpty()) return
    SectionTitle(title)
    effects.forEach { effect ->
        KiloCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconBadge(effect.tag.icon, effect.tag.tint)
                Column(Modifier.weight(1f)) {
                    Label(effect.tag.title(), weight = FontWeight.ExtraBold)
                    Label(stringResource(R.string.insights_mornings, effect.mornings), 10.sp, color = colors.muted)
                }
                Box(Modifier.width(90.dp).height(6.dp).clip(CircleShape).background(colors.card2)) {
                    val share = if (largest > 0) (abs(effect.averageChangeKg) / largest).toFloat() else 0f
                    Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(color))
                }
                Label(
                    stringResource(R.string.value_kg, Format.signed(effect.averageChangeKg)), 12.sp, FontWeight.ExtraBold, color,
                    Modifier.width(60.dp), align = TextAlign.End,
                )
            }
        }
    }
}
