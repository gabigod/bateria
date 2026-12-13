package com.gabigod.voltbattery.data

import android.content.Context
import android.content.SharedPreferences

class AppPrefs(context: Context) {

    private val p: SharedPreferences =
        context.getSharedPreferences("volt_prefs", Context.MODE_PRIVATE)

    /** User-provided design capacity in mAh (0 = not set). */
    var designCapacityMah: Int
        get() = p.getInt("design_mah", 0)
        set(value) {
            p.edit().putInt("design_mah", value).apply()
        }

    /** Learned estimate of the current full capacity in mAh (0 = unknown). */
    var fullCapacityMah: Float
        get() = p.getFloat("full_mah", 0f)
        set(value) {
            p.edit().putFloat("full_mah", value).apply()
        }

    /** Avisar ao atingir 80% durante a carga (padrão ligado). */
    var notifyAt80: Boolean
        get() = p.getBoolean("notify80", true)
        set(value) {
            p.edit().putBoolean("notify80", value).apply()
        }
}
