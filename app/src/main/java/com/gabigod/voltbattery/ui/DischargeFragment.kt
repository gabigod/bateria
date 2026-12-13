package com.gabigod.voltbattery.ui

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.gabigod.voltbattery.R
import com.gabigod.voltbattery.VoltApp
import com.gabigod.voltbattery.data.BatteryLive
import com.gabigod.voltbattery.data.SessionStats
import com.gabigod.voltbattery.data.Snapshot
import com.gabigod.voltbattery.databinding.FragmentDischargeBinding
import com.gabigod.voltbattery.util.Fmt
import com.gabigod.voltbattery.util.Notif
import kotlin.math.abs

/** "Ao vivo" tab: ring de previsão, energia consumida, status, sparkline e notificação. */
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
        binding.btnHealth.setOnClickListener {
            (requireActivity() as? MainActivity)?.goToTab(MainActivity.TAB_HEALTH)
        }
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
        b.gauge.setProgress(level / 100f)
        b.gauge.setGradient(Color.rgb(212, 255, 125), Color.rgb(143, 206, 66)) // #D4FF7D → #8FCE42
        b.gauge.setLabel("bateria restante")

        val remainingFraction = (100 - level) / 100f
        val hoursComb = hoursFor(s.rates.combined, remainingFraction, s)

        b.headline.text = "Com $level% de carga, sua bateria dura"
        b.heroTitle.text =
            if (hoursComb > 0f) "até ${Fmt.hoursLeft(hoursComb)}" else "—"

        // Três estimativas (tela / combinado / repouso).
        b.estScreenValue.text = Fmt.hoursLeft(hoursFor(s.rates.screenOn, remainingFraction, s))
        b.estCombinedValue.text = Fmt.hoursLeft(hoursFor(s.rates.combined, remainingFraction, s))
        b.estIdleValue.text = Fmt.hoursLeft(hoursFor(s.rates.screenOff, remainingFraction, s))

        val prefs = (requireActivity().application as VoltApp).prefs
        val cap = when {
            s.fullMah > 0f -> s.fullMah
            prefs.designCapacityMah > 0 -> prefs.designCapacityMah.toFloat()
            else -> 0f
        }
        b.capacityLine.text =
            if (cap > 0f) "${Fmt.mah(cap)} de capacidade útil" else "capacidade não aferida"

        // Status da descarga
        val powerW = (s.voltageMv / 1000f) * s.currentMa / 1000f
        b.rowCurrent.setStat(
            "Corrente da bateria",
            "${Fmt.w(powerW)} / ${Fmt.ma(s.currentMa)}",
            abs(s.currentMa) / 3000f,
            Palette.current(s.currentMa)
        )
        val rate = s.rates.combined
        b.rowRate.setStat(
            "Uso médio da bateria",
            if (rate >= 0f) Fmt.rate(-rate) else "—",
            if (rate >= 0f) rate / 10f else null,
            if (rate >= 0f) Palette.rate(rate) else Palette.lime
        )
        b.rowTemp.setStat("Temperatura", Fmt.temp(s.tempC), (s.tempC - 15f) / 30f, Palette.temp(s.tempC))
        b.rowVoltage.setStat("Tensão", Fmt.mv(s.voltageMv), (s.voltageMv - 3300) / 1100f, Palette.volt(s.voltageMv))

        // Energia consumida
        val sess = s.session
        val levelDrop = (sess.startLevel - level).coerceAtLeast(0)
        b.totalPercent.text = "$levelDrop%"
        b.totalDetail.text = if (sess.startTs > 0L)
            "${Fmt.mah(sess.mah)} em ${Fmt.duration(System.currentTimeMillis() - sess.startTs)}"
        else "—"
        b.energyBar.progress = if (cap > 0f) (sess.mah / cap * 1000f).toInt().coerceIn(0, 1000) else 0

        b.screenMah.text = Fmt.mah(sess.screenOnMah)
        b.screenMah.setTextColor(Palette.orange)
        b.screenShare.text = "${Fmt.duration(sess.screenOnS * 1000)} na tela"

        b.sleepTime.text = Fmt.duration(sess.screenOffS * 1000)
        b.sleepTime.setTextColor(Palette.lilac)
        val totalS = sess.screenOnS + sess.screenOffS
        val sleepShare = if (totalS > 0) (sess.screenOffS * 100 / totalS).toInt() else 0
        b.sleepShare.text = "$sleepShare% do tempo"

        b.energyDetail.text = "${Fmt.wh(sess.energyWh)} · média ${Fmt.ma(sess.avgCurrentMa)}"

        // Consumo em tempo real (sparkline dos últimos 5 min)
        val win = BatteryLive.currentWindow(5 * 60_000L)
        b.rtBig.text = Fmt.ma(s.currentMa).removeSuffix(" mA")
        if (win.isNotEmpty()) {
            val peak = win.maxBy { abs(it) }
            val avg = win.average().toFloat()
            b.rtPeak.text = "pico ${Fmt.ma(abs(peak)).removePrefix("+").removeSuffix(" mA")} mA"
            b.rtAvg.text = "média ${Fmt.ma(abs(avg)).removePrefix("+").removeSuffix(" mA")} mA"
        } else {
            b.rtPeak.text = "pico —"
            b.rtAvg.text = "média —"
        }
        b.rtPower.text = Fmt.w(abs(powerW)).removePrefix("+")
        b.rtDrain.text = if (rate >= 0f) Fmt.rate(-rate) else "—"
        b.rtForecast.text = if (hoursComb > 0f) Fmt.hoursLeft(hoursComb) else "—"
        b.sparkLive.setData(win, Color.rgb(201, 247, 107))

        // Prévia da notificação — mesma fonte (util/Notif) da notificação real.
        val lines = Notif.lines(s)
        b.nTime.text = Fmt.clock(System.currentTimeMillis())
        b.nNow.text = lines[0]
        b.nAvg.text = lines[1]
        b.nOn.text = lines[2]
        b.nOff.text = lines[3]

        // Prévia da saúde (acesso rápido à aba Saúde).
        val design = prefs.designCapacityMah
        val hp = if (s.fullMah > 0f && design > 0f) s.fullMah / design else -1f
        b.hpGauge.setProgress(if (hp > 0f) hp else 0f)
        b.hpGauge.setGradient(0xFFA9F7C9.toInt(), 0xFFB8ED58.toInt())
        b.hpGauge.setLabel(null)
        b.hpStatus.text = when {
            hp <= 0f -> "Defina a saúde"
            hp >= 0.90f -> "Excelente"
            hp >= 0.80f -> "Boa"
            hp >= 0.70f -> "Razoável"
            else -> "Ruim"
        }
        b.hpDesc.text = if (hp > 0f) {
            "${Fmt.mah(s.fullMah)} de ${Fmt.mah(design.toFloat())} · ${s.cycleCount} ciclos"
        } else {
            "Capacidade cheia estimada após algumas descargas"
        }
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
