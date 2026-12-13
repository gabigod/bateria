package com.gabigod.voltbattery.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.gabigod.voltbattery.data.MetricSample
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * Gráfico detalhado multi-métrica (%/mA/°C) estilo AccuBattery:
 * pinça para zoom, arrastar para pan, duplo-toque para reiniciar e
 * segurar para crosshair com o valor do ponto.
 */
class DetailChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        const val METRIC_LEVEL = 0
        const val METRIC_MA = 1
        const val METRIC_TEMP = 2
        private const val DEFAULT_WINDOW_MS = 6L * 3600_000L
    }

    /** (período, mínimo, máximo, média) da janela visível. */
    var onRangeChange: ((String, String, String, String) -> Unit)? = null

    private var samples: List<MetricSample> = emptyList()
    private var metric: Int = METRIC_LEVEL
    private var t0 = 0L
    private var t1 = 0L
    private var crossT = 0L
    private var hovering = false

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(24, 29, 21)
        strokeWidth = dp(1f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(108, 117, 107)
        textSize = dp(9f)
        textAlign = Paint.Align.RIGHT
    }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(108, 117, 107)
        textSize = dp(9f)
        textAlign = Paint.Align.CENTER
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 255, 255, 255)
        strokeWidth = dp(1f)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(11f)
        textAlign = Paint.Align.CENTER
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(108, 117, 107)
        textSize = dp(11f)
        textAlign = Paint.Align.CENTER
    }

    private val path = Path()
    private val fillPath = Path()

    private val scaleGesture = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (samples.isEmpty()) return false
                val full = fullSpan()
                val span = (t1 - t0).toDouble()
                val newSpan = (span / detector.scaleFactor).coerceIn(minSpan(full).toDouble(), full.toDouble())
                val focusT = xToTime(detector.focusX)
                val frac = if (span > 0) ((focusT - t0) / span).coerceIn(0.0, 1.0) else 1.0
                t0 = (focusT - newSpan * frac).toLong()
                t1 = (t0 + newSpan).toLong()
                clampView()
                invalidate()
                notifyRange()
                return true
            }
        }
    )

    private val gesture = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                dx: Float,
                dy: Float
            ): Boolean {
                if (samples.isEmpty() || scaleGesture.isInProgress) return false
                val w = (width - padL() - padR()).coerceAtLeast(1)
                val dt = (dx / w * (t1 - t0)).toLong()
                t0 += dt
                t1 += dt
                clampView()
                invalidate()
                notifyRange()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                resetView()
                invalidate()
                notifyRange()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (samples.isEmpty()) return
                crossT = xToTime(e.x)
                hovering = true
                invalidate()
            }
        }
    )

    fun setSamples(list: List<MetricSample>) {
        samples = list
        resetView()
        invalidate()
        notifyRange()
    }

    fun setMetric(m: Int) {
        metric = m
        invalidate()
        notifyRange()
    }

    private fun resetView() {
        if (samples.isEmpty()) {
            t0 = 0L
            t1 = 0L
            return
        }
        val maxT = samples.last().ts + 60_000L
        val minT = samples.first().ts
        val full = (maxT - minT).coerceAtLeast(60_000L)
        val span = min(DEFAULT_WINDOW_MS, full)
        t1 = maxT
        t0 = maxT - span
        clampView()
    }

    private fun fullSpan(): Long {
        if (samples.isEmpty()) return 60_000L
        return (samples.last().ts + 60_000L - samples.first().ts).coerceAtLeast(60_000L)
    }

    private fun minSpan(full: Long): Long = (full / 500).coerceAtLeast(60_000L)

    private fun clampView() {
        if (samples.isEmpty()) return
        val minT = samples.first().ts
        val maxT = samples.last().ts + 60_000L
        val full = (maxT - minT).coerceAtLeast(60_000L)
        val span = (t1 - t0).coerceIn(minSpan(full), full)
        var start = t0
        if (start < minT) start = minT
        if (start + span > maxT) start = maxT - span
        t0 = start
        t1 = start + span
    }

    private fun value(s: MetricSample): Float = when (metric) {
        METRIC_MA -> s.ma
        METRIC_TEMP -> s.tempC
        else -> s.level.toFloat()
    }

    private fun seriesColor(): Int = when (metric) {
        METRIC_MA -> Palette.yellow
        METRIC_TEMP -> Color.rgb(255, 148, 114) // coral
        else -> Palette.lime
    }

    private fun xToTime(x: Float): Long {
        val w = (width - padL() - padR()).coerceAtLeast(1)
        val frac = ((x - padL()) / w).toDouble().coerceIn(0.0, 1.0)
        return (t0 + (t1 - t0) * frac).toLong()
    }

    private fun timeToX(t: Long): Float {
        val w = (width - padL() - padR()).coerceAtLeast(1)
        val span = (t1 - t0).coerceAtLeast(1L)
        return padL() + (t - t0) / span.toFloat() * w
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun padL(): Int = (46 * resources.displayMetrics.density).toInt()
    private fun padR(): Int = (10 * resources.displayMetrics.density).toInt()
    private fun padT(): Int = (12 * resources.displayMetrics.density).toInt()
    private fun padB(): Int = (22 * resources.displayMetrics.density).toInt()

    private fun visible(): List<MetricSample> {
        if (samples.isEmpty()) return emptyList()
        var lo = 0
        var hi = samples.size
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (samples[mid].ts < t0) lo = mid + 1 else hi = mid
        }
        val out = ArrayList<MetricSample>()
        var i = lo
        while (i < samples.size && samples[i].ts <= t1) {
            out.add(samples[i])
            i++
        }
        return out
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (samples.isEmpty() || t1 <= t0) {
            canvas.drawText("Coletando dados…", width / 2f, height / 2f, emptyPaint)
            return
        }
        val vis = visible()
        if (vis.isEmpty()) {
            canvas.drawText("Sem dados nesta janela", width / 2f, height / 2f, emptyPaint)
            return
        }

        val left = padL().toFloat()
        val right = (width - padR()).toFloat()
        val top = padT().toFloat()
        val bottom = (height - padB()).toFloat()

        var yMin = Float.MAX_VALUE
        var yMax = -Float.MAX_VALUE
        for (s in vis) {
            val v = value(s)
            if (v < yMin) yMin = v
            if (v > yMax) yMax = v
        }
        if (yMax - yMin < 1e-3f) {
            yMax += 0.5f
            yMin -= 0.5f
        }
        val pad = (yMax - yMin) * 0.08f
        yMin -= pad
        yMax += pad

        fun valueToY(v: Float): Float = bottom - (v - yMin) / (yMax - yMin) * (bottom - top)

        // grade + rótulos do eixo Y
        for (tick in niceTicks(yMin.toDouble(), yMax.toDouble(), 4)) {
            val y = valueToY(tick.toFloat())
            canvas.drawLine(left, y, right, y, gridPaint)
            canvas.drawText(shortNum(tick), left - dp(6f), y + dp(3f), labelPaint)
        }

        // rótulos de tempo (4 marcas)
        val span = (t1 - t0).coerceAtLeast(1L)
        val withSeconds = span < 120_000L
        for (i in 0..3) {
            val t = t0 + span * i / 3
            val x = timeToX(t)
            canvas.drawText(fmtTime(t, withSeconds), x, height - dp(5f), timePaint)
        }

        // série
        val color = seriesColor()
        linePaint.color = color
        dotPaint.color = color
        valuePaint.color = color
        fillPaint.shader = LinearGradient(
            0f, top, 0f, bottom,
            (color and 0x00FFFFFF) or (0x4D shl 24),
            (color and 0x00FFFFFF) or (0x00 shl 24),
            Shader.TileMode.CLAMP
        )

        path.reset()
        fillPath.reset()
        var first = true
        for (s in vis) {
            val x = timeToX(s.ts)
            val y = valueToY(value(s))
            if (first) {
                path.moveTo(x, y)
                fillPath.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(timeToX(vis.last().ts), bottom)
        fillPath.lineTo(timeToX(vis.first().ts), bottom)
        fillPath.close()
        canvas.drawPath(fillPath, fillPaint)
        canvas.drawPath(path, linePaint)

        // crosshair (segurar o dedo)
        if (hovering) {
            var nearest = vis[0]
            var best = Long.MAX_VALUE
            for (s in vis) {
                val d = abs(s.ts - crossT)
                if (d < best) {
                    best = d
                    nearest = s
                }
            }
            val cx = timeToX(nearest.ts)
            val cy = valueToY(value(nearest))
            canvas.drawLine(cx, top, cx, bottom, crossPaint)
            canvas.drawCircle(cx, cy, dp(3.5f), dotPaint)
            val label = fmtValue(value(nearest))
            var lx = cx
            val half = valuePaint.measureText(label) / 2f + dp(4f)
            if (lx < left + half) lx = left + half
            if (lx > right - half) lx = right - half
            val ly = (cy - dp(12f)).coerceAtLeast(top + dp(10f))
            canvas.drawText(label, lx, ly, valuePaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN && event.pointerCount == 2) {
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        scaleGesture.onTouchEvent(event)
        gesture.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (hovering) {
                    hovering = false
                    invalidate()
                }
            }
        }
        return true
    }

    private fun notifyRange() {
        if (samples.isEmpty() || t1 <= t0) {
            onRangeChange?.invoke("—", "—", "—", "—")
            return
        }
        val vis = visible()
        if (vis.isEmpty()) {
            onRangeChange?.invoke("—", "—", "—", "—")
            return
        }
        var mn = Float.MAX_VALUE
        var mx = -Float.MAX_VALUE
        var sum = 0.0
        for (s in vis) {
            val v = value(s)
            if (v < mn) mn = v
            if (v > mx) mx = v
            sum += v
        }
        val avg = (sum / vis.size).toFloat()
        val withSeconds = (t1 - t0) < 120_000L
        onRangeChange?.invoke(
            "${fmtTime(t0, withSeconds)}–${fmtTime(t1, withSeconds)}",
            fmtValue(mn),
            fmtValue(mx),
            fmtValue(avg)
        )
    }

    private fun fmtValue(v: Float): String = when (metric) {
        METRIC_MA -> String.format("%.0f mA", v)
        METRIC_TEMP -> String.format("%.1f °C", v)
        else -> String.format("%.0f%%", v)
    }

    private fun fmtTime(t: Long, withSeconds: Boolean): String {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = t }
        return if (withSeconds) {
            String.format(
                "%02d:%02d:%02d",
                cal.get(java.util.Calendar.HOUR_OF_DAY),
                cal.get(java.util.Calendar.MINUTE),
                cal.get(java.util.Calendar.SECOND)
            )
        } else {
            String.format(
                "%02d:%02d",
                cal.get(java.util.Calendar.HOUR_OF_DAY),
                cal.get(java.util.Calendar.MINUTE)
            )
        }
    }

    private fun shortNum(v: Double): String {
        val a = abs(v)
        return when {
            a >= 10000 -> String.format("%.0f", v)
            a >= 100 -> String.format("%.0f", v)
            else -> String.format("%.1f", v).replace('.', ',')
        }
    }

    /** Rótulos "bonitos" (1/2/5×10ⁿ) para o eixo Y. */
    private fun niceTicks(min: Double, max: Double, n: Int): DoubleArray {
        if (min >= max) return doubleArrayOf(min)
        val step0 = (max - min) / n
        val mag = Math.pow(10.0, floor(log10(step0)))
        val norm = step0 / mag
        val step = (if (norm < 1.5) 1.0 else if (norm < 3) 2.0 else if (norm < 7) 5.0 else 10.0) * mag
        val out = ArrayList<Double>()
        var v = ceil(min / step) * step
        while (v <= max + 1e-9) {
            out.add(v)
            v += step
        }
        if (out.isEmpty()) out.add(min)
        return out.toDoubleArray()
    }

    @Suppress("unused")
    private fun rectF(l: Float, t: Float, r: Float, b: Float) = RectF(l, t, r, b)
}
