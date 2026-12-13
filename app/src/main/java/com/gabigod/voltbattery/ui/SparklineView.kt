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
import com.gabigod.voltbattery.R

/**
 * Sparkline suave no estilo do design Volt: spline cúbica, preenchimento em
 * degradê e ponto luminoso no fim da série.
 */
class SparklineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private var values: FloatArray = FloatArray(0)
    private var lineColor: Int = Color.rgb(201, 247, 107)

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dp(2f)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dotRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.rgb(16, 19, 14)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()
    private val fillPath = Path()

    /** Recebe a série (valores em mA, por exemplo) e a cor da linha. */
    fun setData(series: Collection<Float>, color: Int = Color.rgb(201, 247, 107)) {
        lineColor = color
        // reamostra para no máximo ~240 pontos (suficiente para a curva)
        val src = series.toFloatArray()
        values = if (src.size <= 240) src else {
            val stride = src.size / 240 + 1
            val out = FloatArray((src.size + stride - 1) / stride)
            var i = 0
            var j = 0
            while (i < src.size) {
                out[j++] = src[i]
                i += stride
            }
            out.copyOf(j)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || values.size < 2) return

        val padY = dp(10f)
        var min = Float.MAX_VALUE
        var max = -Float.MAX_VALUE
        for (v in values) {
            if (v < min) min = v
            if (v > max) max = v
        }
        val range = (max - min).let { if (it == 0f) 1f else it }
        val pts = FloatArray(values.size * 2)
        for (i in values.indices) {
            pts[i * 2] = (i.toFloat() / (values.size - 1)) * w
            pts[i * 2 + 1] = h - padY - ((values[i] - min) / range) * (h - padY * 2)
        }

        // spline cúbica suave (Catmull-Rom → Bézier)
        path.reset()
        path.moveTo(pts[0], pts[1])
        val k = 1f / 6.2f
        var i = 0
        while (i < values.size - 1) {
            val i0 = if (i == 0) 0 else i - 1
            val i1 = i
            val i2 = i + 1
            val i3 = if (i + 2 < values.size) i + 2 else values.size - 1
            val p0x = pts[i0 * 2]; val p0y = pts[i0 * 2 + 1]
            val p1x = pts[i1 * 2]; val p1y = pts[i1 * 2 + 1]
            val p2x = pts[i2 * 2]; val p2y = pts[i2 * 2 + 1]
            val p3x = pts[i3 * 2]; val p3y = pts[i3 * 2 + 1]
            path.cubicTo(
                p1x + (p2x - p0x) * k, p1y + (p2y - p0y) * k,
                p2x - (p3x - p1x) * k, p2y - (p3y - p1y) * k,
                p2x, p2y
            )
            i++
        }

        // preenchimento
        fillPath.reset()
        fillPath.addPath(path)
        fillPath.lineTo(pts[(values.size - 1) * 2], h)
        fillPath.lineTo(pts[0], h)
        fillPath.close()
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            Color.argb(70, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor)),
            Color.argb(0, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor)),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(fillPath, fillPaint)

        linePaint.color = lineColor
        canvas.drawPath(path, linePaint)

        // ponto luminoso no fim
        val lx = pts[(values.size - 1) * 2]
        val ly = pts[(values.size - 1) * 2 + 1]
        canvas.drawCircle(lx, ly, dp(5.5f), dotRingPaint)
        dotPaint.color = lineColor
        canvas.drawCircle(lx, ly, dp(3f), dotPaint)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
