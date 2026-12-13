package com.gabigod.voltbattery

import android.app.Application
import com.gabigod.voltbattery.data.AppPrefs
import com.gabigod.voltbattery.data.BatteryDb
import com.gabigod.voltbattery.util.CrashLog

class VoltApp : Application() {

    lateinit var db: BatteryDb
        private set
    lateinit var prefs: AppPrefs
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        db = BatteryDb(this)
        prefs = AppPrefs(this)

        // Qualquer exceção não tratada vira crash.txt (diagnóstico remoto).
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            CrashLog.write(this, throwable, "uncaught:${thread.name}")
            prev?.uncaughtExceptionHandler(thread, throwable)
        }
    }

    companion object {
        lateinit var instance: VoltApp
            private set
    }
}
