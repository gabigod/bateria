package com.gabigod.voltbattery.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.gabigod.voltbattery.data.LevelSample

/** Simple 24h battery-level line chart. */
class HistoryChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private var samples: List<LevelSample> = emptyList()

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(24, 29, 21) // #181D15 (grade do design)
        strokeWidth = 1f
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.rgb(201, 247, 107)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.rgb(201, 247, 107)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(108, 117, 107) // #6C756B
        textSize = dp(10f)
    }
    private val linePath = Path()
    private val fillPath = Path()

    fun setSamples(list: List<LevelSample>) {
        samples = list
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padTop = dp(8f)
        val padBottom = dp(8f)
        val usableH = h - padTop - padBottom
        if (usableH <= 0f) return

        // grid at 0 / 50 / 100 %
        for (g in intArrayOf(0, 50, 100)) {
            val y = padTop + usableH * (1f - g / 100f)
            canvas.drawLine(0f, y, w, y, gridPaint)
            canvas.drawText("$g%", dp(2f), y - dp(2f), labelPaint)
        }

        if (samples.size < 2) {
            canvas.drawText("Sem dados nas últimas 24h", w / 2f - labelPaint.measureText("Sem dados nas últimas 24h") / 2f, h / 2f, labelPaint)
            return
        }

        val now = System.currentTimeMillis()
        val from = now - 24L * 3600 * 1000
        val span = (now - from).toFloat()

        linePath.reset()
        fillPath.reset()
        var started = false
        for (s in samples) {
            val x = ((s.ts - from) / span).coerceIn(0f, 1f) * w
            val y = padTop + usableH * (1f - s.level.coerceIn(0, 100) / 100f)
            if (!started) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, padTop + usableH)
                fillPath.lineTo(x, y)
                started = true
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        val lastX = ((samples.last().ts - from) / span).coerceIn(0f, 1f) * w
        fillPath.lineTo(lastX, padTop + usableH)
        fillPath.close()

        val shader = LinearGradient(
            0f, padTop, 0f, padTop + usableH,
            Color.argb(120, 201, 247, 107), Color.argb(0, 201, 247, 107),
            Shader.TileMode.CLAMP
        )
        fillPaint.shader = shader
        canvas.drawPath(fillPath, fillPaint)
        canvas.drawPath(linePath, linePaint)

        // "agora" label bottom-right
        val nowLabel = "agora"
        canvas.drawText(nowLabel, w - labelPaint.measureText(nowLabel) - dp(2f), h - dp(2f), labelPaint)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
