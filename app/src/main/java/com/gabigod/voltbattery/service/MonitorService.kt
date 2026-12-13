package com.gabigod.voltbattery.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import com.gabigod.voltbattery.R
import com.gabigod.voltbattery.VoltApp
import com.gabigod.voltbattery.data.BatteryLive
import com.gabigod.voltbattery.data.Rates
import com.gabigod.voltbattery.data.SessionStats
import com.gabigod.voltbattery.data.Snapshot
import com.gabigod.voltbattery.ui.MainActivity
import com.gabigod.voltbattery.util.Fmt
import kotlin.math.abs

/**
 * Foreground service that samples the battery every 2 seconds, integrates mAh
 * (via the fuel-gauge charge counter, falling back to current x time), keeps
 * per-session accumulators and publishes a [Snapshot] for the UI.
 */
class MonitorService : Service() {

    private lateinit var bm: BatteryManager
    private lateinit var pm: PowerManager
    private lateinit var db: com.gabigod.voltbattery.data.BatteryDb
    private lateinit var prefs: com.gabigod.voltbattery.data.AppPrefs

    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    // --- tick bookkeeping ---
    private var lastTickTs = 0L
    private var lastSampleTs = 0L
    private var lastDbTs = 0L
    private var lastNotifyTs = 0L

    // --- current session ---
    private var sessionId = -1L
    private var sessionType = SessionStats.TYPE_DISCHARGE
    private var startTs = 0L
    private var startLevel = 0
    private var mah = 0f
    private var energyWh = 0f
    private var screenOnS = 0L
    private var screenOffS = 0L
    private var screenOnMah = 0f
    private var screenOffMah = 0f
    private var maxTempC = 0f
    private var timeWeightedCurrent = 0f // mA * h
    private var timeH = 0f
    private var onDropPct = 0f
    private var offDropPct = 0f
    private var lastLevel = -1
    private var lastCcMah = -1f
    private var chargeRateMa = 0f
    private var alerted80 = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            try {
                sample()
            } catch (t: Throwable) {
                Log.e(TAG, "sample failed", t)
            }
            handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            bootService()
        } catch (t: Throwable) {
            com.gabigod.voltbattery.util.CrashLog.write(this, t, "MonitorService.onCreate")
            Log.e(TAG, "onCreate failed", t)
        }
    }

    private fun bootService() {
        bm = getSystemService(BATTERY_SERVICE) as BatteryManager
        pm = getSystemService(POWER_SERVICE) as PowerManager
        val app = application as VoltApp
        db = app.db
        prefs = app.prefs
        createChannel()
        restoreOpenSession()
        db.deleteOlderThan(System.currentTimeMillis() - 14L * 24 * 3600 * 1000)
        // Catch screen transitions even between ticks.
        try {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                screenReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                },
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (e: Exception) {
            Log.w(TAG, "screen receiver not registered", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(NOTIF_ID, buildNotification(Snapshot.EMPTY))
        } catch (t: Throwable) {
            com.gabigod.voltbattery.util.CrashLog.write(this, t, "startForeground")
            Log.e(TAG, "startForeground failed", t)
            try {
                startForeground(
                    NOTIF_ID,
                    Notification.Builder(this, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_stat_bolt)
                        .setContentTitle("Volt · Monitor de Bateria")
                        .setOngoing(true)
                        .build()
                )
            } catch (t2: Throwable) {
                com.gabigod.voltbattery.util.CrashLog.write(this, t2, "startForeground-fallback")
                Log.e(TAG, "fallback foreground failed", t2)
            }
        }
        if (!running) {
            running = true
            lastTickTs = System.currentTimeMillis()
            handler.post(tickRunnable)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        persistSession(finalize = false)
        super.onDestroy()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // Next tick will pick the new state up; nudge for snappy UI.
            if (running) {
                handler.removeCallbacks(tickRunnable)
                handler.post(tickRunnable)
            }
        }
    }

    // ---------------------------------------------------------------- sampling

    private fun sample() {
        val now = System.currentTimeMillis()
        val sticky = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return

        val rawLevel = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val level = (rawLevel * 100 / scale).coerceIn(0, 100)
        val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val voltageMv = sticky.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val tempC = sticky.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val health = sticky.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)

        // Fuel-gauge readings (µA / µAh); -1 when the device does not expose them.
        val rawNow = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val rawCounter = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        // Cycle count is reported as an intent extra (Android 14+, device dependent).
        val cycles = sticky.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)

        // Most devices report CURRENT_NOW in µA, but several OEMs report mA
        // directly. Reading an mA value as µA shrinks every mAh accumulation
        // by 1000x. While the device is awake the true current cannot be
        // below ~5 mA, so a tiny raw reading means the sensor is already in
        // mA and must be used as-is (v1.0.2 session-mAh fix).
        val magMa = when {
            rawNow == Int.MIN_VALUE || rawNow == 0 -> 0f
            abs(rawNow) < 5_000 -> abs(rawNow).toFloat()
            else -> abs(rawNow) / 1000f
        }
        val currentMa = when {
            plugged != 0 -> magMa          // charging (or full while plugged)
            status == BatteryManager.BATTERY_STATUS_DISCHARGING -> -magMa
            else -> -magMa
        }
        val counterMah = if (rawCounter > 0L) rawCounter / 1000f else -1f
        val screenOn = pm.isInteractive

        val dtMs = (now - lastTickTs).coerceIn(0L, MAX_GAP_MS)
        lastTickTs = now
        val dtH = dtMs / 3_600_000f

        val charging = plugged != 0
        ensureSession(if (charging) SessionStats.TYPE_CHARGE else SessionStats.TYPE_DISCHARGE, now, level)

        // --- accumulate mAh ---
        val tickMah = integrate(dtMs, dtH, counterMah, magMa, voltageMv)
        if (screenOn) {
            screenOnS += dtMs / 1000
            if (sessionType == SessionStats.TYPE_DISCHARGE) screenOnMah += tickMah
        } else {
            screenOffS += dtMs / 1000
            if (sessionType == SessionStats.TYPE_DISCHARGE) screenOffMah += tickMah
        }
        if (dtH > 0f && magMa > 0f) {
            timeWeightedCurrent += magMa * dtH
            timeH += dtH
        }
        if (tempC > maxTempC) maxTempC = tempC

        // --- discharge rate attribution (% of level dropped, split by screen state) ---
        if (sessionType == SessionStats.TYPE_DISCHARGE && lastLevel in 0..100 && level < lastLevel) {
            val drop = (lastLevel - level).toFloat()
            if (screenOn) onDropPct += drop else offDropPct += drop
        }
        if (sessionType == SessionStats.TYPE_CHARGE && dtMs in 1..60_000 && magMa > 1f) {
            chargeRateMa = if (chargeRateMa <= 0f) magMa else chargeRateMa + 0.15f * (magMa - chargeRateMa)
        }
        lastLevel = level
        lastCcMah = counterMah

        updateFullCapacity(level, counterMah, charging)

        // Aviso de 80% durante a carga (opcional, estilo AccuBattery).
        if (charging && level >= 80 && prefs.notifyAt80 && !alerted80) {
            alerted80 = true
            fireEightyAlert()
        } else if (!charging && alerted80) {
            alerted80 = false
        }

        // --- periodic persistence ---
        if (now - lastDbTs >= DB_INTERVAL_MS) {
            lastDbTs = now
            persistSession(finalize = false)
        }
        if (now - lastSampleTs >= SAMPLE_INTERVAL_MS) {
            lastSampleTs = now
            db.insertSample(now, level, screenOn, tempC, currentMa)
        }

        val snapshot = buildSnapshot(
            ts = now, level = level, status = status, plugged = plugged,
            currentMa = currentMa, voltageMv = voltageMv, tempC = tempC,
            counterMah = counterMah, screenOn = screenOn,
            cycleCount = if (cycles >= 0) cycles else -1, health = health
        )
        BatteryLive.pushCurrent(now, currentMa)
        BatteryLive.publish(snapshot)

        if (now - lastNotifyTs >= NOTIFY_INTERVAL_MS) {
            lastNotifyTs = now
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIF_ID, buildNotification(snapshot))
        }
    }

    /**
     * Returns the mAh attributed to this tick.
     *
     * v1.0.2 session-mAh fix — the previous logic credited the fuel gauge's
     * CHARGE_COUNTER delta on every tick, but that counter only updates in
     * coarse steps (often once per 1%): frozen ticks credited zero and
     * blocked the fallback (session total stalled), while occasional
     * recalibration jumps (accepted up to 1500 mAh) inflated it. Integrating
     * instantaneous current across long sleep gaps overcharged those ticks
     * as well.
     *
     * Now:
     *  - short ticks always integrate |current| x time — smooth, and sensor
     *    noise averages out over the session;
     *  - gaps longer than [LONG_GAP_MS] (device slept / service delayed) use
     *    the charge-counter delta when its sign and magnitude are plausible
     *    for the gap, since the wake-up current doesn't represent it;
     *  - a frozen counter (no movement) or a glitch falls back to current;
     *  - every tick is capped to a physically sane maximum.
     */
    private fun integrate(dtMs: Long, dtH: Float, counterMah: Float, magMa: Float, voltageMv: Int): Float {
        val expected = magMa * dtH
        val currentAvailable = magMa > 0f
        var tickMah = expected

        val preferCounter = !currentAvailable || dtMs > LONG_GAP_MS
        if (preferCounter && counterMah > 0f && lastCcMah > 0f) {
            val delta = counterMah - lastCcMah // positive while charging
            val signOk = if (sessionType == SessionStats.TYPE_CHARGE) delta >= -50f else delta <= 50f
            val ceiling = if (currentAvailable) (expected * 4f + 60f).coerceAtMost(2500f) else 2500f
            val plausible = abs(delta) in 0.5f..ceiling
            if (signOk && plausible) {
                tickMah = if (sessionType == SessionStats.TYPE_CHARGE) delta else -delta
            }
        }

        tickMah = tickMah.coerceIn(0f, 2500f)
        if (tickMah > 0f) {
            mah += tickMah
            energyWh += (voltageMv / 1000f) * tickMah / 1000f
        }
        return tickMah
    }

    // ------------------------------------------------------- session handling

    private fun ensureSession(type: Int, now: Long, level: Int) {
        if (sessionId != -1L && type == sessionType) return
        if (sessionId != -1L) {
            persistSession(finalize = true, endTs = now, endLevel = level)
        }
        sessionType = type
        startTs = now
        startLevel = level
        mah = 0f
        energyWh = 0f
        screenOnS = 0L
        screenOffS = 0L
        screenOnMah = 0f
        screenOffMah = 0f
        maxTempC = 0f
        timeWeightedCurrent = 0f
        timeH = 0f
        onDropPct = 0f
        offDropPct = 0f
        lastLevel = level
        chargeRateMa = 0f
        lastCcMah = -1f
        sessionId = db.insertOpenSession(type, now, level)
        lastDbTs = now
    }

    private fun restoreOpenSession() {
        val open = db.lastOpenSession() ?: return
        sessionId = open.id
        sessionType = open.type
        startTs = open.startTs
        startLevel = open.startLevel
        mah = open.mah
        energyWh = open.energyWh
        screenOnS = open.screenOnS
        screenOffS = open.screenOffS
        screenOnMah = open.screenOnMah
        screenOffMah = open.screenOffMah
        maxTempC = open.maxTempC
        lastLevel = open.endLevel
        lastCcMah = -1f
        timeWeightedCurrent = 0f
        timeH = 0f
        onDropPct = 0f
        offDropPct = 0f
        chargeRateMa = 0f
    }

    private fun persistSession(finalize: Boolean, endTs: Long = System.currentTimeMillis(), endLevel: Int = lastLevel.coerceAtLeast(0)) {
        if (sessionId == -1L) return
        try {
            db.updateSession(
                id = sessionId,
                endTs = if (finalize) endTs else System.currentTimeMillis(),
                endLevel = endLevel,
                mah = mah,
                energyWh = energyWh,
                screenOnS = screenOnS,
                screenOffS = screenOffS,
                screenOnMah = screenOnMah,
                screenOffMah = screenOffMah,
                maxTempC = maxTempC
            )
            if (finalize) {
                db.closeSession(sessionId, endTs, endLevel)
                sessionId = -1L
            }
        } catch (t: Throwable) {
            Log.e(TAG, "persist session failed", t)
        }
    }

    // ------------------------------------------------------------ capacity learn

    private fun updateFullCapacity(level: Int, counterMah: Float, charging: Boolean) {
        if (counterMah <= 0f) return
        val design = prefs.designCapacityMah.toFloat()

        if (level in 3..97) {
            val candidate = counterMah / (level / 100f)
            if (candidate in 300f..30000f) {
                val cur = prefs.fullCapacityMah
                val next = if (cur <= 0f) candidate else cur + 0.02f * (candidate - cur)
                prefs.fullCapacityMah = clampFull(next, design)
            }
        }
        if (charging && level >= 100) {
            val cur = prefs.fullCapacityMah
            val next = if (cur <= 0f) counterMah else cur + 0.25f * (counterMah - cur)
            prefs.fullCapacityMah = clampFull(next, design)
        }
    }

    private fun clampFull(v: Float, design: Float): Float {
        var x = v
        if (design > 0f) x = x.coerceIn(design * 0.4f, design * 1.4f)
        return x.coerceIn(300f, 30000f)
    }

    // ---------------------------------------------------------------- snapshot

    private fun buildSnapshot(
        ts: Long, level: Int, status: Int, plugged: Int,
        currentMa: Float, voltageMv: Int, tempC: Float,
        counterMah: Float, screenOn: Boolean, cycleCount: Int, health: Int
    ): Snapshot {
        val session = SessionStats(
            type = sessionType,
            startTs = startTs,
            startLevel = startLevel,
            mah = mah,
            energyWh = energyWh,
            screenOnS = screenOnS,
            screenOffS = screenOffS,
            screenOnMah = screenOnMah,
            screenOffMah = screenOffMah,
            maxTempC = maxTempC,
            avgCurrentMa = if (timeH > 0.001f) timeWeightedCurrent / timeH else abs(currentMa)
        )

        val onRate = ratePctPerH(onDropPct, screenOnS)
        val offRate = ratePctPerH(offDropPct, screenOffS)
        val totalT = screenOnS + screenOffS
        val shareOn = if (totalT > 0) screenOnS.toFloat() / totalT else 0.5f
        var combined = -1f
        if (onRate >= 0f && offRate >= 0f) combined = onRate * shareOn + offRate * (1f - shareOn)
        else if (onRate >= 0f && shareOn > 0.85f) combined = onRate
        else if (offRate >= 0f && shareOn < 0.15f) combined = offRate

        val full = prefs.fullCapacityMah.let { if (it > 0f) it else -1f }

        return Snapshot(
            ts = ts, level = level, status = status, plugged = plugged,
            currentMa = currentMa, voltageMv = voltageMv, tempC = tempC,
            chargeCounterMah = counterMah, screenOn = screenOn,
            cycleCount = cycleCount, health = health,
            session = session,
            rates = Rates(screenOn = onRate, screenOff = offRate, combined = combined, shareScreenOn = shareOn),
            fullMah = full
        )
    }

    private fun ratePctPerH(dropPct: Float, seconds: Long): Float {
        // Need at least ~2 minutes of observation and a measurable drop.
        if (seconds < 120 || dropPct <= 0f) return -1f
        val hours = seconds / 3600.0
        val rate = (dropPct / hours).toFloat()
        // Guard against absurd rates (>100%/h means a single glitch dominates).
        return if (rate > 0f && rate <= 100f) rate else -1f
    }

    // ------------------------------------------------------------- notification

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Monitor de bateria",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mostra corrente, temperatura e carga em tempo real"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
        if (nm.getNotificationChannel(ALERT_CHANNEL) == null) {
            val alert = NotificationChannel(
                ALERT_CHANNEL,
                "Avisos de carga",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Avisa quando a bateria atinge 80%"
                setShowBadge(false)
            }
            nm.createNotificationChannel(alert)
        }
    }

    private fun buildNotification(s: Snapshot): Notification {
        val contentIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        //4 linhas no estilo AccuBattery (fonte única: util/Notif.kt).
        val lines = com.gabigod.voltbattery.util.Notif.lines(s)

        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bolt)
            .setColor(NOTIF_COLOR)
            .setContentTitle("Volt · Monitor de Bateria")
            .setContentText(lines[0])
            .setStyle(Notification.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .build()
    }

    /** Aviso único ao atingir o limite de80% (configurável no app). */
    private fun fireEightyAlert() {
        try {
            val contentIntent = PendingIntent.getActivity(
                this, 1,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = Notification.Builder(this, ALERT_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_bolt)
                .setColor(NOTIF_COLOR)
                .setContentTitle("Bateria em 80%")
                .setContentText("Atingiu o limite de 80% — pode desconectar o carregador.")
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .build()
            getSystemService(NotificationManager::class.java).notify(ALERT_ID, n)
        } catch (t: Throwable) {
            Log.w(TAG, "80% alert failed", t)
        }
    }

    companion object {
        private const val TAG = "VoltMonitor"
        private const val TICK_MS = 2000L
        private const val LONG_GAP_MS = 60_000L // beyond this, trust the charge counter
        private const val MAX_GAP_MS = 6L * 3600 * 1000 // clamp absurd clock jumps
        private const val DB_INTERVAL_MS = 15_000L
        private const val SAMPLE_INTERVAL_MS = 60_000L
        private const val NOTIFY_INTERVAL_MS = 30_000L
        private const val CHANNEL_ID = "monitor"
        private const val NOTIF_ID = 1
        private const val ALERT_CHANNEL = "alert"
        private const val ALERT_ID = 2
        private const val NOTIF_COLOR = 0xFFC9F76B.toInt() // lime Volt

        fun start(context: Context) {
            val intent = Intent(context, MonitorService::class.java)
            try {
                context.startForegroundService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "could not start monitor", e)
            }
        }
    }
}
