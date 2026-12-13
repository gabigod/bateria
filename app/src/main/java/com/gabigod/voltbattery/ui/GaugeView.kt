package com.gabigod.voltbattery.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.gabigod.voltbattery.R
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Progress ring no estilo do design Volt: trilho fino, arco com gradiente,
 * halo (glow) por baixo, ponto luminoso no fim e número em Space Grotesk.
 */
class GaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private var progress = 0f // 0..1
    private var fromColor = Color.rgb(212, 255, 125) // #D4FF7D
    private var toColor = Color.rgb(143, 206, 66)    // #8FCE42
    private var label: String? = null
    private var shaderW = 0f
    private var shaderH = 0f

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.rgb(41, 48, 35)
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(243, 255, 223)
        style = Paint.Style.FILL
    }
    private val dotRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(16, 19, 14)
        style = Paint.Style.STROKE
    }
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(241, 245, 234)
        textAlign = Paint.Align.LEFT
        typeface = Typeface.create(resources.getFont(R.font.space_grotesk), Typeface.NORMAL)
    }
    private val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(201, 247, 107)
        textAlign = Paint.Align.LEFT
        typeface = Typeface.create(resources.getFont(R.font.space_grotesk), Typeface.NORMAL)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(152, 162, 145)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(resources.getFont(R.font.manrope), Typeface.NORMAL)
    }
    private val rect = RectF()

    fun setProgress(p: Float) {
        progress = p.coerceIn(0f, 1f)
        invalidate()
    }

    fun setGradient(from: Int, to: Int) {
        fromColor = from
        toColor = to
        shaderW = 0f // força recriar o shader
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
        if (w <= 0f || h <= 0f) return
        val size = min(w, h)
        val stroke = size * 0.065f

        trackPaint.strokeWidth = stroke
        arcPaint.strokeWidth = stroke
        glowPaint.strokeWidth = stroke * 2.6f
        dotRingPaint.strokeWidth = dp(1.6f)

        val pad = stroke / 2f + size * 0.05f
        rect.set(pad, pad, w - pad, h - pad)

        if (shaderW != w || shaderH != h) {
            shaderW = w
            shaderH = h
            arcPaint.shader = LinearGradient(
                0f, 0f, w, h, fromColor, toColor, Shader.TileMode.CLAMP
            )
            glowPaint.color = Color.argb(52, Color.red(fromColor), Color.green(fromColor), Color.blue(fromColor))
        }

        canvas.drawArc(rect, 0f, 360f, false, trackPaint)
        if (progress > 0.001f) {
            canvas.drawArc(rect, -90f, 360f * progress, false, glowPaint)
            canvas.drawArc(rect, -90f, 360f * progress, false, arcPaint)
        }

        val cx = w / 2f
        val cy = h / 2f

        // ponto luminoso no fim do arco
        if (progress > 0.001f) {
            val angle = (-90f + 360f * progress) * Math.PI / 180.0
            val radius = rect.width() / 2f
            val dx = (cx + radius * Math.cos(angle)).toFloat()
            val dy = (cy + radius * Math.sin(angle)).toFloat()
            canvas.drawCircle(dx, dy, stroke * 0.42f, dotPaint)
            canvas.drawCircle(dx, dy, stroke * 0.42f, dotRingPaint)
        }

        // número + "%"
        val pct = (progress * 100).roundToInt()
        numberPaint.textSize = size * 0.30f
        pctPaint.textSize = size * 0.13f
        val num = pct.toString()
        val numW = numberPaint.measureText(num)
        val pctW = pctPaint.measureText("%")
        val gap = size * 0.015f
        val totalW = numW + gap + pctW
        val startX = cx - totalW / 2f
        val numberBaseline = cy - (numberPaint.descent() + numberPaint.ascent()) / 2f
        canvas.drawText(num, startX, numberBaseline, numberPaint)
        canvas.drawText("%", startX + numW + gap, numberBaseline - size * 0.07f, pctPaint)

        // rótulo abaixo
        label?.let {
            subPaint.textSize = size * 0.065f
            val subBaseline = numberBaseline + size * 0.155f
            canvas.drawText(it, cx, subBaseline, subPaint)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
