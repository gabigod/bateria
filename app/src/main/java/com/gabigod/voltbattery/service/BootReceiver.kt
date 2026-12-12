package com.gabigod.voltbattery.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restarts the monitor after a reboot so mAh tracking keeps working. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            MonitorService.start(context)
        }
    }
}
