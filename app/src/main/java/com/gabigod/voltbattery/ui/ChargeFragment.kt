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
import com.gabigod.voltbattery.databinding.FragmentChargeBinding
import com.gabigod.voltbattery.util.Fmt
import kotlin.math.abs

/** "Carregar" tab: ring âmbar, tempo até 100%, resumo da sessão e curva de carga. */
class ChargeFragment : Fragment() {

    private var _binding: FragmentChargeBinding? = null
    private val binding get() = _binding!!

    private val listener: (Snapshot) -> Unit = { snap -> render(snap) }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentChargeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        // Proteção: avisar ao atingir 80%.
        val prefs = (requireActivity().application as VoltApp).prefs
        binding.swNotify80.isChecked = prefs.notifyAt80
        binding.swNotify80.setOnCheckedChangeListener { _, checked -> prefs.notifyAt80 = checked }
        BatteryLive.addListener(listener)
        try {
            render(BatteryLive.snap)
            renderLastCharge()
        } catch (t: Throwable) {
            android.util.Log.e("VoltUI", "render charge failed", t)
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
        val charging = s.isCharging

        b.gauge.setProgress(s.level / 100f)
        b.gauge.setGradient(Color.rgb(255, 225, 154), Color.rgb(201, 247, 107)) // #FFE19A → #C9F76B
        b.gauge.setLabel(if (charging) Fmt.ma(s.currentMa) else null)

        if (charging) {
            b.statusTitle.text = "●  CARREGADOR CONECTADO"
            b.statusTitle.setTextColor(Color.rgb(201, 247, 107))
        } else {
            b.statusTitle.text = "DESCONECTADO"
            b.statusTitle.setTextColor(Color.rgb(152, 162, 145))
        }

        val sess = s.session
        val isChargeSession = sess.type == SessionStats.TYPE_CHARGE && charging

        // Time to full
        if (charging && s.level < 100) {
            val remainingFraction = (100 - s.level) / 100f
            val hours = if (s.fullMah > 0f) {
                val rateMa = chargeRate(s)
                if (rateMa > 10f) (s.fullMah * remainingFraction) / rateMa else -1f
            } else -1f
            b.timeToFull.text = Fmt.hoursLeft(hours)
        } else if (s.level >= 100) {
            b.timeToFull.text = "concluído"
        } else {
            b.timeToFull.text = "—"
        }

        b.addedMah.text = if (isChargeSession) Fmt.mah(sess.mah) else "—"
        b.speedValue.text =
            if (charging) "${Fmt.ma(s.currentMa)} · ${Fmt.w((s.voltageMv / 1000f) * s.currentMa / 1000f)}"
            else "—"
        b.chargeTime.text =
            if (isChargeSession) Fmt.duration(System.currentTimeMillis() - sess.startTs) else "—"

        // Curva de carregamento (últimos 30 min de corrente)
        b.chargeCurve.setData(BatteryLive.currentWindow(30 * 60_000L).map { abs(it) },
            Color.rgb(255, 197, 104))

        b.rowCurrent.setStat(
            "Corrente de carga",
            if (charging) Fmt.ma(s.currentMa) else "desconectado",
            if (charging) abs(s.currentMa) / 3000f else null,
            Color.rgb(201, 247, 107)
        )
        b.rowTemp.setStat("Temperatura", Fmt.temp(s.tempC), (s.tempC - 15f) / 30f, Palette.temp(s.tempC))
        b.rowVoltage.setStat("Tensão", Fmt.mv(s.voltageMv), (s.voltageMv - 3300) / 1100f, Palette.volt(s.voltageMv))
        b.rowAdded.setStat(
            "Nesta sessão",
            if (isChargeSession) "${Fmt.mah(sess.mah)} · ${Fmt.duration(System.currentTimeMillis() - sess.startTs)}" else "—",
            if (isChargeSession && s.fullMah > 0f) sess.mah / s.fullMah else null
        )

        // Show/hide the "waiting for charger" hint.
        b.hintPlugged.visibility = if (charging) View.GONE else View.VISIBLE
    }

    private fun chargeRate(s: Snapshot): Float {
        // Instantaneous current when sane, otherwise the session's average.
        return when {
            s.currentMa > 10f -> s.currentMa
            s.session.avgCurrentMa > 10f -> s.session.avgCurrentMa
            else -> 0f
        }
    }

    private fun renderLastCharge() {
        val b = _binding ?: return
        val db = (requireActivity().application as VoltApp).db
        val last = db.recentSessions(40).firstOrNull { it.type == SessionStats.TYPE_CHARGE && !it.isOpen }
        if (last == null) {
            b.lastChargeCard.visibility = View.GONE
            return
        }
        b.lastChargeCard.visibility = View.VISIBLE
        b.lastChargeTitle.text = "Última carga"
        b.lastChargeDetail.text = buildString {
            append(Fmt.dateTime(last.startTs))
            append(" · ")
            append(Fmt.mah(last.mah))
            append(" · ")
            append(Fmt.duration(last.durationMs))
            append(" · ")
            append("${last.startLevel}% → ${last.endLevel}%")
        }
    }
}
