package com.gabigod.volt

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebView

class MainActivity : Activity() {

    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        webView = WebView(this)
        setContentView(webView)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
        }
        webView.isVerticalScrollBarEnabled = true
        webView.scrollBarStyle = WebView.SCROLLBARS_INSIDE_OVERLAY
        webView.addJavascriptInterface(Bridge(), "AndroidBridge")
        webView.loadUrl("file:///android_asset/index.html")

        // Notificação persistente + amostragem de bateria em segundo plano
        startMonitorService()
        askNotificationPermissionIfNeeded()

        // Amostra imediata + reflete mudanças de estado da bateria no armazenamento
        BatteryStore.recordSample(this)
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onDestroy() {
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
        // mantém o service vivo (monitoração contínua mesmo com app fechado)
        super.onDestroy()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            BatteryStore.recordSample(context)
        }
    }

    private fun startMonitorService() {
        try {
            val svc = Intent(this, BatteryMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc)
            } else {
                startService(svc)
            }
        } catch (_: Exception) {
        }
    }

    private fun askNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2001)
            }
        }
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    inner class Bridge {

        @JavascriptInterface
        fun getBatteryStatus(): String = BatteryStore.readNow(this@MainActivity).toString()

        /** Sessão atual: mAh total, %/min, tempo restante. */
        @JavascriptInterface
        fun getCurrentSession(): String = BatteryStore.currentSession(this@MainActivity).toString()

        /** Histórico bruto de um dia (offset 0 = hoje), para os gráficos. */
        @JavascriptInterface
        fun getDaySamples(offset: Int): String {
            val arr = org.json.JSONArray()
            for (s in BatteryStore.samplesForDay(this@MainActivity, offset)) {
                arr.put(org.json.JSONObject().apply {
                    put("ts", s.ts)
                    put("level", s.level)
                    put("temperature", s.temp)
                    put("current", s.current)   // mA, negativo = descarregando
                })
            }
            return arr.toString()
        }

        /** Totais por dia (últimos N dias) para a aba Histórico. */
        @JavascriptInterface
        fun getDailySummaries(days: Int): String =
            BatteryStore.dailySummaries(this@MainActivity, days).toString()

        /** Sessões de carregamento reais derivadas das amostras. */
        @JavascriptInterface
        fun getChargingSessions(maxSessions: Int): String =
            BatteryStore.chargingSessions(this@MainActivity, maxSessions).toString()

        /** Saúde estimada (ciclos, capacidade) a partir do histórico. */
        @JavascriptInterface
        fun getHealthInfo(): String = BatteryStore.healthInfo(this@MainActivity).toString()
    }
}
