package com.nexo.choptorch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val prefs = Preferences(context)
            if (prefs.anyGestureEnabled) {
                ChopService.start(context)
            }
            if (prefs.speedEnabled) {
                SpeedMonitorService.start(context)
            }
        }
    }
}
