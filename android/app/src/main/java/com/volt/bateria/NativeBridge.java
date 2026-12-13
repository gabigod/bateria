package com.volt.bateria;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.provider.Settings;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ponte JavaScript <-> nativo exposta como window.AndroidBridge.
 * Fornece bateria REAL (BatteryManager) e uso por app (UsageStatsManager),
 * mesma abordagem do AccuBattery.
 */
public class NativeBridge {

    private final Context context;
    private final BatteryManager batteryManager;
    private BatterySnapshot lastSnapshot;

    private static class BatterySnapshot {
        int level;      // 0..100
        boolean charging;
        int currentMicroAmps;
        float temperatureC;
        int voltageMilliVolts;
    }

    public NativeBridge(Context context) {
        this.context = context;
        this.batteryManager = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);

        // Registra receiver para mudanças de bateria em tempo real
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        context.getApplicationContext().registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                lastSnapshot = readSnapshot(intent);
            }
        }, filter);
    }

    private BatterySnapshot readSnapshot(Intent intent) {
        BatterySnapshot s = new BatterySnapshot();
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level >= 0 && scale > 0) {
            s.level = Math.round(level * 100f / scale);
        }
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        s.charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        s.temperatureC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        s.voltageMilliVolts = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000; // µV -> mV

        // Corrente instantânea em µA (negativa = descarregando). Nem todo aparelho fornece.
        int microAmps = 0;
        try {
            microAmps = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        } catch (Exception ignored) {
        }
        if (microAmps == 0) {
            microAmps = intent.getIntExtra(BatteryManager.EXTRA_CURRENT_NOW, 0);
        }
        if (!s.charging && microAmps > 0) {
            microAmps = -microAmps; // padroniza: negativo = descarga
        }
        s.currentMicroAmps = microAmps;
        return s;
    }

    @JavascriptInterface
    public String getBatteryStatus() {
        BatterySnapshot s = lastSnapshot;
        if (s == null) {
            // Fallback: leitura direta sticky intent
            Intent intent = context.getApplicationContext()
                    .registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (intent != null) {
                s = readSnapshot(intent);
            } else {
                return "{}";
            }
        }
        try {
            JSONObject o = new JSONObject();
            o.put("level", s.level);
            o.put("charging", s.charging);
            o.put("currentMicroAmps", s.currentMicroAmps);
            o.put("temperatureC", s.temperatureC);
            o.put("voltageMilliVolts", s.voltageMilliVolts);
            return o.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    @JavascriptInterface
    public boolean hasUsagePermission() {
        try {
            AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            int mode = ops.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    @JavascriptInterface
    public void openUsageAccessSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            try {
                context.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Uso por app nas últimas N horas. batteryPercent é a fatia estimada do consumo
     * proporcional ao tempo em primeiro plano (modelo de tela ligada, como AccuBattery).
     */
    @JavascriptInterface
    public String getAppUsage(int hours) {
        try {
            if (!hasUsagePermission()) return "[]";

            UsageStatsManager usm = (UsageStatsManager)
                    context.getSystemService(Context.USAGE_STATS_SERVICE);
            long end = System.currentTimeMillis();
            long start = end - hours * 3600_000L;
            List<UsageStats> stats = usm.queryUsageStats(
                    UsageStatsManager.INTERVAL_BEST, start, end);
            if (stats == null || stats.isEmpty()) return "[]";

            // Tempo em primeiro plano por pacote
            Map<String, Long> fgByPackage = new HashMap<>();
            long totalFg = 0;
            for (UsageStats st : stats) {
                long fg = st.getTotalTimeInForeground();
                if (fg > 0) {
                    Long prev = fgByPackage.get(st.getPackageName());
                    long sum = (prev == null ? 0 : prev) + fg;
                    fgByPackage.put(st.getPackageName(), sum);
                    totalFg += fg;
                }
            }
            if (totalFg <= 0) return "[]";

            // Dreno total estimado (%) nas últimas N horas:
            // usa a corrente média se disponível, senão ~13%/h de uso ativo
            float drainPerHour = 13f;
            BatterySnapshot s = lastSnapshot;
            if (s != null && !s.charging && s.currentMicroAmps < 0) {
                float mA = -s.currentMicroAmps / 1000f;
                float pctPerHour = mA / 3100f * 100f;
                if (pctPerHour > 1f && pctPerHour < 60f) drainPerHour = pctPerHour;
            }
            float totalDrain = Math.min(90f, drainPerHour * hours);

            PackageManager pm = context.getPackageManager();
            List<JSONObject> out = new ArrayList<>();
            List<Map.Entry<String, Long>> entries = new ArrayList<>(fgByPackage.entrySet());
            Collections.sort(entries, new Comparator<Map.Entry<String, Long>>() {
                @Override
                public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                    return Long.compare(b.getValue(), a.getValue());
                }
            });

            int limit = Math.min(10, entries.size());
            for (int i = 0; i < limit; i++) {
                Map.Entry<String, Long> e = entries.get(i);
                String pkg = e.getKey();
                JSONObject o = new JSONObject();
                o.put("packageName", pkg);
                o.put("appName", appName(pm, pkg));
                o.put("foregroundMinutes", (int) Math.round(e.getValue() / 60_000.0));
                o.put("batteryPercent",
                        Math.round(e.getValue() * totalDrain / totalFg * 10f) / 10f);
                out.add(o);
            }

            JSONArray arr = new JSONArray();
            for (JSONObject o : out) arr.put(o);
            return arr.toString();
        } catch (Exception e) {
            return "[]";
        }
    }

    private String appName(PackageManager pm, String pkg) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(info));
        } catch (Exception e) {
            return pkg;
        }
    }
}
