package com.gabigod.volt

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AppOpsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.BatteryManager
import android.os.Bundle
import android.app.usage.UsageStatsManager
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

        @Suppress("DEPRECATION")
        @JavascriptInterface
        fun hasUsagePermission(): Boolean {
            val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                packageName,
            )
            return mode == AppOpsManager.MODE_ALLOWED
        }

        @JavascriptInterface
        fun openUsageAccessSettings() {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (_: Exception) {
            }
        }

        /** Histórico bruto de um dia (offset 0 = hoje), para os gráficos. */
        @JavascriptInterface
        fun getDaySamples(offset: Int): String {
            val arr = org.json.JSONArray()
            for (s in BatteryStore.samplesForDay(this@MainActivity, offset)) {
                arr.put(org.json.JSONObject().apply {
                    put("ts", s.ts)
                    put("level", s.level)
                    put("temperature", s.temp)
                    put("voltage", s.voltage)
                    put("current", s.current)   // mA, negativo = descarregando
                    put("power", s.powerW())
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

        @JavascriptInterface
        fun getAppUsage(hours: Int): String {
            if (!hasUsagePermission()) return "[]"
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val end = System.currentTimeMillis()
            val start = end - hours.toLong() * 3600000L
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                ?: return "[]"
            val perPkg = HashMap<String, Long>()
            for (s in stats) {
                if (s.totalTimeInForeground > 0) {
                    perPkg[s.packageName] = (perPkg[s.packageName] ?: 0L) + s.totalTimeInForeground
                }
            }
            val totalMin = perPkg.values.sum() / 60000.0
            val pm = packageManager
            val entries = perPkg.entries
                .sortedByDescending { it.value }
                .take(12)
                .map { (pkg, ms) ->
                    val minutes = ms / 60000.0
                    val label = try {
                        pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
                    } catch (_: Exception) {
                        pkg.substringAfterLast('.')
                    }
                    val pct = if (totalMin > 0) minutes / totalMin * 100.0 else 0.0
                    org.json.JSONObject().apply {
                        put("packageName", pkg)
                        put("appName", label.replace("\"", "'"))
                        put("foregroundMinutes", minutes.toInt())
                        put("batteryPercent", Math.round(pct * 10) / 10.0)
                        put("real", true)
                    }
                }
            return org.json.JSONArray(entries).toString()
        }
    }
}
