package com.gabigod.voltbattery

import android.app.Application
import com.gabigod.voltbattery.data.AppPrefs
import com.gabigod.voltbattery.data.BatteryDb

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
    }

    companion object {
        lateinit var instance: VoltApp
            private set
    }
}
