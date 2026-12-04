// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kilodrop.R
import app.kilodrop.domain.Format
import app.kilodrop.domain.Goal
import app.kilodrop.domain.WeightEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The start date and every day from it to today in one list, for typing in a history kept
 * elsewhere. Only days that were actually typed are saved; nothing is guessed for the others.
 *
 * @param onSave receives the goal when its start date or start weight changed, and the days.
 */
@Composable
fun DaysScreen(
    goal: Goal,
    entries: List<WeightEntry>,
    today: LocalDate,
    onSave: (Goal?, List<WeightEntry>) -> Unit,
    onBack: () -> Unit,
) {
    var startDay by rememberSaveable { mutableLongStateOf(goal.startDate.toEpochDay()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val startDate = LocalDate.ofEpochDay(startDay)
    // Remembered: with years of history these are too big to rebuild on every keystroke.
    val byDate = remember(entries) { entries.associateBy { it.date } }
    val days = remember(startDate, today) {
        (0..ChronoUnit.DAYS.between(startDate, today).coerceAtLeast(0)).map { startDate.plusDays(it) }
    }
    fun stored(date: LocalDate): Double? = if (date == goal.startDate) goal.startWeightKg else byDate[date]?.weightKg

    // Typed text by epoch day. Replaced on every change so it survives rotation.
    var drafts by rememberSaveable { mutableStateOf(HashMap<Long, String>()) }
    fun text(date: LocalDate): String = drafts[date.toEpochDay()] ?: stored(date)?.let(Format::kg).orEmpty()

    val startKg = Format.parseWeight(text(startDate))
    val startChanged = startDate != goal.startDate || startKg != goal.startWeightKg
    val newGoal = if (startChanged && startKg != null && startKg > goal.targetWeightKg) {
        goal.copy(startDate = startDate, startWeightKg = startKg, deadline = goal.deadline?.takeIf { it > startDate })
    } else null
    val changes = drafts.mapNotNull { (day, typed) ->
        val date = LocalDate.ofEpochDay(day)
        val weight = Format.parseWeight(typed) ?: return@mapNotNull null
        if (date <= startDate || weight == stored(date)) null
        else byDate[date]?.copy(weightKg = weight) ?: WeightEntry(date, weight)
    }.sortedBy { it.date }
    val invalid = drafts.any { (day, typed) -> day >= startDay && typed.isNotBlank() && Format.parseWeight(typed) == null }
    val count = changes.size + if (newGoal != null) 1 else 0
    // A new start needs its weight, and one above the target.
    val startReady = !startChanged || newGoal != null

    var leaving by rememberSaveable { mutableStateOf(false) }
    val leave = { if (count == 0 && !startChanged) onBack() else leaving = true }
    BackHandler { leave() }

    // Open at the first gap, which is where typing continues. A new start date starts over.
    val firstGap = remember(startDay) { days.indexOfFirst { stored(it) == null } }
    val list = key(startDay) { rememberLazyListState(initialFirstVisibleItemIndex = (firstGap - 2).coerceAtLeast(0)) }
    val focus = LocalFocusManager.current

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            TextButton(onClick = leave) { Label("‹ " + stringResource(R.string.back), 14.sp, FontWeight.Bold) }
            Heading(stringResource(R.string.days_title), Modifier.padding(horizontal = 8.dp))
            Label(stringResource(R.string.days_subtitle), 12.sp, color = colors.muted, modifier = Modifier.padding(8.dp))
            DateCard(stringResource(R.string.start_date_change), Format.longDate(startDate), { picking = true })
            if (startKg == null) {
                Label(stringResource(R.string.days_start_needed, Format.longDate(startDate)), 12.sp, FontWeight.Bold, colors.goal, Modifier.padding(8.dp))
            } else if (startKg <= goal.targetWeightKg) {
                Label(stringResource(R.string.target_not_lower), 12.sp, FontWeight.Bold, colors.up, Modifier.padding(8.dp))
            }
        }
        LazyColumn(
            Modifier.weight(1f).testTag("days"),
            state = list,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(days, key = { it.toEpochDay() }) { date ->
                val day = date.toEpochDay()
                val text = text(date)
                val wrong = text.isNotBlank() && Format.parseWeight(text) == null
                KiloCard(Modifier.fillMaxWidth(), border = colors.goal.takeIf { date == startDate }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Label(if (date == today) stringResource(R.string.today).replaceFirstChar(Char::uppercase) else Format.mediumDate(date, today))
                            val mark = if (date == startDate) stringResource(R.string.days_start) else ""
                            val tags = byDate[date]?.tags.orEmpty()
                            if (mark.isNotEmpty() || tags.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (mark.isNotEmpty()) Label(mark, 11.sp, FontWeight.Bold, colors.goal)
                                    TagIcons(tags)
                                }
                            }
                        }
                        val shape = RoundedCornerShape(12.dp)
                        val style = TextStyle(
                            color = if (wrong) colors.up else colors.text, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, fontFamily = Manrope, textAlign = TextAlign.Center,
                        )
                        BasicTextField(
                            value = text,
                            onValueChange = { new -> drafts = HashMap(drafts).apply { put(day, new.take(5)) } },
                            modifier = Modifier.width(96.dp).clip(shape).background(colors.card2)
                                .border(1.dp, if (wrong) colors.up else colors.card2, shape)
                                .padding(vertical = 10.dp).testTag("day-$date"),
                            textStyle = style,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                            cursorBrush = SolidColor(colors.mint),
                            decorationBox = { field ->
                                if (text.isEmpty()) Text("—", Modifier.fillMaxWidth(), style = style.copy(color = colors.muted))
                                field()
                            },
                        )
                        Label(stringResource(R.string.kg), 13.sp, FontWeight.Bold, colors.muted, Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        Column(Modifier.padding(24.dp, 8.dp, 24.dp, 16.dp)) {
            PrimaryButton(
                if (count == 0) stringResource(R.string.days_save) else stringResource(R.string.days_save_count, count),
                onClick = { onSave(newGoal, changes) },
                enabled = count > 0 && startReady && !invalid,
            )
        }
    }

    if (picking) {
        KiloDatePicker(startDate, today.minusYears(5)..today, { startDay = it.toEpochDay() }, { picking = false })
    }

    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.days_discard_title)) },
            text = { Text(stringResource(R.string.days_discard_text)) },
            confirmButton = { TextButton(onClick = onBack) { Text(stringResource(R.string.days_discard)) } },
            dismissButton = { TextButton(onClick = { leaving = false }) { Text(stringResource(R.string.days_stay)) } },
        )
    }
}
