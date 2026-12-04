// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kilodrop.R
import app.kilodrop.chart.ChartModel
import app.kilodrop.chart.ChartStyle
import app.kilodrop.chart.WeightChart
import app.kilodrop.domain.BmiCategory
import app.kilodrop.domain.DayTag
import app.kilodrop.domain.Tag
import java.time.LocalDate

val colors @Composable get() = LocalKiloColors.current

@Composable
fun Label(
    text: String,
    size: TextUnit = 13.sp,
    weight: FontWeight = FontWeight.SemiBold,
    color: Color = colors.text,
    modifier: Modifier = Modifier,
    family: FontFamily = Manrope,
    align: TextAlign? = null,
) = Text(
    text, modifier, color = color, fontSize = size, fontWeight = weight, fontFamily = family, textAlign = align,
    lineHeight = size * 1.35f,
)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, size: TextUnit = 24.sp) =
    Label(text, size, FontWeight.Bold, modifier = modifier, family = Unbounded)

@Composable
fun KiloCard(
    modifier: Modifier = Modifier,
    color: Color = colors.card,
    border: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    var m = modifier.clip(shape).background(color)
    if (border != null) m = m.border(1.5.dp, border, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(horizontal = 16.dp, vertical = 12.dp), content = content)
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val brush = if (enabled) Brush.horizontalGradient(listOf(colors.mint, colors.aqua)) else SolidColor(colors.card2)
    Box(
        modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(brush)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, 15.sp, FontWeight.ExtraBold, if (enabled) colors.onMint else colors.muted)
    }
}

/** A labelled single line input in the card style of the design. */
@Composable
fun InputCard(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String = "",
    placeholder: String = "",
    accent: Color? = null,
    keyboard: KeyboardType = KeyboardType.Decimal,
    transformation: VisualTransformation = VisualTransformation.None,
    testTag: String = label,
) {
    KiloCard(modifier.fillMaxWidth(), border = accent) {
        Label(label, 11.sp, FontWeight.Bold, accent ?: colors.muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val style = TextStyle(color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f).padding(vertical = 4.dp).testTag(testTag),
                textStyle = style,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                visualTransformation = transformation,
                cursorBrush = SolidColor(colors.mint),
                decorationBox = { field ->
                    if (value.isEmpty()) Text(placeholder, style = style.copy(color = colors.muted.copy(alpha = 0.6f)))
                    field()
                },
            )
            Label(suffix, 14.sp, FontWeight.Bold, colors.muted)
        }
    }
}

@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(CircleShape).background(colors.card).padding(3.dp)) {
        options.forEach { (value, text) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).clip(CircleShape).background(if (on) colors.card2 else Color.Transparent)
                    .clickable { onSelect(value) }.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Label(text, 12.sp, if (on) FontWeight.ExtraBold else FontWeight.SemiBold, if (on) colors.text else colors.muted)
            }
        }
    }
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = colors.text) {
    KiloCard(modifier) {
        Label(label, 11.sp, color = colors.muted)
        Label(value, 15.sp, FontWeight.SemiBold, valueColor, Modifier.padding(top = 4.dp), Unbounded)
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(colors.card2)) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(colors.mint, colors.aqua))),
        )
    }
}

@Composable
fun ChartView(model: ChartModel, height: Dp, modifier: Modifier = Modifier, showDots: Boolean = false) {
    val style = ChartStyle(
        line = colors.mint.toArgb(),
        goal = colors.goal.toArgb(),
        dots = if (showDots) colors.muted.copy(alpha = 0.75f).toArgb() else null,
        mark = colors.text.toArgb(),
    )
    val description = stringResource(R.string.widget_chart)
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        drawIntoCanvas { WeightChart.draw(it.nativeCanvas, size.width, size.height, density, model, style) }
    }
}

val Tag.label: Int
    get() = when (this) {
        Tag.PIZZA -> R.string.tag_pizza
        Tag.SWEETS -> R.string.tag_sweets
        Tag.PARTY -> R.string.tag_party
        Tag.GYM -> R.string.tag_gym
        Tag.WALK -> R.string.tag_walk
        Tag.ALCOHOL -> R.string.tag_alcohol
        Tag.LOW_SLEEP -> R.string.tag_low_sleep
        Tag.SALTY -> R.string.tag_salty
    }

val DayTag.emoji: String
    get() = when (this) {
        is DayTag.BuiltIn -> tag.emoji
        is DayTag.Own -> "🏷️"
    }

@Composable
fun DayTag.title(): String = when (this) {
    is DayTag.BuiltIn -> stringResource(tag.label)
    is DayTag.Own -> name
}

val BmiCategory.label: Int
    get() = when (this) {
        BmiCategory.UNDERWEIGHT -> R.string.bmi_underweight
        BmiCategory.NORMAL -> R.string.bmi_normal
        BmiCategory.OVERWEIGHT -> R.string.bmi_overweight
        BmiCategory.OBESITY_1 -> R.string.bmi_obesity_1
        BmiCategory.OBESITY_2 -> R.string.bmi_obesity_2
        BmiCategory.OBESITY_3 -> R.string.bmi_obesity_3
    }

val BmiCategory.colorRes: Int
    get() = when (this) {
        BmiCategory.UNDERWEIGHT -> R.color.kd_bmi_under
        BmiCategory.NORMAL -> R.color.kd_bmi_normal
        BmiCategory.OVERWEIGHT -> R.color.kd_bmi_over
        BmiCategory.OBESITY_1 -> R.color.kd_bmi_obesity1
        BmiCategory.OBESITY_2 -> R.color.kd_bmi_obesity2
        BmiCategory.OBESITY_3 -> R.color.kd_bmi_obesity3
    }

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).background(color.copy(alpha = 0.16f)).padding(horizontal = 14.dp, vertical = 6.dp)) {
        Label(text, 12.sp, FontWeight.ExtraBold, color)
    }
}

private const val SCALE_MIN = 16.0
private const val SCALE_MAX = 42.0

/** The colored BMI ruler with a marker at [bmi]. */
@Composable
fun BmiScale(bmi: Double, modifier: Modifier = Modifier) {
    val segments = BmiCategory.entries.map {
        Triple(maxOf(it.from, SCALE_MIN), minOf(it.until, SCALE_MAX), androidx.compose.ui.res.colorResource(it.colorRes))
    }
    fun share(v: Double) = ((v - SCALE_MIN) / (SCALE_MAX - SCALE_MIN)).toFloat().coerceIn(0f, 1f)
    val markerBorder = colors.background
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth
        Canvas(Modifier.fillMaxWidth().height(18.dp)) {
            val barHeight = 10.dp.toPx()
            segments.forEach { (from, until, color) ->
                val x = share(from) * size.width
                drawRoundRect(
                    color,
                    topLeft = androidx.compose.ui.geometry.Offset(x, (size.height - barHeight) / 2),
                    size = androidx.compose.ui.geometry.Size(share(until) * size.width - x - 2.dp.toPx(), barHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barHeight / 2),
                )
            }
        }
        Box(
            Modifier.offset(x = (width * share(bmi) - 9.dp).coerceIn(0.dp, width - 18.dp))
                .size(18.dp).clip(CircleShape).background(Color.White).border(3.dp, markerBorder, CircleShape),
        )
        listOf(18.5, 25.0, 30.0, 35.0, 40.0).forEach {
            Label(
                if (it % 1 == 0.0) it.toInt().toString() else it.toString(),
                9.sp, FontWeight.Bold, colors.muted,
                Modifier.offset(x = width * share(it) - 16.dp, y = 20.dp).width(32.dp),
                align = TextAlign.Center,
            )
        }
        Box(Modifier.height(34.dp))
    }
}

@Composable
fun KiloDatePicker(
    initial: LocalDate,
    allowed: ClosedRange<LocalDate>,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    // The Material picker works in UTC midnights, which map exactly onto epoch days.
    val day = 86_400_000L
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.coerceIn(allowed).toEpochDay() * day,
        yearRange = allowed.start.year..allowed.endInclusive.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = LocalDate.ofEpochDay(utcTimeMillis / day) in allowed
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / day)) }
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state)
    }
}

/** Lets anyone tell which build is on the phone. */
@Composable
fun VersionLabel() {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    var legal by rememberSaveable { mutableStateOf(false) }
    Label(
        stringResource(R.string.version, version), 11.sp, color = colors.muted,
        modifier = Modifier.fillMaxWidth().padding(8.dp), align = TextAlign.Center,
    )
    Label(
        stringResource(R.string.legal_link), 12.sp, FontWeight.Bold, colors.mint,
        modifier = Modifier.fillMaxWidth().clickable { legal = true }.padding(12.dp), align = TextAlign.Center,
    )
    if (legal) LegalDialog { legal = false }
}

@Composable
fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(10.dp), content = content)
