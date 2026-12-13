package com.gabigod.voltbattery.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.gabigod.voltbattery.R
import com.gabigod.voltbattery.VoltApp
import com.gabigod.voltbattery.data.SessionRow
import com.gabigod.voltbattery.data.SessionStats
import com.gabigod.voltbattery.databinding.FragmentHistoryBinding
import com.gabigod.voltbattery.databinding.ItemSessionBinding
import com.gabigod.voltbattery.util.Fmt
import java.util.Locale

/** "Histórico" tab: KPIs de 7 dias, gráfico 24h, resumo de hoje e lista de sessões. */
class HistoryFragment : Fragment() {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        try {
            refresh()
        } catch (t: Throwable) {
            android.util.Log.e("VoltUI", "history refresh failed", t)
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun refresh() {
        val b = _binding ?: return
        val db = (requireActivity().application as VoltApp).db

        val since = System.currentTimeMillis() - 24L * 3600 * 1000
        b.chart.setSamples(db.samplesSince(since))

        val today = db.totalsSince(Fmt.startOfToday())
        b.todayTotals.text = buildString {
            append("Hoje: ")
            append(Fmt.mah(today.dischargeMah))
            append(" descarregados · ")
            append(Fmt.mah(today.chargeMah))
            append(" carregados")
        }

        // KPIs dos últimos 7 dias
        val weekAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        val recent = db.recentSessions(60).filter { it.startTs >= weekAgo }
        if (recent.isEmpty()) {
            b.kpiTotal.text = "—"
            b.kpiAvg.text = "—"
            b.kpiScreen.text = "—"
            b.kpiSess.text = "0"
            b.kpiSessNote.text = "nenhuma sessão ainda"
        } else {
            val discharged = recent
                .filter { it.type == SessionStats.TYPE_DISCHARGE }
                .sumOf { it.mah.toDouble() }
                .toFloat()
            val screenS = recent.sumOf { it.screenOnS }
            val charges = recent.count { it.type == SessionStats.TYPE_CHARGE }
            b.kpiTotal.text = Fmt.mah(discharged)
            b.kpiAvg.text = Fmt.mah(discharged / 7f)
            b.kpiScreen.text = if (screenS > 0) Fmt.duration(screenS * 1000) else "—"
            b.kpiSess.text = recent.size.toString()
            b.kpiSessNote.text = "$charges recargas"
        }

        val sessions = db.recentSessions(60)
        if (sessions.isEmpty()) {
            b.emptyState.visibility = View.VISIBLE
            b.list.visibility = View.GONE
        } else {
            b.emptyState.visibility = View.GONE
            b.list.visibility = View.VISIBLE
            b.list.layoutManager = LinearLayoutManager(requireContext())
            b.list.adapter = SessionAdapter(sessions)
            b.list.isNestedScrollingEnabled = false
        }
    }

    private class SessionAdapter(private val items: List<SessionRow>) :
        RecyclerView.Adapter<SessionAdapter.Holder>() {

        class Holder(val binding: ItemSessionBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemSessionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val s = items[position]
            val b = holder.binding
            val charging = s.type == SessionStats.TYPE_CHARGE

            b.itemIcon.setImageResource(
                if (charging) R.drawable.ic_charge else R.drawable.ic_discharge
            )
            b.itemIcon.setColorFilter(
                if (charging) android.graphics.Color.rgb(201, 247, 107)
                else android.graphics.Color.rgb(255, 197, 104)
            )
            b.itemTitle.text = if (charging) "Carga" else "Descarga"
            b.itemTime.text = Fmt.dateTime(s.startTs)
            b.itemDetail.text = buildString {
                append(Fmt.duration(s.durationMs))
                append(" · ")
                append(Fmt.mah(s.mah))
                append(" · ")
                append("${s.startLevel}% → ${s.endLevel}%")
                if (!charging && s.screenOnS + s.screenOffS > 0) {
                    val share = s.screenOnS * 100 / (s.screenOnS + s.screenOffS)
                    append(" · ${share}% na tela")
                }
            }
            b.itemEnergy.text = String.format(Locale("pt", "BR"), "%.2f Wh", s.energyWh)
        }
    }
}
