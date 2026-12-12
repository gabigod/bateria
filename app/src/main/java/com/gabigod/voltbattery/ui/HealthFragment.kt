package com.gabigod.voltbattery.ui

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
import com.gabigod.voltbattery.data.Snapshot
import com.gabigod.voltbattery.databinding.FragmentHealthBinding
import com.gabigod.voltbattery.util.Fmt

/** "Saúde" tab: battery health, estimated vs design capacity, cycles and sensor data. */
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

        b.rowHealthStatus.setStat("Status da saúde", healthLabel(s.health), null)
        b.rowCycles.setStat(
            "Ciclos de carga",
            if (s.cycleCount >= 0) "${s.cycleCount}" else "não suportado",
            null
        )

        val full = s.fullMah
        b.rowFull.setStat(
            "Capacidade cheia estimada",
            if (full > 0f) Fmt.mah(full) else "—",
            null
        )

        val design = prefs.designCapacityMah
        b.rowDesign.setStat(
            "Capacidade de projeto",
            if (design > 0) Fmt.mah(design.toFloat()) else "toque para definir",
            null
        )
        b.rowDesign.setOnClickListener { showDesignDialog() }

        // Health percentage bar (full vs design).
        if (full > 0f && design > 0) {
            val healthPct = (full / design * 100f)
            b.rowHealthPercent.setStat(
                "Saúde da bateria",
                String.format(java.util.Locale("pt", "BR"), "%.0f%%", healthPct),
                healthPct / 100f,
                if (healthPct >= 85f) android.graphics.Color.rgb(126, 211, 33)
                else if (healthPct >= 70f) android.graphics.Color.rgb(255, 214, 64)
                else android.graphics.Color.rgb(255, 82, 82)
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
        b.rowVoltage.setStat("Tensão", Fmt.mv(s.voltageMv), (s.voltageMv - 3300) / 1100f)
        b.rowTemp.setStat("Temperatura", Fmt.temp(s.tempC), (s.tempC - 15f) / 30f)
        b.rowCurrent.setStat(
            "Corrente agora",
            Fmt.ma(s.currentMa),
            kotlin.math.abs(s.currentMa) / 3000f
        )

        b.note.text = if (s.chargeCounterMah > 0f)
            "A capacidade cheia é estimada a partir do contador de carga do aparelho e refinada a cada carga."
        else
            "Este aparelho não expõe o contador de carga — a capacidade cheia e o mAh total podem ser menos precisos."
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
