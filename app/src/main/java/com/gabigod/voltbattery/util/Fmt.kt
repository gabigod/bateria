package com.gabigod.voltbattery.util

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Number/date formatting pinned to pt-BR so the UI reads naturally on any device locale. */
object Fmt {

    private val LOCALE = Locale("pt", "BR")

    /** -585.4f -> "-585 mA" */
    fun ma(v: Float): String = String.format(LOCALE, "%,.0f mA", v)

    /** -2.31f -> "-2,3 W" */
    fun w(v: Float): String = String.format(LOCALE, "%,.1f W", v)

    /** 84.2f -> "84 mAh" */
    fun mah(v: Float): String = String.format(LOCALE, "%,.0f mAh", v)

    /** 34.8f -> "34,8 °C" */
    fun temp(c: Float): String = String.format(LOCALE, "%.1f °C", c)

    /** 3936 -> "3.936 mV" */
    fun mv(v: Int): String = String.format(LOCALE, "%,.0f mV", v.toFloat())

    /** 1.83f -> "1,8%/h" (sign preserved for discharge rates) */
    fun rate(r: Float): String = String.format(LOCALE, "%.1f%%/h", r)

    /** 57 -> "57%" */
    fun pct(v: Int): String = "$v%"

    /** Milliseconds -> "45s" / "7min" / "1h 7min" / "14h 16min" / "2d 4h" */
    fun duration(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        return when {
            totalSec < 60 -> "${totalSec}s"
            totalSec < 3600 -> "${totalSec / 60}min"
            totalSec < 48 * 3600 -> {
                val h = totalSec / 3600
                val m = (totalSec % 3600) / 60
                if (m == 0L) "${h}h" else "${h}h ${m}min"
            }
            else -> {
                val d = totalSec / 86400
                val h = (totalSec % 86400) / 3600
                if (h == 0L) "${d}d" else "${d}d ${h}h"
            }
        }
    }

    /** Hours (possibly fractional) -> duration string; -1/NaN -> "—". */
    fun hoursLeft(hours: Float): String {
        if (hours.isNaN() || hours <= 0f || hours > 24 * 365) return "—"
        return duration((hours * 3600_000L).toLong())
    }

    /** 0.33f -> "0,33 Wh" */
    fun wh(v: Float): String = String.format(LOCALE, "%.2f Wh", v)

    /** 14:32 */
    fun clock(ts: Long): String {
        val c = java.util.Calendar.getInstance(LOCALE).apply { timeInMillis = ts }
        return String.format(LOCALE, "%02d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
    }

    /** "12 dez, 14:32" */
    fun dateTime(ts: Long): String {
        val c = java.util.Calendar.getInstance(LOCALE).apply { timeInMillis = ts }
        val month = MONTHS[c.get(java.util.Calendar.MONTH)]
        return String.format(
            LOCALE, "%d %s, %02d:%02d",
            c.get(java.util.Calendar.DAY_OF_MONTH), month,
            c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE)
        )
    }

    /** Midnight of the current day. */
    fun startOfToday(): Long {
        val c = java.util.Calendar.getInstance(LOCALE).apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return c.timeInMillis
    }

    /** Rounded absolute value without unit, used for compact badges. */
    fun absInt(v: Float): Int = abs(v).roundToInt()

    private val MONTHS = arrayOf(
        "jan", "fev", "mar", "abr", "mai", "jun",
        "jul", "ago", "set", "out", "nov", "dez"
    )
}
