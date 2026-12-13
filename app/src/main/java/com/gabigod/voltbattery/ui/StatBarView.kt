package com.gabigod.voltbattery.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import com.gabigod.voltbattery.databinding.StatBarBinding

/**
 * Label / value / progress bar row used across the status cards.
 * Pass a null fraction to hide the bar (pure information row).
 */
class StatBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : LinearLayout(context, attrs, defStyle) {

    private val binding: StatBarBinding

    init {
        orientation = VERTICAL
        binding = StatBarBinding.inflate(LayoutInflater.from(context), this, true)
    }

    fun setStat(label: String, value: String, fraction: Float?, color: Int = DEFAULT_COLOR) {
        binding.statLabel.text = label
        binding.statValue.text = value
        binding.statValue.setTextColor(color) // valor colorido igual à barra (estilo AccuBattery)
        if (fraction == null) {
            binding.statBar.visibility = View.GONE
        } else {
            binding.statBar.visibility = View.VISIBLE
            binding.statBar.progress = (fraction.coerceIn(0f, 1f) * MAX).toInt()
            val d = binding.statBar.progressDrawable
            if (d is android.graphics.drawable.LayerDrawable) {
                val layer = d.findDrawableByLayerId(android.R.id.progress)
                if (layer is GradientDrawable) {
                    layer.setColor(color)
                } else {
                    layer?.setTint(color)
                }
            }
        }
    }

    /**
     * Barra com gradiente dinâmico (estilo pedido): trilho mostra a escala
     * verde→âmbar→vermelho e o preenchimento usa a cor da severidade.
     * severity:0 = tudo ok (verde),1 = crítico (vermelho).
     */
    fun setStatGradient(label: String, value: String, fraction: Float?, severity: Float) {
        binding.statLabel.text = label
        binding.statValue.text = value
        val sev = severity.coerceIn(0f, 1f)
        val color = when {
            sev >= 0.70f -> Color.rgb(255, 82, 82)   // vermelho: muito quente / gastando muito
            sev >= 0.40f -> Color.rgb(255, 197, 104) // âmbar
            else -> Color.rgb(126, 211, 33)          // verde: tranquilo
        }
        binding.statValue.setTextColor(color)
        if (fraction == null) {
            binding.statBar.visibility = View.GONE
            return
        }
        binding.statBar.visibility = View.VISIBLE
        binding.statBar.progress = (fraction.coerceIn(0f, 1f) * MAX).toInt()

        val track = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(4f)
            setGradientOrientation(GradientDrawable.Orientation.LEFT_RIGHT)
            setColors(
                intArrayOf(
                    Color.argb(60, 126, 211, 33),
                    Color.argb(60, 255, 197, 104),
                    Color.argb(60, 255, 82, 82)
                )
            )
        }
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(4f)
            setGradientOrientation(GradientDrawable.Orientation.LEFT_RIGHT)
            setColors(intArrayOf(color, darken(color)))
        }
        binding.statBar.progressDrawable = LayerDrawable(arrayOf(track, fill)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    private fun darken(c: Int): Int =
        Color.rgb(Color.red(c) * 3 / 5, Color.green(c) * 3 / 5, Color.blue(c) * 3 / 5)

    companion object {
        private const val MAX = 1000
        val DEFAULT_COLOR: Int = Color.rgb(201, 247, 107)
    }
}
