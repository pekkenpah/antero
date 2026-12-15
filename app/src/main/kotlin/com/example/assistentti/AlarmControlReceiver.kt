package com.example.assistentti

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Vastaa hälytyksen lopetuspyynnöistä: notifikaation "Lopeta"-nappi ja
 * AlarmActivityn Lopeta-nappi lähettävät tämän broadcastin.
 *
 * Tärkeä: broadcast EI toimita Service-luokalle (palvelut eivät rekisteröi
 * broadcast-vastaanottajia), joten lopetus kulkee oman receiverin kautta.
 */
class AlarmControlReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Varmista, että kyseessä on nimenomaan lopetuspyyntö.
        if (intent.action != AlarmService.ACTION_STOP) return
        runCatching {
            // stopService pysäyttää AlarmServicen -> sen onDestroy() kutsuu
            // stopAll(), joka lopettaa äänen, värinän, herätysköyden ja
            // notifikaation. Näin "Lopeta"-nappi toimii mistä tahansa.
            context.stopService(Intent(context, AlarmService::class.java))
        }
    }
}
