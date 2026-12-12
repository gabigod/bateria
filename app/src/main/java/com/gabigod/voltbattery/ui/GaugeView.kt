package com.gabigod.voltbattery.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.min
import kotlin.math.roundToInt

/** Circular percentage gauge in the style of the reference app. */
class GaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private var progress = 0f            // 0..1
    private var arcColor = Color.rgb(126, 211, 33)

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.rgb(42, 48, 38)
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = arcColor
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(232, 240, 224)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(154, 166, 147)
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    private var label: String? = null

    fun setProgress(p: Float, color: Int) {
        progress = p.coerceIn(0f, 1f)
        arcColor = color
        arcPaint.color = color
        invalidate()
    }

    fun setLabel(text: String?) {
        label = text
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val stroke = min(w, h) * 0.055f
        trackPaint.strokeWidth = stroke
        arcPaint.strokeWidth = stroke

        val pad = stroke / 2f + min(w, h) * 0.04f
        rect.set(pad, pad, w - pad, h - pad)

        canvas.drawArc(rect, 0f, 360f, false, trackPaint)
        if (progress > 0.001f) {
            canvas.drawArc(rect, -90f, 360f * progress, false, arcPaint)
        }

        val cx = w / 2f
        val cy = h / 2f
        textPaint.textSize = min(w, h) * 0.24f
        val pct = (progress * 100).roundToInt()
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText("$pct%", cx, baseline, textPaint)

        label?.let {
            subPaint.textSize = min(w, h) * 0.075f
            val subBaseline = baseline + textPaint.textSize * 0.62f + subPaint.textSize * 0.2f
            canvas.drawText(it, cx, subBaseline, subPaint)
        }
    }
}
