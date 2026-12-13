package com.gabigod.voltbattery.ui

import android.graphics.Color

/**
 * Cores semânticas no estilo AccuBattery: barra amarela para corrente,
 * vermelha quando a taxa/tempo está ruim, verde quando está bom.
 */
object Palette {
    val lime: Int = Color.rgb(201, 247, 107)
    val yellow: Int = Color.rgb(255, 214, 64)
    val red: Int = Color.rgb(255, 82, 82)
    val green: Int = Color.rgb(126, 211, 33)
    val amber: Int = Color.rgb(255, 197, 104)
    val orange: Int = Color.rgb(255, 159, 10)
    val lilac: Int = Color.rgb(189, 169, 255)
    val mint: Int = Color.rgb(121, 223, 177)

    /** Corrente: sempre amarela, como no AccuBattery. */
    fun current(ma: Float): Int = yellow

    /** Taxa de descarga %/h: verde ≤3, amarelo ≤8, vermelho acima. */
    fun rate(ratePerH: Float): Int = when {
        ratePerH < 0f -> lime
        ratePerH <= 3f -> green
        ratePerH <= 8f -> yellow
        else -> red
    }

    /** Temperatura: verde <35°, amarelo <40°, vermelho ≥40°. */
    fun temp(c: Float): Int = when {
        c < 35f -> green
        c < 40f -> yellow
        else -> red
    }

    /** Tensão: verde alta, amarelo média, vermelho baixa. */
    fun volt(mv: Int): Int = when {
        mv >= 3900 -> green
        mv >= 3600 -> lime
        mv >= 3400 -> yellow
        else -> red
    }
}
