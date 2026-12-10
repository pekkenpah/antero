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

    override fun onReceive(context: Context, intent: Intent) {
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

    /** Fallback-värinä: one-shot 900 ms x3. */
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

    /** Fallback-ääni: Ringtone USAGE_ALARM-attribuuteilla ~8 s. */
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
        const val ACTION_ALARM_FIRED = "com.example.assistentti.ALARM_FIRED"
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_ALARM_TYPE = "alarm_type"
        const val EXTRA_TITLE = "event_title"
        const val EXTRA_DATE = "event_date"
        const val EXTRA_TIME = "event_time"
        const val EXTRA_DATE_TIME = "date_time"

        const val ALARM_NONE = "none"
        const val ALARM_VIBRATE = "vibrate"
        const val ALARM_SOUND = "sound"
    }
}
