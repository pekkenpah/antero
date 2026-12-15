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
        // Suodatetaan pois kaikki muut broadcastit: huomiomme vain käynnistysilmoitus.
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // runCatching = "yritä, älä kaadu virheeseen": jos jotain menee
        // pieleen (esim. tallennustila ei ole valmis), sovellus ei kaada.
        runCatching {
            AssistantRepository(context).rescheduleAllAlarms()
        }
    }
}