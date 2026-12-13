package com.gabigod.voltbattery.ui

import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.gabigod.voltbattery.R
import com.gabigod.voltbattery.VoltApp
import com.gabigod.voltbattery.data.BatteryLive
import com.gabigod.voltbattery.data.SessionStats
import com.gabigod.voltbattery.data.Snapshot
import com.gabigod.voltbattery.databinding.FragmentHealthBinding
import com.gabigod.voltbattery.util.Fmt
import java.util.Locale

/** "Saúde" tab: ring de saúde, capacidade estimada vs projeto, ciclos e sensores. */
class HealthFragment : Fragment() {

    private var _binding: FragmentHealthBinding? = null
    private val binding get() = _binding!!

    private val listener: (Snapshot) -> Unit = { snap -> render(snap) }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHealthBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        BatteryLive.addListener(listener)
        try {
            render(BatteryLive.snap)
            renderExtras()
        } catch (t: Throwable) {
            android.util.Log.e("VoltUI", "render health failed", t)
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
        val prefs = (requireActivity().application as VoltApp).prefs

        val full = s.fullMah
        val design = prefs.designCapacityMah
        val healthPct = if (full > 0f && design > 0) full / design * 100f else -1f

        // Ring de saúde
        b.gauge.setProgress(if (healthPct >= 0f) healthPct / 100f else 0f)
        b.gauge.setGradient(Color.rgb(169, 247, 201), Color.rgb(184, 237, 88)) // #A9F7C9 → #B8ED58
        b.gauge.setLabel("saúde")

        b.healthTitle.text = when {
            healthPct < 0f -> "Capacidade a definir"
            healthPct >= 85f -> "Sua bateria está saudável"
            healthPct >= 70f -> "Sua bateria está razoável"
            else -> "Sua bateria está desgastada"
        }
        b.healthDesc.text = if (healthPct >= 0f) {
            val loss = design - full
            val cycles = if (s.cycleCount >= 0) "${s.cycleCount} ciclos" else "vários ciclos"
            "Ela mantém ${String.format(Locale("pt", "BR"), "%.0f", healthPct)}% da capacidade " +
                "original — perda de ${Fmt.mah(loss)} em $cycles."
        } else {
            "Defina a capacidade de projeto para estimar a saúde real da bateria."
        }

        b.tileCycles.text = if (s.cycleCount >= 0) "${s.cycleCount}" else "—"
        b.tileFull.text =
            if (full > 0f) String.format(Locale("pt", "BR"), "%,.0f", full) else "—"
        b.tileTemp.text = Fmt.temp(s.tempC).replace(" °C", "°")

        b.btnDesign.setOnClickListener { showDesignDialog() }

        b.rowHealthStatus.setStat("Status da saúde", healthLabel(s.health), null)
        b.rowCycles.setStat(
            "Ciclos de carga",
            if (s.cycleCount >= 0) "${s.cycleCount}" else "não suportado",
            null
        )
        b.rowFull.setStat(
            "Capacidade cheia estimada",
            if (full > 0f) Fmt.mah(full) else "—",
            null
        )
        b.rowDesign.setStat(
            "Capacidade de projeto",
            if (design > 0) Fmt.mah(design.toFloat()) else "toque para definir",
            null
        )
        b.rowDesign.setOnClickListener { showDesignDialog() }

        // Health percentage bar (full vs design).
        if (healthPct >= 0f) {
            b.rowHealthPercent.setStat(
                "Saúde da bateria",
                String.format(Locale("pt", "BR"), "%.0f%%", healthPct),
                healthPct / 100f,
                if (healthPct >= 85f) Color.rgb(121, 223, 177)
                else if (healthPct >= 70f) Color.rgb(255, 197, 104)
                else Color.rgb(255, 148, 114)
            )
        } else {
            b.rowHealthPercent.setStat(
                "Saúde da bateria",
                if (design > 0) "—" else "defina a capacidade de projeto",
                null
            )
        }

        b.rowCounter.setStat(
            "Contador de carga",
            if (s.chargeCounterMah > 0f) Fmt.mah(s.chargeCounterMah) else "não suportado",
            null
        )
        b.rowVoltage.setStat("Tensão", Fmt.mv(s.voltageMv), (s.voltageMv - 3300) / 1100f, Palette.volt(s.voltageMv))
        b.rowTemp.setStat("Temperatura", Fmt.temp(s.tempC), (s.tempC - 15f) / 30f, Palette.temp(s.tempC))
        b.rowCurrent.setStat(
            "Corrente agora",
            Fmt.ma(s.currentMa),
            kotlin.math.abs(s.currentMa) / 3000f,
            Palette.current(s.currentMa)
        )

        b.note.text = if (s.chargeCounterMah > 0f)
            "A capacidade cheia é estimada a partir do contador de carga do aparelho e refinada a cada carga."
        else
            "Este aparelho não expõe o contador de carga — a capacidade cheia e o mAh total podem ser menos precisos."
    }

    /** Ciclos de carga e boas práticas derivadas das sessões reais. */
    private fun renderExtras() {
        val b = _binding ?: return
        val db = (requireActivity().application as VoltApp).db
        val snap = BatteryLive.snap
        val cycles = snap.cycleCount

        // Ciclos
        b.cycValue.text = if (cycles >= 0) "$cycles" else "—"
        b.cycBar.progress = if (cycles >= 0) cycles.coerceAtMost(1000) else 0
        b.cycNote.text = if (cycles >= 0) {
            "Você está em ${cycles / 10}% do caminho até 1.000 ciclos — perda esperada de ~20% na capacidade."
        } else {
            "Um ciclo = consumir 100% da capacidade. Seu aparelho ainda não relatou o contador."
        }

        // Boas práticas com base nas últimas sessões
        val recent = db.recentSessions(60)
        val dis = recent.filter { it.type == SessionStats.TYPE_DISCHARGE && !it.isOpen }

        if (dis.isEmpty()) {
            b.tip1Text.text = "Complete algumas descargas para ver seu histórico."
        } else {
            val inBand = dis.count { it.startLevel in 20..80 && it.endLevel >= 20 }
            val pct = inBand * 100 / dis.size
            b.tip1Text.text =
                "$pct% das descargas começaram entre 20% e 80% — manter nessa faixa preserva a saúde."
        }

        val hot = recent.count { it.maxTempC >= 40f }
        b.tip2Text.text = if (hot == 0) {
            "Nenhuma sessão acima de 40 °C. Continua assim!"
        } else {
            "$hot sessão(ões) com pico ≥ 40 °C — evite uso pesado enquanto carrega sob calor."
        }

        val longest = recent
            .filter { it.type == SessionStats.TYPE_CHARGE && !it.isOpen && it.durationMs > 0 }
            .maxByOrNull { it.durationMs }
        b.tip3Text.text = if (longest != null) {
            Fmt.duration(longest.durationMs)
        } else {
            "Sem cargas concluídas ainda."
        }
    }

    private fun healthLabel(health: Int): String = when (health) {
        android.os.BatteryManager.BATTERY_HEALTH_GOOD -> "Bom"
        android.os.BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Superaquecendo"
        android.os.BatteryManager.BATTERY_HEALTH_DEAD -> "Descarregada"
        android.os.BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Tensão excessiva"
        android.os.BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Falha"
        android.os.BatteryManager.BATTERY_HEALTH_COLD -> "Fria"
        else -> "Desconhecido"
    }

    private fun showDesignDialog() {
        val prefs = (requireActivity().application as VoltApp).prefs
        val input = EditText(requireContext()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "ex.: 5000"
            if (prefs.designCapacityMah > 0) setText(prefs.designCapacityMah.toString())
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Capacidade de projeto (mAh)")
            .setMessage("Valor de fábrica da bateria. Ele é impresso na etiqueta ou no manual do aparelho.")
            .setView(input)
            .setPositiveButton("Salvar") { _, _ ->
                val v = input.text.toString().toIntOrNull() ?: 0
                prefs.designCapacityMah = v.coerceIn(0, 30000)
                render(BatteryLive.snap)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
