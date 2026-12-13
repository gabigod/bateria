package com.gabigod.voltbattery.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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

    companion object {
        private const val MAX = 1000
        val DEFAULT_COLOR: Int = Color.rgb(201, 247, 107)
    }
}
