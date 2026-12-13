package com.gabigod.voltbattery.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * Barras de consumo diário (últimos7 dias) estilo AccuBattery:
 * dia atual em degradê lime, demais em verde escuro.
 */
class DailyBarsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Pares (rótulo, mAh) em ordem cronológica — o último é o dia atual. */
    private var data: List<Pair<String, Float>> = emptyList()

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(8.5f)
        textAlign = Paint.Align.CENTER
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(9f)
        textAlign = Paint.Align.CENTER
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(108, 117, 107)
        textSize = dp(11f)
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    private val inactive = Color.rgb(51, 61, 45)   // #333D2D
    private val lime = Color.rgb(201, 247, 107)     // #C9F76B
    private val limeDark = Color.rgb(126, 211, 33)  // #7ED321

    fun setData(items: List<Pair<String, Float>>) {
        data = items
        invalidate()
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (data.isEmpty()) {
            canvas.drawText("Sem consumo registrado", width / 2f, height / 2f, emptyPaint)
            return
        }

        val padL = dp(6f)
        val padR = dp(6f)
        val padT = dp(16f)
        val padB = dp(18f)
        val chartW = width - padL - padR
        val chartH = height - padT - padB
        val slot = chartW / data.size
        val barW = slot * 0.52f

        var maxV = 1f
        for ((_, v) in data) if (v > maxV) maxV = v

        for ((i, item) in data.withIndex()) {
            val (label, v) = item
            val cx = padL + slot * i + slot / 2f
            val barH = if (v <= 0f) 0f else (v / maxV) * chartH * 0.96f
            val isLast = i == data.lastIndex

            if (barH > 0f) {
                if (isLast) {
                    barPaint.shader = LinearGradient(
                        0f, padT, 0f, padT + chartH,
                        lime, limeDark, Shader.TileMode.CLAMP
                    )
                } else {
                    barPaint.shader = null
                    barPaint.color = inactive
                }
                val r = dp(4f)
                rect.set(cx - barW / 2f, padT + chartH - barH, cx + barW / 2f, padT + chartH)
                canvas.drawRoundRect(rect, r, r, barPaint)

                valuePaint.color = if (isLast) Color.rgb(241, 245, 234) else Color.rgb(108, 117, 107)
                canvas.drawText(shortNum(v), cx, padT + chartH - barH - dp(5f), valuePaint)
            }

            labelPaint.color = if (isLast) lime else Color.rgb(108, 117, 107)
            canvas.drawText(label, cx, height - dp(4f), labelPaint)
        }
    }

    private fun shortNum(v: Float): String {
        val a = kotlin.math.abs(v)
        return when {
            a >= 10000 -> String.format("%.0f", v)
            a >= 100 -> String.format("%.0f", v)
            else -> String.format("%.1f", v).replace('.', ',')
        }
    }
}
