// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kilodrop.R
import app.kilodrop.domain.Diary
import app.kilodrop.domain.Format
import app.kilodrop.domain.Goal
import app.kilodrop.domain.ProgressCalculator
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.domain.dayTags
import app.kilodrop.domain.round1
import java.time.LocalDate
import java.time.YearMonth

/** A calendar of weigh-ins with the days that have tags or notes, and a search through them. */
@Composable
fun DiaryScreen(
    goal: Goal,
    entries: List<WeightEntry>,
    today: LocalDate,
    onEdit: (LocalDate) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var query by rememberSaveable { mutableStateOf("") }
    var shown by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val months = remember(goal, entries, today) { Diary.months(goal, entries, today) }
    val month = YearMonth.parse(shown).coerceIn(months)

    val series = remember(goal, entries) { ProgressCalculator.series(goal, entries) }
    val weights = remember(entries, series) { entries.associate { it.date to it.weightKg } + series.associate { it.date to it.weightKg } }
    // Against the previous weigh-in, as in the history on the main screen.
    val changes = remember(series) { series.zipWithNext().associate { (a, b) -> b.date to round1(b.weightKg - a.weightKg) } }
    val described = remember(entries) { Diary.described(entries) }
    val tagNames = Tag.entries.associateWith { stringResource(it.label) }
    val searching = query.isNotBlank()
    val days = if (searching) Diary.search(entries, query, tagNames::getValue) else described.filter { YearMonth.from(it.date) == month }
    val streak = remember(goal, entries, today) { ProgressCalculator.calculate(goal, entries, today).streakDays }

    LazyColumn(
        Modifier.fillMaxSize().testTag("diary"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { Heading(stringResource(R.string.diary_title), Modifier.padding(horizontal = 8.dp)) }
        if (streak >= 2) {
            item { Streak(streak) }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(50) },
                label = { Text(stringResource(R.string.diary_search)) },
                modifier = Modifier.fillMaxWidth().testTag("search"),
                singleLine = true,
                trailingIcon = if (query.isEmpty()) null else {
                    {
                        val clear = stringResource(R.string.diary_clear)
                        IconButton(onClick = { query = "" }) { KiloIcon(R.drawable.ic_close, colors.muted, description = clear) }
                    }
                },
            )
        }
        if (!searching) {
            item {
                Calendar(
                    month, months, today, goal.startDate, weights, changes, described.mapTo(HashSet()) { it.date },
                    onMonth = { shown = it.toString() }, onDay = onEdit,
                )
            }
        }
        item {
            Label(
                if (searching) stringResource(R.string.diary_found, days.size) else stringResource(R.string.diary_month_entries),
                15.sp, FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp, top = 8.dp),
            )
        }
        if (days.isEmpty()) {
            item {
                Label(
                    stringResource(if (searching) R.string.diary_nothing else R.string.diary_month_empty),
                    color = colors.muted, modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
        items(days, key = { it.date.toEpochDay() }) { entry ->
            DayCard(entry, changes[entry.date], today) { onEdit(entry.date) }
        }
    }
}

@Composable
private fun Calendar(
    month: YearMonth,
    months: ClosedRange<YearMonth>,
    today: LocalDate,
    start: LocalDate,
    weights: Map<LocalDate, Double>,
    changes: Map<LocalDate, Double>,
    described: Set<LocalDate>,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    val names = stringArrayResource(R.array.months)
    KiloCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MonthButton("‹", stringResource(R.string.diary_previous_month), month > months.start) { onMonth(month.minusMonths(1)) }
            Label(
                "${names[month.monthValue - 1]} ${month.year}", 15.sp, FontWeight.ExtraBold,
                modifier = Modifier.weight(1f), align = TextAlign.Center,
            )
            MonthButton("›", stringResource(R.string.diary_next_month), month < months.endInclusive) { onMonth(month.plusMonths(1)) }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            stringArrayResource(R.array.weekdays).forEach {
                Label(it, 10.sp, FontWeight.Bold, colors.muted, Modifier.weight(1f), align = TextAlign.Center)
            }
        }
        Diary.monthGrid(month).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    if (date == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val weighed = date in weights
                        val change = changes[date]
                        val fill = when {
                            !weighed -> Color.Transparent
                            change == null || change == 0.0 -> colors.card2
                            change < 0 -> colors.mintSoft
                            else -> colors.up.copy(alpha = 0.28f)
                        }
                        // A day before the start or in the future has nothing to open or to add.
                        val open = weighed || date in start..today
                        val shape = RoundedCornerShape(10.dp)
                        var cell = Modifier.weight(1f).aspectRatio(1f).padding(2.dp).clip(shape).background(fill)
                        if (date == today) cell = cell.border(1.5.dp, colors.mint, shape)
                        Column(
                            cell.clickable(enabled = open) { onDay(date) }.testTag("cell-$date"),
                            Arrangement.Center, Alignment.CenterHorizontally,
                        ) {
                            Label(date.dayOfMonth.toString(), 12.sp, FontWeight.Bold, if (open) colors.text else colors.muted)
                            Box(Modifier.size(4.dp).clip(CircleShape).background(if (date in described) colors.goal else Color.Transparent))
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Label(stringResource(R.string.diary_legend), 10.sp, color = colors.muted, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun MonthButton(text: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Label(text, 22.sp, color = if (enabled) colors.text else colors.line) }
}

@Composable
private fun DayCard(entry: WeightEntry, change: Double?, today: LocalDate, onClick: () -> Unit) {
    KiloCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Label(Format.mediumDate(entry.date, today), weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Label(stringResource(R.string.value_kg, Format.kg(entry.weightKg)), weight = FontWeight.ExtraBold)
            change?.let { Label(Format.change(it), 11.sp, FontWeight.Bold, if (it > 0) colors.up else colors.mint) }
        }
        if (entry.dayTags.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                entry.dayTags.forEach { tag ->
                    IconText(tag.icon, tag.tint) { Label(tag.title(), 11.sp, FontWeight.Bold) }
                }
            }
        }
        if (entry.note.isNotEmpty()) Label(entry.note, 11.sp, color = colors.muted, modifier = Modifier.padding(top = 4.dp))
    }
}
