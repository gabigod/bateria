package com.gabigod.voltbattery.ui

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.gabigod.voltbattery.data.BatteryLive
import com.gabigod.voltbattery.data.SessionStats
import com.gabigod.voltbattery.data.Snapshot
import com.gabigod.voltbattery.databinding.FragmentDischargeBinding
import com.gabigod.voltbattery.util.Fmt
import kotlin.math.abs

/** "Descarregando" tab: gauge, time estimates, live discharge status and usage totals. */
class DischargeFragment : Fragment() {

    private var _binding: FragmentDischargeBinding? = null
    private val binding get() = _binding!!

    private val listener: (Snapshot) -> Unit = { snap -> render(snap) }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDischargeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        BatteryLive.addListener(listener)
        try {
            render(BatteryLive.snap)
        } catch (t: Throwable) {
            android.util.Log.e("VoltUI", "render discharge failed", t)
        }
    }

    override fun onStop() {
        BatteryLive.removeListener(listener)
        super.onStop()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun render(s: Snapshot) {
        val b = _binding ?: return

        val level = s.level
        val color = when {
            s.isCharging -> Color.rgb(126, 211, 33)
            level <= 15 -> Color.rgb(255, 159, 10)
            else -> Color.rgb(126, 211, 33)
        }
        b.gauge.setProgress(level / 100f, color)
        b.gauge.setLabel(null)

        // "A bateria em 57% dura"
        val head = "A bateria em $level% dura"
        b.headline.text = head

        // Three time estimates: combined / screen on / screen off.
        val remainingFraction = (100 - level) / 100f
        b.estCombinedValue.text = Fmt.hoursLeft(hoursFor(s.rates.combined, remainingFraction, s))
        b.estScreenValue.text = Fmt.hoursLeft(hoursFor(s.rates.screenOn, remainingFraction, s))
        b.estIdleValue.text = Fmt.hoursLeft(hoursFor(s.rates.screenOff, remainingFraction, s))

        // Status de descarga
        val powerW = (s.voltageMv / 1000f) * s.currentMa / 1000f
        b.rowCurrent.setStat(
            "Corrente da bateria",
            "${Fmt.w(powerW)} / ${Fmt.ma(s.currentMa)}",
            abs(s.currentMa) / 3000f,
            Color.rgb(255, 214, 64)
        )
        val rate = s.rates.combined
        b.rowRate.setStat(
            "Uso médio da bateria",
            if (rate >= 0f) Fmt.rate(-rate) else "—",
            if (rate >= 0f) rate / 10f else null
        )
        b.rowTemp.setStat(
            "Temperatura",
            Fmt.temp(s.tempC),
            (s.tempC - 15f) / 30f
        )
        b.rowVoltage.setStat(
            "Tensão",
            Fmt.mv(s.voltageMv),
            (s.voltageMv - 3300) / 1100f
        )

        // Uso da bateria
        val sess = s.session
        val levelDrop = (sess.startLevel - level).coerceAtLeast(0)
        val dropPct = if (sess.startLevel > 0) levelDrop else 0
        b.totalPercent.text = "$dropPct%"
        b.totalDetail.text = if (sess.startTs > 0L)
            "${Fmt.mah(sess.mah)} em ${Fmt.duration(System.currentTimeMillis() - sess.startTs)}"
        else "—"

        b.screenMah.text = Fmt.mah(sess.screenOnMah)
        b.screenShare.text = "${Fmt.duration(sess.screenOnS * 1000)} na tela"

        b.sleepTime.text = Fmt.duration(sess.screenOffS * 1000)
        val totalS = sess.screenOnS + sess.screenOffS
        val sleepShare = if (totalS > 0) (sess.screenOffS * 100 / totalS).toInt() else 0
        b.sleepShare.text = "$sleepShare% do tempo com a tela desligada"

        b.energyDetail.text = "${Fmt.wh(sess.energyWh)} · média ${Fmt.ma(sess.avgCurrentMa)}"
    }

    /** Converts a %/h rate into hours left, or -1 when unknown. */
    private fun hoursFor(ratePctPerH: Float, remainingFraction: Float, s: Snapshot): Float {
        if (ratePctPerH <= 0f) return -1f
        val remainingPct = 100f * remainingFraction
        // Prefer mAh-based estimate when full capacity is known.
        if (s.fullMah > 0f && s.session.type == SessionStats.TYPE_DISCHARGE) {
            val remainingMah = s.fullMah * remainingFraction
            val mahPerH = s.fullMah * ratePctPerH / 100f
            if (mahPerH > 1f) return remainingMah / mahPerH
        }
        return remainingPct / ratePctPerH
    }
}
