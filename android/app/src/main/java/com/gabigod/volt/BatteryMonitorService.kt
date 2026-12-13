package com.gabigod.volt

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/** Service em primeiro plano: amostra a bateria e mantém a notificação atualizada. */
class BatteryMonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            BatteryStore.recordSample(this@BatteryMonitorService)
            updateNotification()
            handler.postDelayed(this, BatteryStore.SAMPLE_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        BatteryStore.recordSample(this)
        startForeground(NOTIF_ID, buildNotification())
        handler.postDelayed(tick, BatteryStore.SAMPLE_INTERVAL_MS)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Status da bateria",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Monitoração contínua da bateria (nível, corrente, temperatura)"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val now = BatteryStore.readNow(this)
        val level = now.optDouble("level")
        val charging = now.optBoolean("charging")
        val currentMa = now.optDouble("currentMilliAmps")
        val tempC = now.optDouble("temperatureC")
        val voltMv = now.optInt("voltageMilliVolts")

        val powerW = currentMa * voltMv / 1_000_000.0
        val title: String
        val lineCurrent: String
        if (charging) {
            title = "⚡ Carregando · %d%%".format(level.toInt())
            lineCurrent = "+%s mA · +%s W".format(fmt0(currentMa), fmt2(powerW))
        } else {
            title = "🔋 %d%% restantes".format(level.toInt())
            lineCurrent = "%s mA · %s W".format(fmt0(currentMa), fmt2(powerW))
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setSmallIcon(android.R.drawable.ic_battery)
            .setContentTitle(title)
            .setContentText("%s · %.1f°C · %d mV".format(lineCurrent, tempC, voltMv))
            .setStyle(Notification.BigTextStyle().bigText(
                "Corrente: %s\nTemperatura: %.1f °C\nTensão: %d mV\n%s".format(
                    lineCurrent, tempC, voltMv,
                    if (charging) "Carregando" else "Descarregando",
                )
            ))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun fmt0(v: Double): String = if (kotlin.math.abs(v) >= 100) "%.0f".format(v) else "%.1f".format(v)
    private fun fmt2(v: Double): String = "%.2f".format(v)

    companion object {
        const val CHANNEL_ID = "volt_battery_status"
        const val NOTIF_ID = 1001
    }
}
