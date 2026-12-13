package com.gabigod.volt

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
        val session = BatteryStore.currentSession(this)
        val level = session.optDouble("level")
        val charging = session.optBoolean("charging")
        val mahTotal = session.optDouble("mahTotal")
        val tempC = session.optDouble("temperatureC")
        val minutesLeft = session.optDouble("minutesLeft", -1.0)

        // Tocar na notificação abre o app
        val openIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentIntent = if (openIntent != null) {
            PendingIntent.getActivity(
                this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else null

        val timeLeft: String = if (minutesLeft >= 0) {
            val h = (minutesLeft / 60).toInt()
            val m = (minutesLeft % 60).toInt()
            if (charging) "cheio em ${if (h > 0) "${h}h " else ""}${m}min"
            else "${if (h > 0) "${h}h " else ""}${m}min até acabar"
        } else "—"

        val title: String
        val mahLine: String
        if (charging) {
            title = "⚡ Carregando · %d%%".format(level.toInt())
            mahLine = "+%s mAh".format(fmt1(mahTotal))
        } else {
            title = "🔋 %d%% restantes".format(level.toInt())
            mahLine = "%s mAh".format(fmt1(mahTotal))
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setSmallIcon(R.drawable.ic_battery)
            .setContentTitle(title)
            .setContentText("%s · %.1f°C · %s".format(mahLine, tempC, timeLeft))
            .setStyle(Notification.BigTextStyle().bigText(
                "%s mAh\nTemperatura: %.1f °C\n%s".format(
                    fmt1(mahTotal), tempC, timeLeft,
                )
            ))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun fmt1(v: Double): String =
        if (kotlin.math.abs(v) >= 1000) "%,.0f".format(v) else "%.1f".format(v)

    companion object {
        const val CHANNEL_ID = "volt_battery_status"
        const val NOTIF_ID = 1001
    }
}
