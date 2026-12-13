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
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            CrashLog.write(this, throwable, "uncaught:${thread.name}")
            android.util.Log.e("Volt", "Uncaught in ${thread.name}", throwable)
            android.os.Process.killProcess(android.os.Process.myPid())
            System.exit(10)
        }
    }

    companion object {
        lateinit var instance: VoltApp
            private set
    }
}
