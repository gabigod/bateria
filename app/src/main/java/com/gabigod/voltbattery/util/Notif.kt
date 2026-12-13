package com.gabigod.voltbattery.util

import com.gabigod.voltbattery.data.SessionStats
import com.gabigod.voltbattery.data.Snapshot

/**
 * Texto da notificação em4 linhas no estilo AccuBattery — fonte única
 * usada tanto pela notificação real quanto pela pré-visualização no app.
 */
object Notif {

    fun lines(s: Snapshot): List<String> {
        if (s.ts == 0L) {
            // Sempre4 itens — consumidores indexam lines[0..3].
            return listOf(
                "Monitor de bateria ativo",
                "Medindo corrente, temperatura e carga",
                "Tela ligada: —",
                "Tela desligada: —"
            )
        }
        val left = remainingHours(s)
        val agora =
            if (left > 0f) "Agora: ${Fmt.ma(s.currentMa)} (${Fmt.hoursLeft(left)} restantes)"
            else "Agora: ${Fmt.ma(s.currentMa)}"

        val discharge = s.session.type == SessionStats.TYPE_DISCHARGE
        val avg = if (discharge) Fmt.ma(-s.session.avgCurrentMa) else Fmt.ma(s.session.avgCurrentMa)
        val rate = if (s.rates.combined >= 0f) Fmt.rate(-s.rates.combined) else "—"
        val media = "Média: $avg • $rate (${Fmt.mah(s.session.mah)} total)"

        val on =
            if (s.rates.screenOn >= 0f) "Tela ligada: ${Fmt.rate(-s.rates.screenOn)} · ${Fmt.mah(s.session.screenOnMah)}"
            else "Tela ligada: —"
        val off =
            if (s.rates.screenOff >= 0f) "Tela desligada: ${Fmt.rate(-s.rates.screenOff)} · ${Fmt.mah(s.session.screenOffMah)}"
            else "Tela desligada: —"

        return listOf(agora, media, on, off)
    }

    /** Horas restantes de carga com a taxa combinada (-1 quando desconhecida). */
    private fun remainingHours(s: Snapshot): Float {
        val rate = s.rates.combined
        if (rate <= 0f) return -1f
        val rem = (100 - s.level) / 100f
        if (s.fullMah > 0f && s.session.type == SessionStats.TYPE_DISCHARGE) {
            val mahPerH = s.fullMah * rate / 100f
            if (mahPerH > 1f) return (s.fullMah * rem) / mahPerH
        }
        return (100f * rem) / rate
    }
}
