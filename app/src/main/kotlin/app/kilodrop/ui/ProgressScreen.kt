// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kilodrop.R
import app.kilodrop.chart.ChartModel
import app.kilodrop.domain.Bmi
import app.kilodrop.domain.Format
import app.kilodrop.domain.Point
import app.kilodrop.domain.ProgressCalculator
import app.kilodrop.domain.Setup
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.domain.round1
import java.time.LocalDate

enum class ChartRange(val days: Long?, val title: Int) {
    WEEK(7, R.string.range_week),
    MONTH(30, R.string.range_month),
    ALL(null, R.string.range_all),
}

/** Tags worth pinning on the chart: the ones that usually explain a jump. */
private val chartTags = listOf(Tag.PARTY, Tag.PIZZA, Tag.ALCOHOL)

@Composable
fun ProgressScreen(
    setup: Setup,
    entries: List<WeightEntry>,
    today: LocalDate,
    onAdd: () -> Unit,
    onEdit: (LocalDate) -> Unit,
    onBody: () -> Unit,
    onData: () -> Unit,
    onDays: () -> Unit,
    onBackup: () -> Unit,
) {
    val goal = setup.goal
    val progress = remember(goal, entries, today) { ProgressCalculator.calculate(goal, entries, today) }
    val series = remember(goal, entries) { ProgressCalculator.series(goal, entries) }
    var range by rememberSaveable { mutableStateOf(ChartRange.ALL) }
    val visible: List<Point> = range.days?.let { days ->
        series.filter { it.date > today.minusDays(days) }.ifEmpty { listOf(series.last()) }
    } ?: series
    val marks = entries.mapNotNull { e -> chartTags.firstOrNull { it in e.tags }?.let { e.date to it.emoji } }.toMap()
    val history = remember(goal, entries) {
        val previous = series.zipWithNext().associate { (a, b) -> b.date to a.weightKg }
        entries.sortedByDescending { it.date }.map { it to previous[it.date]?.let { p -> round1(it.weightKg - p) } }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).testTag("progress"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Heading(stringResource(R.string.progress))
                    val bmi = Bmi.value(progress.current.weightKg, setup.profile.heightCm)
                    val adult = setup.profile.age(today).years >= Bmi.ADULT_AGE
                    Pill(
                        stringResource(R.string.bmi_chip, Format.kg(bmi)),
                        if (adult) colorResource(Bmi.category(bmi).colorRes) else colors.muted,
                        Modifier.clip(CircleShape).clickable(onClick = onBody),
                    )
                }
            }
            if (progress.streakDays >= 2) {
                item { Label(stringResource(R.string.streak, progress.streakDays), 12.sp, FontWeight.Bold, colors.goal, Modifier.padding(start = 8.dp)) }
            }
            item { Segmented(ChartRange.entries.map { it to stringResource(it.title) }, range, { range = it }) }
            item {
                KiloCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Heading(stringResource(R.string.value_kg, Format.kg(progress.current.weightKg)), size = 22.sp)
                        Label(
                            stringResource(R.string.since_start, Format.signed(-progress.lostKg)), 11.sp, FontWeight.Bold,
                            if (progress.lostKg >= 0) colors.mint else colors.up,
                        )
                    }
                    ChartView(
                        ChartModel(visible, goal.targetWeightKg, stringResource(R.string.goal_line, Format.kg(goal.targetWeightKg)), marks),
                        180.dp, Modifier.padding(vertical = 8.dp), showDots = true,
                    )
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Label(Format.shortDate(visible.first().date, today), 10.sp, color = colors.muted)
                        Label(dateOrToday(visible.last().date, today), 10.sp, color = colors.muted)
                    }
                    ProgressBar(progress.fraction, Modifier.padding(top = 10.dp, bottom = 4.dp))
                }
            }
            item {
                // Always visible: this is also the way to move the start into the past.
                val missing = ProgressCalculator.missingDays(goal, entries, today)
                KiloCard(Modifier.fillMaxWidth(), color = colors.card2, onClick = onDays) {
                    Label(
                        "🗓️  " + (if (missing > 0) stringResource(R.string.fill_missing, missing) else stringResource(R.string.start_and_days)) + "  ›",
                        weight = FontWeight.ExtraBold,
                    )
                    Label(
                        stringResource(R.string.start_summary, Format.longDate(goal.startDate), Format.kg(goal.startWeightKg)),
                        11.sp, color = colors.muted, modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (progress.reached) {
                item {
                    KiloCard(Modifier.fillMaxWidth(), color = colors.mintSoft) {
                        Heading(stringResource(R.string.reached_title), size = 18.sp)
                        Label(stringResource(R.string.since_start, Format.signed(-progress.lostKg)))
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard(stringResource(R.string.lost), stringResource(R.string.value_kg, Format.kg(progress.lostKg)), Modifier.weight(1f), colors.mint)
                    StatCard(stringResource(R.string.remaining), stringResource(R.string.value_kg, Format.kg(progress.remainingKg)), Modifier.weight(1f), colors.goal)
                }
            }
            item {
                val few = stringResource(R.string.not_enough_data)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard(
                        stringResource(R.string.weekly_rate),
                        progress.weeklyRateKg?.let { stringResource(R.string.value_kg, Format.signed(it)) } ?: few,
                        Modifier.weight(1f),
                    )
                    StatCard(stringResource(R.string.forecast), progress.forecast?.let { "~" + Format.shortDate(it, today) } ?: "—", Modifier.weight(1f))
                }
            }
            item { Label(stringResource(R.string.history), 15.sp, FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp, top = 8.dp)) }
            if (history.isEmpty()) {
                item { Label(stringResource(R.string.history_empty), color = colors.muted, modifier = Modifier.padding(horizontal = 8.dp)) }
            }
            items(history, key = { it.first.date.toEpochDay() }) { (entry, change) ->
                HistoryRow(entry, change, today) { onEdit(entry.date) }
            }
        }
        BottomBar(onAdd, onBody, onData, onBackup)
    }
}

@Composable
private fun dateOrToday(date: LocalDate, today: LocalDate): String =
    if (date == today) stringResource(R.string.today) else Format.shortDate(date, today)

@Composable
private fun HistoryRow(entry: WeightEntry, change: Double?, today: LocalDate, onClick: () -> Unit) {
    KiloCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Label(if (entry.date == today) stringResource(R.string.today).replaceFirstChar(Char::uppercase) else Format.mediumDate(entry.date, today))
            Label(entry.tags.sorted().joinToString("") { it.emoji }, 12.sp, modifier = Modifier.weight(1f))
            Label(stringResource(R.string.value_kg, Format.kg(entry.weightKg)), weight = FontWeight.ExtraBold)
            change?.let { Label(Format.change(it), 11.sp, FontWeight.Bold, if (it > 0) colors.up else colors.mint) }
        }
        if (entry.customTags.isNotEmpty()) {
            Label(entry.customTags.sorted().joinToString(" · "), 11.sp, FontWeight.Bold, colors.mint, Modifier.padding(top = 4.dp))
        }
        if (entry.note.isNotEmpty()) Label(entry.note, 11.sp, color = colors.muted, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun BottomBar(onAdd: () -> Unit, onBody: () -> Unit, onData: () -> Unit, onBackup: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(colors.card).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BarItem("📉", R.string.progress, {}, Modifier.weight(1f), selected = true)
        BarItem("⚖️", R.string.bmi_short, onBody, Modifier.weight(1f))
        val add = stringResource(R.string.add_weight)
        Box(
            Modifier.padding(horizontal = 8.dp).size(60.dp).clip(CircleShape).background(colors.mint).clickable(onClick = onAdd)
                .semantics { contentDescription = add },
            contentAlignment = Alignment.Center,
        ) { Label("+", 32.sp, FontWeight.Medium, colors.onMint) }
        BarItem("⚙️", R.string.data_short, onData, Modifier.weight(1f))
        BarItem("☁️", R.string.backup_short, onBackup, Modifier.weight(1f))
    }
}

@Composable
private fun BarItem(emoji: String, title: Int, onClick: () -> Unit, modifier: Modifier, selected: Boolean = false) {
    Column(modifier.clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(emoji, 18.sp)
        Label(
            stringResource(title), 11.sp, if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            if (selected) colors.mint else colors.muted,
        )
    }
}
