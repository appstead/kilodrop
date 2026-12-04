// SPDX-FileCopyrightText: 2026 appstead
// SPDX-License-Identifier: AGPL-3.0-or-later

package app.kilodrop.chart

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import app.kilodrop.domain.Point
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class ChartModel(
    val points: List<Point>,
    val targetKg: Double?,
    val goalLabel: String? = null,
    /** Small icons pinned above some days, already in their colours. */
    val marks: Map<LocalDate, Drawable> = emptyMap(),
)

/** Colors are ARGB. A layer whose color is null is not drawn. */
data class ChartStyle(
    val line: Int?,
    val goal: Int?,
    val dots: Int? = null,
)

/**
 * Draws the weight chart on a plain Android canvas, so the app and the home screen widget
 * (which can only show bitmaps) share one implementation.
 */
object WeightChart {

    fun draw(canvas: Canvas, width: Float, height: Float, density: Float, model: ChartModel, style: ChartStyle) {
        val points = model.points
        if (points.isEmpty() || width <= 0 || height <= 0) return
        val scale = Scale(width, height, density, model)
        val xs = FloatArray(points.size) { scale.x(points[it].date) }
        val ys = FloatArray(points.size) { scale.y(points[it].weightKg) }
        val trend = trend(points)
        val lineYs = FloatArray(points.size) { scale.y(trend[it]) }

        style.line?.let { color ->
            if (points.size > 1) {
                val curve = monotonePath(xs, lineYs)
                val area = Path(curve).apply {
                    lineTo(xs.last(), height)
                    lineTo(xs.first(), height)
                    close()
                }
                canvas.drawPath(area, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, 0f, 0f, height, color.withAlpha(0x57), color.withAlpha(0), Shader.TileMode.CLAMP)
                })
                canvas.drawPath(curve, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    this.style = Paint.Style.STROKE
                    strokeWidth = 3 * density
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                })
            }
        }

        style.dots?.let { color ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
            for (i in 0 until points.size - 1) canvas.drawCircle(xs[i], ys[i], 1.8f * density, paint)
        }

        style.goal?.let { color ->
            val target = model.targetKg ?: return@let
            val y = scale.y(target)
            canvas.drawLine(0f, y, width, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                this.style = Paint.Style.STROKE
                strokeWidth = 1.5f * density
                pathEffect = DashPathEffect(floatArrayOf(5 * density, 5 * density), 0f)
            })
            model.goalLabel?.let {
                canvas.drawText(it, 0f, y - 5 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = color
                    textSize = 10 * density
                    typeface = Typeface.DEFAULT_BOLD
                })
            }
        }

        style.line?.let { color ->
            val dot = Paint(Paint.ANTI_ALIAS_FLAG)
            dot.color = color.withAlpha(0x40)
            canvas.drawCircle(xs.last(), ys.last(), 8 * density, dot)
            dot.color = color
            canvas.drawCircle(xs.last(), ys.last(), 4 * density, dot)

            val half = 7 * density
            points.forEachIndexed { i, p ->
                model.marks[p.date]?.let { icon ->
                    val x = xs[i].coerceIn(half, width - half)
                    val bottom = max(2 * half, ys[i] - 7 * density)
                    icon.setBounds((x - half).toInt(), (bottom - 2 * half).toInt(), (x + half).toInt(), bottom.toInt())
                    icon.draw(canvas)
                }
            }
        }
    }

    private const val SMOOTH_FROM = 21
    private const val SMOOTH_RADIUS = 3

    /**
     * Daily water weight turns a long history into a saw blade, so past three weeks the line
     * follows a centered average. The window narrows towards both ends, which keeps the first
     * and the current weight exact.
     */
    fun trend(points: List<Point>): List<Double> =
        if (points.size < SMOOTH_FROM) points.map { it.weightKg }
        else points.indices.map { i ->
            val radius = minOf(SMOOTH_RADIUS, i, points.lastIndex - i)
            points.subList(i - radius, i + radius + 1).sumOf { it.weightKg } / (2 * radius + 1)
        }

    private class Scale(val width: Float, val height: Float, density: Float, model: ChartModel) {
        private val inset = 9 * density
        private val top = 16 * density
        private val first = model.points.first().date
        private val span = max(1L, ChronoUnit.DAYS.between(first, model.points.last().date))
        private val low: Double
        private val high: Double

        init {
            val values = model.points.map { it.weightKg } + listOfNotNull(model.targetKg)
            val lowest = values.min()
            val highest = values.max()
            val pad = max(0.4, (highest - lowest) * 0.08)
            low = lowest - pad
            high = highest + pad
        }

        fun x(date: LocalDate): Float =
            if (first == date && span == 1L) inset
            else inset + ChronoUnit.DAYS.between(first, date) / span.toFloat() * (width - 2 * inset)

        fun y(weight: Double): Float = (top + (high - weight) / (high - low) * (height - top - inset)).toFloat()
    }

    /** Fritsch–Carlson cubic: smooth, but never invents peaks the data does not have. */
    private fun monotonePath(xs: FloatArray, ys: FloatArray): Path {
        val n = xs.size
        val slopes = FloatArray(n - 1) { (ys[it + 1] - ys[it]) / (xs[it + 1] - xs[it]) }
        val tangents = FloatArray(n) {
            when (it) {
                0 -> slopes.first()
                n - 1 -> slopes.last()
                else -> if (slopes[it - 1] * slopes[it] <= 0) 0f else (slopes[it - 1] + slopes[it]) / 2
            }
        }
        for (i in 0 until n - 1) {
            if (slopes[i] == 0f) {
                tangents[i] = 0f
                tangents[i + 1] = 0f
            } else {
                val a = tangents[i] / slopes[i]
                val b = tangents[i + 1] / slopes[i]
                val s = a * a + b * b
                if (s > 9) {
                    val t = 3 / sqrt(s)
                    tangents[i] = t * a * slopes[i]
                    tangents[i + 1] = t * b * slopes[i]
                }
            }
        }
        return Path().apply {
            moveTo(xs[0], ys[0])
            for (i in 0 until n - 1) {
                val third = (xs[i + 1] - xs[i]) / 3
                cubicTo(xs[i] + third, ys[i] + tangents[i] * third, xs[i + 1] - third, ys[i + 1] - tangents[i + 1] * third, xs[i + 1], ys[i + 1])
            }
        }
    }

    private fun Int.withAlpha(alpha: Int): Int = (this and 0x00FFFFFF) or (min(alpha, 255) shl 24)
}
