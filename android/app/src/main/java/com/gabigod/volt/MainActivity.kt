package com.gabigod.volt

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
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
        webView.addJavascriptInterface(Bridge(), "AndroidBridge")
        webView.loadUrl("file:///android_asset/index.html")
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    inner class Bridge {

        @JavascriptInterface
        fun getBatteryStatus(): String {
            val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val current = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
            val tempC = tempTenths / 10.0
            return "{\"level\":$level,\"charging\":$charging," +
                    "\"currentMicroAmps\":$current," +
                    "\"temperatureC\":$tempC," +
                    "\"voltageMilliVolts\":$voltage}"
        }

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
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (_: Exception) {
            }
        }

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
                    "{\"packageName\":\"$pkg\"," +
                            "\"appName\":\"${label.replace("\"", "'")}\"," +
                            "\"foregroundMinutes\":${minutes.toInt()}," +
                            "\"batteryPercent\":${"%.1f".format(pct)}," +
                            "\"real\":true}"
                }
            return "[" + entries.joinToString(",") + "]"
        }
    }
}
