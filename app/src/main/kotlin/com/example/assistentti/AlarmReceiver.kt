package com.example.assistentti

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.app.NotificationChannel
import android.app.PendingIntent
import com.example.assistentti.data.AssistantRepository
import android.app.NotificationManager
import androidx.core.app.NotificationCompat

/**
 * Vastaa AlarmManagerin ajastamiin hälytyksiin.
 *
 * Pääpolku: käynnistää foreground-palvelun (AlarmService), joka pitempää
 * hälytystä äänenä tai värinänä riippumatta näytön tilasta. Taustalta
 * service-käynnistys on sallittu, koska tarkka AlarmManager-hälytys antaa
 * sovellukselle väliaikaisen taustasallimuksen.
 *
 * Fallback: jos palvelua ei voi käynnistää, toistetaan ääni tai värinä
 * suoraan receiveristä.
 */
class AlarmReceiver : BroadcastReceiver() {

    /**
     * BroadcastReceiver toimii "postinjakajana": Android herättää meidät
     * (sovellus saattaa olla täysin kiinni) ja antaa Intentin, jonka
     * Repository loi hälytystä ajastaessa. Toimimme sen mukaan, mikä
     * "action" (tehtävä) perässä on.
     */
    override fun onReceive(context: Context, intent: Intent) {
        // Esilmoitus: näytetään vain hiljainen notifikaatio, ei hälytystä.
        if (intent.action == ACTION_PRE_ALERT_FIRED) {
            postPreAlertNotification(context, intent)
            return
        }
        if (intent.action != ACTION_ALARM_FIRED) return
        val alarmType = intent.getStringExtra(EXTRA_ALARM_TYPE) ?: return
        if (alarmType == ALARM_NONE) return

        if (startAlarmService(context, intent)) return

        // Fallback: suora toisto, ellei palvelua voitu käynnistää.
        when (alarmType) {
            ALARM_VIBRATE -> vibrateDevice(context)
            ALARM_SOUND -> playAlarmSound(context)
        }
    }

    /**
     * Yrittää käynnistää hälytyspalvelun. Palauttaa true, jos onnistui.
     *
     * Kotlin-vinkki: runCatching { ... }.isSuccess on try-catin Kotlin-muoto.
     * Taustalta service-käynnistys saattaa estyä (esim. OEM-rajoitukset),
     * jolloin isSuccess on false ja pudotetaan suoratoistoon (fallback).
     */
    private fun startAlarmService(context: Context, intent: Intent): Boolean = runCatching {
        val dateTime = listOfNotNull(
            intent.getStringExtra(EXTRA_DATE),
            intent.getStringExtra(EXTRA_TIME)
        ).joinToString(" ")
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            putExtra(EXTRA_ALARM_TYPE, intent.getStringExtra(EXTRA_ALARM_TYPE))
            putExtra(EXTRA_TITLE, intent.getStringExtra(EXTRA_TITLE))
            putExtra(EXTRA_DATE_TIME, dateTime)
        }
        context.startForegroundService(serviceIntent)
        true
    }.isSuccess

    private fun alarmAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

    /**
     * Fallback-värinä: one-shot 900 ms x3.
     *
     * Kotlin-vinkki: doBuzz on paikallinen funktio, joka kutsuu itseään
     * (rekursio). Handler.postDelayed siirtaa seuraavan kutsun pääsäikeelle
     * (UI thread) jonoon, joten sovellus ei blokkaa odottaessaan.
     */
    private fun vibrateDevice(context: Context) {
        val appContext = context.applicationContext
        val buzzMs = 900L
        val repeats = 3
        val handler = Handler(Looper.getMainLooper())
        var count = 0
        fun doBuzz() {
            count++
            val effect = VibrationEffect.createOneShot(buzzMs, VibrationEffect.DEFAULT_AMPLITUDE)
            if (Build.VERSION.SDK_INT >= 31) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(effect, alarmAttributes())
            } else if (Build.VERSION.SDK_INT >= 26) {
                (appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
                    ?.vibrate(effect, alarmAttributes())
            } else {
                @Suppress("DEPRECATION")
                (appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.vibrate(buzzMs)
            }
            if (count < repeats) handler.postDelayed({ doBuzz() }, buzzMs + 300)
        }
        doBuzz()
    }

    /**
     * Hiljainen esilmoitusnotifikaatio: ei ääntä, ei värinää, ei
     * hälytyskäyttäytymistä — vain banneri, joka aukeaa sovellukseen.
     *
     * Kanava luodaan null-äänellä ja vibration pois päältä -> Android
     * ei tee notifikaatiosta ääntä eikä värise minkään asetuksen nojalla.
     */
    private fun postPreAlertNotification(context: Context, intent: Intent) = runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "pre_alert"
        if (nm.getNotificationChannel(channelId) == null) {
            val channel = NotificationChannel(
                channelId,
                "Esilmoitukset",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            channel.setSound(null, null)
            channel.enableVibration(false)
            nm.createNotificationChannel(channel)
        }
        val eventId = intent.getStringExtra(EXTRA_EVENT_ID) ?: ""
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Merkintä"
        val dateTime = listOfNotNull(
            intent.getStringExtra(EXTRA_DATE)?.let { AssistantRepository.formatDateFi(it) },
            intent.getStringExtra(EXTRA_TIME)
        ).joinToString(" ")
        val mins = intent.getIntExtra(EXTRA_PRE_ALERT_MINUTES, 10)
        val openPi = PendingIntent.getActivity(
            context,
            eventId.hashCode() + 17,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle("Merkintä lähestyy")
            .setContentText("'$title' alkaa $dateTime ($mins min päästä)")
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()
        nm.notify(eventId.hashCode() + 23, notification)
    }

    /**
     * Fallback-ääni: Ringtone USAGE_ALARM-attribuuteilla ~8 s.
     *
     * Kotlin-vinkki: ?: (elvis-operaattori) palauttaa vasemman puolen, jos
     * se ei ole null; oikea puoli on "varasuunnitelma". Ketjuna tämä
     * tarkoittaa: kokeile kahta URI-lähdettä, lopulta luovuta jos kumpikaan
     * ei tuota ääntä.
     *
     * Audio focus: pyydetään Androidilta lupaa Soittaa ääni, joka ohittaa
     * muut median soittimet. Jos fokus ei myönnytä, fokus pyydetään
     * takaisin (focusRequest = null).
     */
    private fun playAlarmSound(context: Context) {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return
        val ringtone: Ringtone = RingtoneManager.getRingtone(context, uri) ?: return
        ringtone.audioAttributes = alarmAttributes()
        ringtone.isLooping = true

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        var focusRequest: AudioFocusRequest? = null
        if (Build.VERSION.SDK_INT >= 26 && am != null) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(alarmAttributes())
                .build()
            if (am.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                focusRequest = null
            }
        }

        ringtone.play()
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching { if (ringtone.isPlaying) ringtone.stop() }
            if (Build.VERSION.SDK_INT >= 26 && focusRequest != null) {
                am?.abandonAudioFocusRequest(focusRequest)
            }
        }, 8000)
    }

    companion object {
        // Vakiot koodaavat sopimuksen Repositoryn ja tämän luokan välillä:
        // samat action- ja extra-avaimet molemmin puolin. Ne eivät muutu.
        const val ACTION_ALARM_FIRED = "com.example.assistentti.ALARM_FIRED"
        const val ACTION_PRE_ALERT_FIRED = "com.example.assistentti.PRE_ALERT_FIRED"
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_ALARM_TYPE = "alarm_type"
        const val EXTRA_TITLE = "event_title"
        const val EXTRA_DATE = "event_date"
        const val EXTRA_TIME = "event_time"
        const val EXTRA_DATE_TIME = "date_time"
        const val EXTRA_PRE_ALERT_MINUTES = "pre_alert_minutes"

        const val ALARM_NONE = "none"
        const val ALARM_VIBRATE = "vibrate"
        const val ALARM_SOUND = "sound"
    }
}
