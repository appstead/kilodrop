// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import app.kilodrop.chart.ChartModel
import app.kilodrop.chart.ChartStyle
import app.kilodrop.chart.WeightChart
import kotlin.math.roundToInt

/**
 * Widgets can only show pictures of charts. Each layer is drawn in white and tinted by the
 * launcher with a color resource, so it follows the system's light or dark theme.
 */
object WidgetBitmaps {

    // Widget bitmaps travel between processes and have a tight memory budget.
    private fun density(context: Context) = context.resources.displayMetrics.density.coerceAtMost(2.5f)

    private fun draw(context: Context, widthDp: Float, heightDp: Float, block: (Canvas, Float, Float, Float) -> Unit): Bitmap {
        val d = density(context)
        val bitmap = Bitmap.createBitmap(
            (widthDp * d).roundToInt().coerceAtLeast(1), (heightDp * d).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888,
        )
        block(Canvas(bitmap), bitmap.width.toFloat(), bitmap.height.toFloat(), d)
        return bitmap
    }

    fun chartLine(context: Context, widthDp: Float, heightDp: Float, model: ChartModel): Bitmap =
        draw(context, widthDp, heightDp) { canvas, w, h, d ->
            WeightChart.draw(canvas, w, h, d, model, ChartStyle(line = Color.WHITE, goal = null))
        }

    fun chartGoal(context: Context, widthDp: Float, heightDp: Float, model: ChartModel): Bitmap =
        draw(context, widthDp, heightDp) { canvas, w, h, d ->
            WeightChart.draw(canvas, w, h, d, model, ChartStyle(line = null, goal = Color.WHITE))
        }

    fun ring(context: Context, sizeDp: Float, fraction: Float): Bitmap =
        draw(context, sizeDp, sizeDp) { canvas, w, h, d ->
            if (fraction <= 0f) return@draw
            val stroke = 9 * d
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2, -90f, 360f * fraction.coerceAtMost(1f), false, paint)
        }
}
