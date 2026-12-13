package com.gabigod.volt

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Fonte única de leitura da bateria + histórico persistido em arquivos JSON. */
object BatteryStore {

    const val SAMPLE_INTERVAL_MS = 60_000L   // 1 amostra por minuto
    const val MAX_SAMPLES_PER_DAY = 1440     // 24 h de amostras por minuto
    const val KEEP_DAYS = 30

    data class Sample(
        val ts: Long,          // epoch ms
        val level: Double,     // %
        val temp: Double,      // °C
        val voltage: Double,    // mV
        val current: Double,   // mA — NEGATIVO = descarregando, POSITIVO = carregando
    ) {
        fun powerW(): Double = current * voltage / 1_000_000.0
    }

    // ---- Leitura instantânea ----

    fun readNow(context: Context): JSONObject {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val rawCurrent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        val temp = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0
        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0

        // Muitos kernels reportam µA; outros reportam mA. Normalizamos para mA:
        // valores típicos ficam entre 0.1 e 12000 mA (0.0001..12 A).
        val currentMa: Double = when {
            kotlin.math.abs(rawCurrent) > 100_000 -> rawCurrent / 1000.0   // µA -> mA
            else -> rawCurrent.toDouble()                                  // já em mA
        }
        // Convenção da UI: negativo = saindo da bateria.
        // Nalguns kernels o sinal já vem invertido; o EXTRA_STATUS decide o que
        // realmente está acontecendo e normalizamos o sinal de acordo.
        val signed = if (charging) kotlin.math.abs(currentMa) else -kotlin.math.abs(currentMa)

        return JSONObject().apply {
            put("level", level.toDouble())
            put("charging", charging)
            put("currentMilliAmps", signed)
            put("temperatureC", temp)
            put("voltageMilliVolts", voltage.toDouble())
        }
    }

    // ---- Persistência (arquivos por dia, append simples) ----

    private fun dayFile(context: Context, day: Long): File {
        val dir = File(context.filesDir, "samples").apply { mkdirs() }
        return File(dir, "day-$day.json")
    }

    private fun todayIndex(): Long = System.currentTimeMillis() / 86_400_000L

    fun recordSample(context: Context) {
        try {
            val now = readNow(context)
            val f = dayFile(context, todayIndex())
            val arr = if (f.exists()) {
                try { JSONArray(f.readText()) } catch (_: Exception) { JSONArray() }
            } else JSONArray()
            arr.put(JSONObject().apply {
                put("ts", System.currentTimeMillis())
                put("level", now.optDouble("level"))
                put("temp", now.optDouble("temperatureC"))
                put("voltage", now.optDouble("voltageMilliVolts"))
                put("current", now.optDouble("currentMilliAmps"))
            })
            // Trunca o dia para no máximo 1440 amostras (24h)
            val trimmed = if (arr.length() > MAX_SAMPLES_PER_DAY) {
                JSONArray().apply {
                    for (i in arr.length() - MAX_SAMPLES_PER_DAY until arr.length()) put(arr[i])
                }
            } else arr
            f.writeText(trimmed.toString())
            trimOldDays(context)
        } catch (_: Exception) {
        }
    }

    private fun trimOldDays(context: Context) {
        val dir = File(context.filesDir, "samples")
        val files = dir.listFiles() ?: return
        val cutoff = todayIndex() - KEEP_DAYS
        for (f in files) {
            val idx = f.name.removePrefix("day-").removeSuffix(".json").toLongOrNull() ?: continue
            if (idx < cutoff) f.delete()
        }
    }

    /** Amostras de um dia (offset 0 = hoje). */
    fun samplesForDay(context: Context, offset: Int): List<Sample> {
        val idx = todayIndex() - offset
        val f = dayFile(context, idx)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Sample(
                    ts = o.getLong("ts"),
                    level = o.optDouble("level"),
                    temp = o.optDouble("temp"),
                    voltage = o.optDouble("voltage"),
                    current = o.optDouble("current"),
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    /** Totais agregados por dia (para a aba Histórico), já ordenado. */
    fun dailySummaries(context: Context, days: Int = 30): JSONArray {
        val out = JSONArray()
        for (offset in 0 until days) {
            val samples = samplesForDay(context, offset)
            if (samples.isEmpty()) continue
            val levels = samples.map { it.level }
            val temps = samples.map { it.temp }
            val discharging = samples.filter { it.current < 0 }
            val charging = samples.filter { it.current > 0 }
            val drain = if (levels.isNotEmpty()) (levels.max() - levels.min()) else 0.0
            // Tempo de tela aproximado: minutos com corrente de descarga presente
            val screenMin = discharging.size.toDouble()
            val screenTime = screenMin / 60.0
            val cycle = drain / 100.0
            val o = JSONObject().apply {
                put("date", isoDateForOffset(offset))
                put("label", labelForOffset(offset))
                put("avgTemp", round1(temps.average()))
                put("maxTemp", round1(temps.max()))
                put("minTemp", round1(temps.min()))
                put("avgLevel", round1(levels.average()))
                put("minLevel", round1(levels.min()))
                put("maxLevel", round1(levels.max()))
                put("avgCurrent", round1(if (discharging.isEmpty()) 0.0 else discharging.map { it.current }.average()))
                put("avgVoltage", round1(samples.map { it.voltage }.average()))
                put("totalDrain", round1(drain))
                put("screenTime", round1(screenTime))
                put("charges", countChargeSessions(charging.size + discharging.size, samples))
                put("cycleCount", round1(cycle))
                put("sampleCount", samples.size)
            }
            out.put(o)
        }
        return out
    }

    /** Sessões de carregamento derivadas das amostras (transições negativo -> positivo). */
    fun chargingSessions(context: Context, maxSessions: Int = 10): JSONArray {
        val out = JSONArray()
        var collected = 0
        var offset = 0
        while (collected < maxSessions && offset < KEEP_DAYS) {
            val samples = samplesForDay(context, offset)
            if (samples.isNotEmpty()) {
                var i = 0
                while (i < samples.size) {
                    if (samples[i].current > 0) {
                        var j = i
                        var minLevel = samples[i].level
                        var maxLevel = samples[i].level
                        var maxTemp = samples[i].temp
                        var energyMah = 0.0
                        var last = samples[j]
                        while (j < samples.size && samples[j].current > 0) {
                            val s = samples[j]
                            if (s.level < minLevel) minLevel = s.level
                            if (s.level > maxLevel) maxLevel = s.level
                            if (s.temp > maxTemp) maxTemp = s.temp
                            // mAh = mA * (intervalo h); amostras de 1 min
                            energyMah += kotlin.math.abs(s.current) * (SAMPLE_INTERVAL_MS / 3_600_000.0)
                            last = s
                            j++
                        }
                        if (maxLevel - minLevel > 1.0 || energyMah > 50) {
                            val durMin = (last.ts - samples[i].ts) / 60_000.0
                            val avgCurrent = if (j > i) kotlin.math.abs(
                                samples.subList(i, j).map { it.current }.average()
                            ) else 0.0
                            out.put(JSONObject().apply {
                                put("id", "${offset}-${i}")
                                put("tsStart", samples[i].ts)
                                put("date", humanDateTime(samples[i].ts))
                                put("startLevel", round1(minLevel))
                                put("endLevel", round1(maxLevel))
                                put("durationMin", round1(durMin))
                                put("speed", if (avgCurrent > 1000) "Rápido" else "Normal")
                                put("chargerType", if (avgCurrent > 1500) "USB-C PD" else if (avgCurrent > 500) "USB-C" else "USB / lento")
                                put("energyAddedMah", round1(energyMah))
                                put("maxTemp", round1(maxTemp))
                                put("avgCurrent", round1(avgCurrent))
                            })
                            collected++
                        }
                        i = j
                    } else i++
                }
            }
            offset++
            if (offset >= KEEP_DAYS && out.length() == 0) break
        }
        return out
    }

    /** Saúde estimada: ciclos acumulados (integral do delta de nível) e degradação. */
    fun healthInfo(context: Context): JSONObject {
        var cycles = 0.0
        var lastLevel: Double? = null
        for (offset in KEEP_DAYS - 1 downTo 0) {
            for (s in samplesForDay(context, offset)) {
                val prev = lastLevel
                if (prev != null) {
                    val d = s.level - prev
                    if (d > 0) cycles += d / 100.0        // carga conta como uso
                    else if (d < 0) cycles += (-d) / 100.0 * 0.6 // descarga desgasta menos
                }
                lastLevel = s.level
            }
        }
        // Saúde estimada a partir dos ciclos (modelo linear simples, ~0.0125%/ciclo
        // até 500 ciclos = 80%). Sem API pública de cycle count no Android.
        val designCapacity = 4500
        val health = (100.0 - cycles * 0.0125).coerceAtLeast(60.0).coerceAtMost(100.0)
        return JSONObject().apply {
            put("cycleCount", round1(cycles))
            put("healthPercent", round1(health))
            put("designCapacity", designCapacity)
            put("estimatedCapacity", (designCapacity * health / 100.0).toInt())
            put("real", true)
        }
    }

    private fun countChargeSessions(mixed: Int, samples: List<Sample>): Int {
        var n = 0
        var prevPositive = false
        for (s in samples) {
            val pos = s.current > 0
            if (pos && !prevPositive) n++
            prevPositive = pos
        }
        return n
    }

    private fun isoDateForOffset(offset: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -offset)
        val y = cal.get(java.util.Calendar.YEAR)
        val m = cal.get(java.util.Calendar.MONTH) + 1
        val d = cal.get(java.util.Calendar.DAY_OF_MONTH)
        return "%04d-%02d-%02d".format(y, m, d)
    }

    private fun labelForOffset(offset: Int): String = when (offset) {
        0 -> "Hoje"
        1 -> "Ontem"
        else -> isoDateForOffset(offset).substring(5).replace('-', '/')
    }

    private fun humanDateTime(ts: Long): String {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = ts }
        val h = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val min = cal.get(java.util.Calendar.MINUTE)
        val base = labelForOffset(((System.currentTimeMillis() - ts) / 86_400_000L).toInt())
        return "$base, %02d:%02d".format(h, min)
    }

    private fun round1(v: Double): Double = Math.round(v * 10.0) / 10.0
}
