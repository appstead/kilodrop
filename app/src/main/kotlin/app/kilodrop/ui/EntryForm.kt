// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kilodrop.R
import app.kilodrop.domain.CustomTags
import app.kilodrop.domain.Format
import app.kilodrop.domain.Goal
import app.kilodrop.domain.Limits
import app.kilodrop.domain.ProgressCalculator
import app.kilodrop.domain.Tag
import app.kilodrop.domain.WeightEntry
import app.kilodrop.domain.round1
import java.time.LocalDate
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntrySheet(
    goal: Goal,
    entries: List<WeightEntry>,
    initialDate: LocalDate,
    today: LocalDate,
    onSave: (WeightEntry) -> Unit,
    onDelete: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.card,
    ) {
        EntryForm(goal, entries, initialDate, today, onSave, onDelete)
    }
}

@Composable
fun EntryForm(
    goal: Goal,
    entries: List<WeightEntry>,
    initialDate: LocalDate,
    today: LocalDate,
    onSave: (WeightEntry) -> Unit,
    onDelete: (LocalDate) -> Unit,
) {
    var day by rememberSaveable { mutableLongStateOf(initialDate.toEpochDay()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.ofEpochDay(day)
    val existing = entries.firstOrNull { it.date == date }
    val earlier = ProgressCalculator.series(goal, entries).lastOrNull { it.date < date }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Heading(stringResource(if (date == today) R.string.entry_title else R.string.entry_title_other), size = 20.sp)
        Box(Modifier.clip(CircleShape).background(colors.card2).clickable { picking = true }.padding(horizontal = 14.dp, vertical = 8.dp)) {
            IconText(R.drawable.ic_calendar, colors.mint) {
                Label("${Format.mediumDate(date, today)}  ▾", 12.sp, FontWeight.Bold)
            }
        }
        // Switching the date reloads that day's values.
        key(day) {
            var weight by rememberSaveable { mutableStateOf(Format.kg(existing?.weightKg ?: earlier?.weightKg ?: goal.startWeightKg)) }
            var tags by rememberSaveable { mutableStateOf(existing?.tags.orEmpty().map { it.name }) }
            var custom by rememberSaveable { mutableStateOf(existing?.customTags.orEmpty().toList()) }
            var newTag by rememberSaveable { mutableStateOf<String?>(null) }
            var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
            val knownCustom = remember(entries) { CustomTags.known(entries) }
            fun addTag() {
                CustomTags.resolve(newTag.orEmpty(), knownCustom + custom)?.let { if (it !in custom) custom = custom + it }
                newTag = null
            }
            val parsed = Format.parseWeight(weight)
            fun step(tenths: Int) {
                val base = Format.parseWeight(weight) ?: earlier?.weightKg ?: goal.startWeightKg
                weight = Format.kg(round1(base + tenths / 10.0).coerceIn(Limits.weightKg))
            }

            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                RoundButton("−", stringResource(R.string.decrease)) { step(-1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicTextField(
                        value = weight,
                        onValueChange = { weight = it.take(5) },
                        modifier = Modifier.fillMaxWidth().testTag("weight"),
                        textStyle = TextStyle(
                            color = if (parsed == null) colors.up else colors.text, fontSize = 40.sp,
                            fontWeight = FontWeight.Bold, fontFamily = Unbounded, textAlign = TextAlign.Center,
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        cursorBrush = SolidColor(colors.mint),
                    )
                    val change = if (parsed != null && earlier != null) round1(parsed - earlier.weightKg) else null
                    Label(
                        change?.let { stringResource(R.string.change_from_previous, Format.change(it)) } ?: stringResource(R.string.kg),
                        12.sp, FontWeight.Bold, if (change != null && change > 0) colors.up else colors.mint, align = TextAlign.Center,
                    )
                }
                RoundButton("+", stringResource(R.string.increase)) { step(1) }
            }
            Ruler(onStep = ::step)

            Label(
                stringResource(if (date == today) R.string.yesterday_question else R.string.previous_day_question),
                15.sp, FontWeight.ExtraBold,
            )
            Label(stringResource(R.string.tags_hint), 11.sp, color = colors.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Tag.entries.forEach { tag ->
                    val on = tag.name in tags
                    TagChip(stringResource(tag.label), on, tag.icon, colorResource(tag.colorRes)) {
                        tags = if (on) tags - tag.name else tags + tag.name
                    }
                }
                (knownCustom + custom).distinct().forEach { name ->
                    val on = name in custom
                    TagChip(name, on, R.drawable.ic_tag_own, colorResource(R.color.kd_tag_own)) {
                        custom = if (on) custom - name else custom + name
                    }
                }
                TagChip(stringResource(R.string.tag_new), false) { newTag = if (newTag == null) "" else null }
            }
            newTag?.let { typed ->
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { newTag = it.take(CustomTags.MAX_LENGTH) },
                        label = { Text(stringResource(R.string.tag_new_label)) },
                        modifier = Modifier.weight(1f).focusRequester(focus).testTag("new-tag"),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addTag() }),
                    )
                    TextButton(onClick = ::addTag) { Label(stringResource(R.string.tag_add), 13.sp, FontWeight.Bold, colors.mint) }
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(300) },
                label = { Text(stringResource(R.string.note)) },
                modifier = Modifier.fillMaxWidth().testTag("note"),
                minLines = 2,
            )
            PrimaryButton(
                stringResource(R.string.save),
                onClick = {
                    // A tag still being typed counts: pressing Save must not drop it.
                    addTag()
                    onSave(WeightEntry(date, parsed!!, Tag.entries.filter { it.name in tags }.toSet(), note, custom.toSet()))
                },
                enabled = parsed != null,
            )
            if (existing != null) {
                TextButton(onClick = { onDelete(date) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Label(stringResource(R.string.delete_entry), 13.sp, FontWeight.Bold, colors.up)
                }
            }
        }
    }
    if (picking) {
        KiloDatePicker(date, goal.startDate.coerceAtMost(today)..today, { day = it.toEpochDay() }, { picking = false })
    }
}

@Composable
private fun TagChip(text: String, on: Boolean, icon: Int? = null, iconTint: Color = Color.Unspecified, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(if (on) colors.mintSoft else colors.card2)
            .border(1.5.dp, if (on) colors.mint else colors.card2, CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            icon?.let { KiloIcon(it, iconTint, size = 18.dp) }
            Label(text, 12.sp, FontWeight.Bold, if (on) colors.mint else colors.text)
        }
    }
}

@Composable
private fun RoundButton(text: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(colors.card2).clickable(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Label(text, 28.sp) }
}

/** Drag sideways to change the weight in 100 g steps, like a bathroom scale dial. */
@Composable
private fun Ruler(onStep: (Int) -> Unit) {
    val stepPx = with(LocalDensity.current) { 8.dp.toPx() }
    var pending by remember { mutableFloatStateOf(0f) }
    var offset by remember { mutableFloatStateOf(0f) }
    val currentOnStep by rememberUpdatedState(onStep)
    val state = rememberDraggableState { delta ->
        pending -= delta
        offset += delta
        val steps = (pending / stepPx).toInt()
        if (steps != 0) {
            pending -= steps * stepPx
            currentOnStep(steps)
        }
    }
    val tick = colors.muted
    val marker = colors.mint
    Canvas(Modifier.fillMaxWidth().height(40.dp).draggable(state, Orientation.Horizontal)) {
        val center = size.width / 2
        val count = (center / stepPx).toInt()
        val shift = offset % stepPx
        for (i in -count..count) {
            val x = center + i * stepPx + shift
            val fade = 1f - abs(x - center) / center
            val major = Math.floorMod(i - (offset / stepPx).toInt(), 5) == 0
            drawLine(
                tick.copy(alpha = (0.2f + 0.7f * fade).coerceIn(0f, 1f)),
                Offset(x, if (major) 6.dp.toPx() else 14.dp.toPx()), Offset(x, 34.dp.toPx()), 1.5.dp.toPx(),
            )
        }
        drawLine(marker, Offset(center, 0f), Offset(center, size.height), 3.dp.toPx(), StrokeCap.Round)
    }
}
