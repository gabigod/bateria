package com.gabigod.voltbattery.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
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

    private val listener: (Snapshot) -> Unit = { snap ->
        try {
            render(snap)
        } catch (t: Throwable) {
            android.util.Log.e("VoltUI", "render live failed", t)
        }
    }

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
        binding.btnGrantUsage.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (t: Throwable) {
                android.util.Log.e("VoltUI", "open usage settings failed", t)
            }
        }
        BatteryLive.addListener(listener)
        try {
            render(BatteryLive.snap)
            renderAppUsage()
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
        // Barras com gradiente dinâmico: verde tranquilo → vermelho crítico.
        val currentSev = (abs(s.currentMa) / 3000f).coerceIn(0f, 1f)
        b.rowCurrent.setStatGradient(
            "Corrente da bateria",
            "${Fmt.w(powerW)} / ${Fmt.ma(s.currentMa)}",
            abs(s.currentMa) / 3000f,
            currentSev
        )
        val rate = s.rates.combined
        b.rowRate.setStatGradient(
            "Uso médio da bateria",
            if (rate >= 0f) Fmt.rate(-rate) else "—",
            if (rate >= 0f) rate / 10f else null,
            if (rate >= 0f) (rate / 12f).coerceIn(0f, 1f) else 0f
        )
        b.rowTemp.setStatGradient(
            "Temperatura",
            Fmt.temp(s.tempC),
            (s.tempC - 15f) / 30f,
            ((s.tempC - 20f) / 25f).coerceIn(0f, 1f)
        )
        b.rowVoltage.setStatGradient(
            "Tensão",
            Fmt.mv(s.voltageMv),
            (s.voltageMv - 3300) / 1100f,
            ((4200f - s.voltageMv) / 900f).coerceIn(0f, 1f)
        )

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

    /** Consome UsageStats (requer "Acesso ao uso dos apps" concedido). */
    private fun renderAppUsage() {
        val b = _binding ?: return
        if (!hasUsageAccess()) {
            b.btnGrantUsage.visibility = View.VISIBLE
            b.usageHint.visibility = View.VISIBLE
            b.usageList.visibility = View.GONE
            return
        }
        b.btnGrantUsage.visibility = View.GONE
        b.usageHint.visibility = View.GONE
        b.usageList.visibility = View.VISIBLE
        try {
            val ctx = requireContext()
            val usm = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)
            val start = Fmt.startOfToday()
            val now = System.currentTimeMillis()
            val all = usm?.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY, start, now)
                .orEmpty()
                .filter { it.totalTimeInForeground > 0 }
            val total = all.sumOf { it.totalTimeInForeground }
            val todayMah = (requireActivity().application as VoltApp).db.totalsSince(start).dischargeMah
            val top = all.sortedByDescending { it.totalTimeInForeground }.take(6)
            val pm = ctx.packageManager

            b.usageList.removeAllViews()
            if (top.isEmpty() || total <= 0) {
                b.usageList.addView(
                    android.widget.TextView(ctx).apply {
                        text = "Sem dados de uso ainda — abra alguns apps e volte para cá."
                        setTextSize(12f)
                        setTextColor(Color.rgb(108, 117, 107))
                    }
                )
                return
            }
            for (st in top) {
                val label = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(st.packageName, 0)).toString()
                } catch (_: Throwable) {
                    st.packageName
                }
                val share = st.totalTimeInForeground.toFloat() / total
                val mah = todayMah * share
                val mins = st.totalTimeInForeground / 60_000L
                val timeStr = if (mins >= 60) "${mins / 60}h ${mins % 60}min" else "${mins}min"

                val row = layoutInflater.inflate(R.layout.item_app_usage, b.usageList, false)
                row.findViewById<android.widget.TextView>(R.id.appUsageName).text = label
                row.findViewById<android.widget.TextView>(R.id.appUsageTime).text = timeStr
                row.findViewById<android.widget.TextView>(R.id.appUsageMah).text =
                    if (todayMah > 0f) Fmt.mah(mah) else "—"
                b.usageList.addView(row)
            }
        } catch (t: Throwable) {
            android.util.Log.e("VoltUI", "usage stats failed", t)
        }
    }

    private fun hasUsageAccess(): Boolean = try {
        val ctx = requireContext()
        val am = ctx.getSystemService(android.app.AppOpsManager::class.java)
        val mode = am?.checkOpNoThrow(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            ctx.packageName
        )
        mode == android.app.AppOpsManager.MODE_ALLOWED
    } catch (_: Throwable) {
        false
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
