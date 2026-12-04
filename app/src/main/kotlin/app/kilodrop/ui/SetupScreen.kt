// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kilodrop.R
import app.kilodrop.domain.Age
import app.kilodrop.domain.Bmi
import app.kilodrop.domain.Format
import app.kilodrop.domain.Goal
import app.kilodrop.domain.Limits
import app.kilodrop.domain.Pace
import app.kilodrop.domain.Profile
import app.kilodrop.domain.ProgressCalculator
import app.kilodrop.domain.Setup
import app.kilodrop.domain.Sex
import app.kilodrop.domain.WeightEntry
import java.time.LocalDate

/** Shows typed digits as "DD.MM.YYYY" without storing the dots. */
object DateMask : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val shown = buildString {
            digits.forEachIndexed { i, c ->
                if (i == 2 || i == 4) append('.')
                append(c)
            }
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) =
                offset + (if (offset > 2) 1 else 0) + (if (offset > 4) 1 else 0)

            override fun transformedToOriginal(offset: Int) =
                (offset - (if (offset > 2) 1 else 0) - (if (offset > 5) 1 else 0)).coerceIn(0, digits.length)
        }
        return TransformedText(AnnotatedString(shown), mapping)
    }
}

/**
 * Who you are and what you want to reach. The first launch walks through it in two steps;
 * later everything is edited on one page.
 *
 * @param currentWeightKg the latest known weight when editing, null on first launch.
 * @param onSave receives the setup, on first launch the weight typed as today's, and whether
 * the user wants to fill in the days since the start next.
 */
@Composable
fun SetupScreen(
    initial: Setup?,
    currentWeightKg: Double?,
    entries: List<WeightEntry>,
    today: LocalDate,
    onSave: (Setup, todayWeightKg: Double?, fillDays: Boolean) -> Unit,
    onClose: (() -> Unit)?,
    onRestore: (() -> Unit)? = null,
    settings: @Composable () -> Unit = {},
) {
    val firstRun = initial == null
    var step by rememberSaveable { mutableIntStateOf(1) }

    var sex by rememberSaveable { mutableStateOf(initial?.profile?.sex ?: Sex.MALE) }
    var birth by rememberSaveable { mutableStateOf(initial?.profile?.birthDate?.let(Format::birthDigits) ?: "") }
    var height by rememberSaveable { mutableStateOf(initial?.profile?.heightCm?.toString() ?: "") }
    var current by rememberSaveable { mutableStateOf("") }

    var startDay by rememberSaveable { mutableLongStateOf((initial?.goal?.startDate ?: today).toEpochDay()) }
    var startText by rememberSaveable { mutableStateOf(initial?.goal?.startWeightKg?.let(Format::kg) ?: "") }
    var targetText by rememberSaveable { mutableStateOf(initial?.goal?.targetWeightKg?.let(Format::kg) ?: "") }
    var deadlineDay by rememberSaveable { mutableStateOf(initial?.goal?.deadline?.toEpochDay()) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }

    val birthDate = Format.parseBirthDate(birth, today)
    val heightCm = height.toIntOrNull()?.takeIf { it in Limits.heightCm }
    val currentKg = if (firstRun) Format.parseWeight(current) else currentWeightKg
    val startDate = LocalDate.ofEpochDay(startDay)
    val startKg = Format.parseWeight(startText)
    val targetKg = Format.parseWeight(targetText)
    val deadline = deadlineDay?.let(LocalDate::ofEpochDay)?.takeIf { it > startDate }

    val profile = if (birthDate != null && heightCm != null) {
        Profile(sex, birthDate, heightCm, initial?.profile?.showBmiCategoryOnWidget ?: true)
    } else null
    val goal = if (startKg != null && targetKg != null && targetKg < startKg) {
        Goal(startDate, startKg, targetKg, deadline)
    } else null
    val complete = profile != null && goal != null

    fun pickStart(date: LocalDate) {
        if (date == startDate) return
        startDay = date.toEpochDay()
        startText = ProgressCalculator.startWeightFor(date, initial?.goal, entries, currentKg.takeIf { firstRun }, today)
            ?.let(Format::kg).orEmpty()
    }

    fun save(fillDays: Boolean) = onSave(Setup(profile!!, goal!!), currentKg.takeIf { firstRun }, fillDays)

    val back: (() -> Unit)? = if (firstRun && step == 2) ({ step = 1 }) else onClose
    BackHandler(enabled = back != null) { back?.invoke() }

    @Composable
    fun PersonFields() {
        Label(stringResource(R.string.sex), weight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SexCard(R.drawable.ic_male, stringResource(R.string.male), sex == Sex.MALE, { sex = Sex.MALE }, Modifier.weight(1f))
            SexCard(R.drawable.ic_female, stringResource(R.string.female), sex == Sex.FEMALE, { sex = Sex.FEMALE }, Modifier.weight(1f))
        }
        InputCard(
            stringResource(R.string.birth_date), birth,
            { new -> birth = new.filter(Char::isDigit).take(8) },
            suffix = birthDate?.let { Age.between(it, today) }
                ?.let { stringResource(R.string.age_value, it.years, it.months) }.orEmpty(),
            placeholder = stringResource(R.string.birth_hint),
            keyboard = KeyboardType.Number,
            transformation = DateMask,
            testTag = "birth",
        )
        if (birth.length == 8 && birthDate == null) {
            Label(stringResource(R.string.birth_invalid), 12.sp, color = colors.up)
        }
        InputCard(
            stringResource(R.string.height), height, { height = it.filter(Char::isDigit).take(3) },
            suffix = stringResource(R.string.cm), keyboard = KeyboardType.Number, testTag = "height",
        )
    }

    @Composable
    fun GoalFields() {
        DateCard(stringResource(R.string.start_date), Format.longDate(startDate), { picking = "start" })
        Label(stringResource(R.string.start_date_hint), 11.sp, color = colors.muted)
        InputCard(
            stringResource(R.string.start_weight_on, Format.longDate(startDate)), startText, { startText = it.take(5) },
            suffix = stringResource(R.string.kg), testTag = "start",
        )
        InputCard(
            stringResource(R.string.target_weight), targetText, { targetText = it.take(5) },
            suffix = stringResource(R.string.kg), accent = colors.goal, testTag = "target",
        )
        DateCard(
            stringResource(R.string.deadline),
            deadline?.let(Format::longDate) ?: stringResource(R.string.not_set),
            { picking = "deadline" },
            onClear = deadline?.let { { deadlineDay = null } },
        )
        if (startKg != null && targetKg != null && targetKg >= startKg) {
            Label(stringResource(R.string.target_not_lower), 12.sp, color = colors.up)
        }
        if (goal != null && profile != null) Summary(profile, goal, today)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            if (back != null) {
                TextButton(onClick = back) { Label("‹ " + stringResource(R.string.back), 14.sp, FontWeight.Bold) }
            } else {
                Spacer(Modifier.height(48.dp))
            }
            if (firstRun) {
                Label(stringResource(R.string.step_of, step), 12.sp, FontWeight.Bold, colors.muted, Modifier.padding(end = 12.dp))
            }
        }

        // Each page starts at the top, not where the previous one was scrolled to.
        key(step) {
            ScreenColumn(Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("setup")) {
                if (!firstRun) {
                    Heading(stringResource(R.string.my_data))
                    settings()
                    Label(stringResource(R.string.section_goal), 16.sp, FontWeight.ExtraBold, modifier = Modifier.padding(top = 8.dp))
                    GoalFields()
                    if (complete && startDate < today) {
                        OutlinedButton(onClick = { save(fillDays = true) }, modifier = Modifier.fillMaxWidth()) {
                            Label(stringResource(R.string.save_and_fill), 13.sp, FontWeight.Bold)
                        }
                    }
                    Label(stringResource(R.string.about_title), 16.sp, FontWeight.ExtraBold, modifier = Modifier.padding(top = 16.dp))
                    PersonFields()
                    VersionLabel()
                } else if (step == 1) {
                    Heading(stringResource(R.string.about_title))
                    Label(stringResource(R.string.about_subtitle), color = colors.muted)
                    PersonFields()
                    InputCard(
                        stringResource(R.string.current_weight), current, { current = it.take(5) },
                        suffix = stringResource(R.string.kg), testTag = "current",
                    )
                    if (profile != null && currentKg != null && profile.age(today).years >= Bmi.ADULT_AGE) {
                        val bmi = Bmi.value(currentKg, profile.heightCm)
                        val category = Bmi.category(bmi)
                        KiloCard(Modifier.fillMaxWidth(), color = colors.card2) {
                            Label(stringResource(R.string.bmi_now), 12.sp, FontWeight.Bold, colors.muted)
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Heading(Format.kg(bmi), size = 28.sp)
                                Pill(stringResource(category.label), colorResource(category.colorRes))
                            }
                            BmiScale(bmi)
                        }
                    }
                    IconText(R.drawable.ic_lock, colors.muted, Modifier.align(Alignment.CenterHorizontally)) {
                        Label(stringResource(R.string.local_only), 11.sp, color = colors.muted, modifier = Modifier.weight(1f, fill = false))
                    }
                    if (onRestore != null) {
                        TextButton(onClick = onRestore, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Label(stringResource(R.string.restore_offer), 13.sp, FontWeight.Bold, colors.mint)
                        }
                    }
                } else {
                    Heading(stringResource(R.string.goal_title))
                    Label(stringResource(R.string.goal_subtitle), color = colors.muted)
                    GoalFields()
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        Column(Modifier.padding(24.dp, 8.dp, 24.dp, 16.dp)) {
            when {
                !firstRun -> PrimaryButton(stringResource(R.string.save), onClick = { save(fillDays = false) }, enabled = complete)
                step == 1 -> PrimaryButton(
                    stringResource(R.string.next),
                    onClick = {
                        if (startText.isEmpty() && startDate == today) startText = current
                        step = 2
                    },
                    enabled = profile != null && currentKg != null,
                )
                else -> PrimaryButton(
                    stringResource(R.string.save_goal),
                    onClick = { save(fillDays = startDate < today.minusDays(1)) },
                    enabled = complete,
                )
            }
        }
    }

    when (picking) {
        "start" -> KiloDatePicker(startDate, today.minusYears(5)..today, ::pickStart, { picking = null })
        "deadline" -> KiloDatePicker(
            deadline ?: startDate.plusMonths(3), startDate.plusDays(1)..startDate.plusYears(5),
            { deadlineDay = it.toEpochDay() }, { picking = null },
        )
    }
}

@Composable
private fun SexCard(icon: Int, text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(if (selected) colors.mintSoft else colors.card)
            .border(1.5.dp, if (selected) colors.mint else colors.card, shape)
            .clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        KiloIcon(icon, if (selected) colors.mint else colors.muted, Modifier.padding(bottom = 4.dp), size = 34.dp)
        Label(text, weight = FontWeight.ExtraBold, color = if (selected) colors.mint else colors.text)
    }
}

@Composable
fun DateCard(label: String, value: String, onClick: () -> Unit, onClear: (() -> Unit)? = null) {
    KiloCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Label(label, 11.sp, FontWeight.Bold, colors.muted)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Label(value, 18.sp, FontWeight.Bold, modifier = Modifier.padding(vertical = 4.dp))
            if (onClear != null) {
                Label(stringResource(R.string.clear), 12.sp, FontWeight.Bold, colors.muted, Modifier.clickable(onClick = onClear).padding(6.dp))
            } else {
                KiloIcon(R.drawable.ic_calendar, colors.mint)
            }
        }
    }
}

@Composable
private fun Summary(profile: Profile, goal: Goal, today: LocalDate) {
    val plan = ProgressCalculator.plan(goal)
    KiloCard(Modifier.fillMaxWidth(), color = colors.card2) {
        Label(
            plan.days?.let { stringResource(R.string.plan_total_days, Format.kg(plan.totalKg), it.toInt()) }
                ?: stringResource(R.string.plan_total, Format.kg(plan.totalKg)),
            14.sp, FontWeight.ExtraBold,
        )
        plan.kgPerWeek?.let { Label(stringResource(R.string.plan_rate, Format.kg(it)), 12.sp, color = colors.muted) }
        plan.pace?.let {
            val (text, color) = when (it) {
                Pace.COMFORTABLE -> R.string.pace_comfortable to colors.mint
                Pace.FAST -> R.string.pace_fast to colors.goal
                Pace.TOO_FAST -> R.string.pace_too_fast to colors.up
            }
            Label(stringResource(text), 12.sp, FontWeight.Bold, color)
        }
        if (profile.age(today).years >= Bmi.ADULT_AGE) {
            val bmi = Bmi.value(goal.targetWeightKg, profile.heightCm)
            Label(stringResource(R.string.target_bmi, Format.kg(bmi), stringResource(Bmi.category(bmi).label)), 12.sp, color = colors.muted)
            val healthy = Bmi.healthyWeightKg(profile.heightCm)
            if (goal.targetWeightKg < healthy.start) {
                IconText(R.drawable.ic_warning, colors.up, Modifier.padding(top = 4.dp)) {
                    Label(
                        stringResource(R.string.target_underweight, Format.kg(healthy.start)), 12.sp, FontWeight.Bold, colors.up,
                        Modifier.weight(1f, fill = false),
                    )
                }
            }
        }
    }
}
