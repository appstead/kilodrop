// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.kilodrop.R
import app.kilodrop.chart.ChartModel
import app.kilodrop.data.AppSettings
import app.kilodrop.domain.AppState
import app.kilodrop.domain.Bmi
import app.kilodrop.domain.Format
import app.kilodrop.domain.Progress
import app.kilodrop.domain.ProgressCalculator
import app.kilodrop.domain.Setup
import app.kilodrop.repository
import app.kilodrop.ui.EntryActivity
import app.kilodrop.ui.MainActivity
import app.kilodrop.ui.colorRes
import app.kilodrop.ui.label
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

class KiloDropWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = KiloDropWidget()
}

class KiloDropWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val states = context.repository.state
        val initial = states.first()
        val settings = AppSettings(context)
        provideContent {
            val state by states.collectAsState(initial)
            val device by settings.changes.collectAsState(settings.current)
            WidgetContent(state, LocalDate.now(), device.privateWidget)
        }
    }
}

enum class WidgetLayout { SMALL, MEDIUM, LARGE }

fun layoutFor(size: DpSize): WidgetLayout = when {
    size.width < 220.dp -> WidgetLayout.SMALL
    size.height < 220.dp -> WidgetLayout.MEDIUM
    else -> WidgetLayout.LARGE
}

/**
 * A color resource is resolved by the launcher, so the widget follows light and dark theme
 * without being redrawn. Glance only offers that through an API it marks as internal.
 */
@SuppressLint("RestrictedApi")
private fun color(res: Int) = ColorProvider(res)

private fun style(size: TextUnit, res: Int = R.color.kd_text, weight: FontWeight = FontWeight.Medium) =
    TextStyle(color = color(res), fontSize = size, fontWeight = weight)

@Composable
fun WidgetContent(state: AppState, today: LocalDate, private: Boolean = false) {
    val context = LocalContext.current
    val openApp = actionStartActivity(Intent(context, MainActivity::class.java))
    val setup = state.setup
    if (setup == null) {
        Surface(openApp) { EmptyState(openApp) }
        return
    }
    val progress = ProgressCalculator.calculate(setup.goal, state.entries, today)
    Surface(openApp) {
        if (private) {
            Hidden(progress)
        } else if (progress.reached) {
            Reached(progress)
        } else {
            when (layoutFor(LocalSize.current)) {
                WidgetLayout.SMALL -> Small(progress)
                WidgetLayout.MEDIUM -> Medium(setup, state, progress)
                WidgetLayout.LARGE -> Large(setup, state, progress, today)
            }
        }
    }
}

@Composable
private fun Surface(onClick: Action, content: @Composable () -> Unit) {
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(color(R.color.kd_card))
            .cornerRadius(24.dp).padding(14.dp).clickable(onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(R.drawable.ic_drop), contentDescription = null, modifier = GlanceModifier.size(20.dp))
        Spacer(GlanceModifier.width(6.dp))
        Text(LocalContext.current.getString(R.string.app_name), style = style(12.sp, weight = FontWeight.Bold), maxLines = 1)
    }
}

@Composable
private fun Chip(text: String, textRes: Int, background: Int, modifier: GlanceModifier = GlanceModifier) {
    Box(modifier.background(color(background)).cornerRadius(14.dp).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(text, style = style(11.sp, textRes, FontWeight.Bold), maxLines = 1)
    }
}

@Composable
private fun Number(progress: Progress, size: TextUnit) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(Format.kg(progress.current.weightKg), style = style(size, weight = FontWeight.Bold), maxLines = 1)
        Text(
            " " + LocalContext.current.getString(R.string.kg),
            style = style(12.sp, R.color.kd_muted), modifier = GlanceModifier.padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun Chart(model: ChartModel, width: Dp, height: Dp, modifier: GlanceModifier) {
    val context = LocalContext.current
    Box(modifier) {
        Image(
            ImageProvider(WidgetBitmaps.chartLine(context, width.value, height.value, model)),
            contentDescription = context.getString(R.string.widget_chart),
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(color(R.color.kd_mint)),
        )
        if (model.targetKg != null) {
            Image(
                ImageProvider(WidgetBitmaps.chartGoal(context, width.value, height.value, model)),
                contentDescription = model.goalLabel,
                modifier = GlanceModifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
                colorFilter = ColorFilter.tint(color(R.color.kd_goal)),
            )
        }
    }
}

@Composable
private fun Bar(fraction: Float, modifier: GlanceModifier = GlanceModifier) {
    LinearProgressIndicator(
        progress = fraction,
        modifier = modifier.fillMaxWidth().height(8.dp),
        color = color(R.color.kd_mint),
        backgroundColor = color(R.color.kd_card2),
    )
}

@Composable
private fun Large(setup: Setup, state: AppState, progress: Progress, today: LocalDate) {
    val context = LocalContext.current
    val size = LocalSize.current
    val series = ProgressCalculator.series(setup.goal, state.entries)
    val addEntry = actionStartActivity(Intent(context, EntryActivity::class.java))
    val openBody = actionStartActivity(Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_BODY))
    val adult = setup.profile.age(today).years >= Bmi.ADULT_AGE
    val model = ChartModel(series, setup.goal.targetWeightKg, context.getString(R.string.goal_line, Format.kg(setup.goal.targetWeightKg)))

    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Brand()
            Spacer(GlanceModifier.defaultWeight())
            Chip(context.getString(R.string.widget_add), R.color.kd_on_mint, R.color.kd_mint, GlanceModifier.clickable(addEntry))
        }
        Row(GlanceModifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Number(progress, 32.sp)
            Spacer(GlanceModifier.defaultWeight())
            progress.lastChangeKg?.let { change ->
                val gained = change > 0
                // The widget may not have been redrawn for days, so only say "per day" when it is one.
                val daily = progress.previousDate?.let { ChronoUnit.DAYS.between(it, progress.current.date) } == 1L
                val text = if (daily) context.getString(R.string.widget_day, Format.change(change))
                else context.getString(R.string.widget_since, Format.change(change), Format.shortDate(progress.previousDate!!, today))
                Chip(text, if (gained) R.color.kd_up else R.color.kd_mint, R.color.kd_card2)
            }
        }
        if (adult) {
            val bmi = Bmi.value(progress.current.weightKg, setup.profile.heightCm)
            val category = Bmi.category(bmi)
            // The home screen is visible to anyone nearby, so the wording can be switched off.
            val shown = setup.profile.showBmiCategoryOnWidget
            Chip(
                if (shown) context.getString(R.string.widget_bmi, Format.kg(bmi), context.getString(category.label))
                else context.getString(R.string.widget_bmi_short, Format.kg(bmi)),
                if (shown) category.colorRes else R.color.kd_muted,
                R.color.kd_card2,
                GlanceModifier.clickable(openBody),
            )
        }
        val chartHeight = (size.height - 182.dp).coerceAtLeast(40.dp)
        Chart(model, size.width - 28.dp, chartHeight, GlanceModifier.fillMaxWidth().defaultWeight().padding(vertical = 2.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            Text(Format.shortDate(series.first().date, today), style = style(10.sp, R.color.kd_muted))
            Spacer(GlanceModifier.defaultWeight())
            Text(
                if (progress.current.date == today) context.getString(R.string.today) else Format.shortDate(progress.current.date, today),
                style = style(10.sp, R.color.kd_muted),
            )
        }
        Bar(progress.fraction, GlanceModifier.padding(top = 4.dp))
        Row(GlanceModifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(
                context.getString(R.string.widget_done, Format.signed(-progress.lostKg), (progress.fraction * 100).roundToInt()),
                style = style(11.sp, weight = FontWeight.Bold), maxLines = 1,
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(context.getString(R.string.widget_left_goal, Format.kg(progress.remainingKg)), style = style(11.sp, R.color.kd_muted), maxLines = 1)
        }
    }
}

@Composable
private fun Medium(setup: Setup, state: AppState, progress: Progress) {
    val context = LocalContext.current
    val size = LocalSize.current
    val series = ProgressCalculator.series(setup.goal, state.entries)
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
            Column(GlanceModifier.width(120.dp)) {
                Brand()
                Number(progress, 28.sp)
                progress.weekChangeKg?.let {
                    Text(
                        context.getString(R.string.widget_week, Format.change(it)),
                        style = style(11.sp, if (it > 0) R.color.kd_up else R.color.kd_mint, FontWeight.Bold), maxLines = 1,
                    )
                }
            }
            Chart(
                ChartModel(series, targetKg = null), size.width - 148.dp, (size.height - 44.dp).coerceAtLeast(30.dp),
                GlanceModifier.defaultWeight().fillMaxSize(),
            )
        }
        Bar(progress.fraction, GlanceModifier.padding(top = 6.dp))
    }
}

@Composable
private fun Small(progress: Progress) {
    val context = LocalContext.current
    val size = LocalSize.current
    // The surface keeps 14 dp on every side.
    val side = (minOf(size.width, size.height) - 30.dp).coerceAtLeast(60.dp)
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(
            ImageProvider(WidgetBitmaps.ring(context, side.value, 1f)), contentDescription = null,
            modifier = GlanceModifier.size(side), colorFilter = ColorFilter.tint(color(R.color.kd_card2)),
        )
        Image(
            ImageProvider(WidgetBitmaps.ring(context, side.value, progress.fraction)), contentDescription = null,
            modifier = GlanceModifier.size(side), colorFilter = ColorFilter.tint(color(R.color.kd_mint)),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(ImageProvider(R.drawable.ic_drop), contentDescription = null, modifier = GlanceModifier.size(18.dp))
            Text(Format.kg(progress.current.weightKg), style = style(21.sp, weight = FontWeight.Bold), maxLines = 1)
            Text(context.getString(R.string.widget_left, Format.kg(progress.remainingKg)), style = style(10.sp, R.color.kd_muted), maxLines = 1)
        }
    }
}

/** The home screen can be seen by anyone nearby: no weight, BMI, dates or chart here. */
@Composable
private fun Hidden(progress: Progress) {
    val context = LocalContext.current
    Column(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Brand()
        Text(context.getString(R.string.widget_hidden_weight), style = style(22.sp, weight = FontWeight.Bold), maxLines = 1)
        Text(
            context.getString(R.string.widget_path, (progress.fraction * 100).roundToInt()),
            style = style(12.sp, R.color.kd_mint, FontWeight.Bold), maxLines = 1,
        )
        Bar(progress.fraction, GlanceModifier.padding(top = 6.dp, start = 8.dp, end = 8.dp))
        if (layoutFor(LocalSize.current) != WidgetLayout.SMALL) {
            val addEntry = actionStartActivity(Intent(context, EntryActivity::class.java))
            Box(GlanceModifier.padding(top = 8.dp)) {
                Chip(context.getString(R.string.widget_add), R.color.kd_on_mint, R.color.kd_mint, GlanceModifier.clickable(addEntry))
            }
        }
    }
}

@Composable
private fun EmptyState(openApp: Action) {
    val context = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Image(ImageProvider(R.drawable.ic_drop), contentDescription = null, modifier = GlanceModifier.size(32.dp))
        Text(context.getString(R.string.widget_no_goal), style = style(11.sp, R.color.kd_muted), modifier = GlanceModifier.padding(vertical = 6.dp))
        Chip(context.getString(R.string.widget_set_goal), R.color.kd_on_mint, R.color.kd_mint, GlanceModifier.clickable(openApp))
    }
}

@Composable
private fun Reached(progress: Progress) {
    val context = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            ImageProvider(R.drawable.ic_trophy), contentDescription = null,
            modifier = GlanceModifier.size(28.dp), colorFilter = ColorFilter.tint(color(R.color.kd_mint)),
        )
        Text(context.getString(R.string.reached_title), style = style(16.sp, R.color.kd_mint, FontWeight.Bold))
        Number(progress, 28.sp)
        Text(context.getString(R.string.widget_from_start, Format.signed(-progress.lostKg)), style = style(11.sp, R.color.kd_muted))
    }
}
