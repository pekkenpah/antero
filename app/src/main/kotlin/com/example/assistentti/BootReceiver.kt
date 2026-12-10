package com.example.assistentti

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.assistentti.data.AssistantRepository

/**
 * AlarmManager ei säilytä hälytyksiä laitteen käynnistyksen yli, joten
 * BOOT_COMPLETED-viestistä kaikki tulevat hälytykset ajastetaan uudelleen.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        runCatching {
            AssistantRepository(context).rescheduleAllAlarms()
        }
    }
}