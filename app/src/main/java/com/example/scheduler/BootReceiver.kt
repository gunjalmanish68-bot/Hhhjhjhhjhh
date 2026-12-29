package com.example.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // Alarms are automatically synced from Firestore once the user opens Voxa.
            Log.d("BootReceiver", "Device boot completed; Voxa schedules will re-sync on launch.")
        }
    }
}
