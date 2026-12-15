package com.example.assistentti

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat

/**
 * Foreground service, joka ylläpitää hälytystä toistuvasti kunnes käyttäjä
 * lopettaa. Toimii riippumatta näytön tilasta: ääni ja värinä soivat vaikka
 * näyttö olisi suljettuna tai lukitusnäytöllä.
 *
 * Käynnistyy AlarmReceiverista (AlarmManagerin tarkka hälytys antaa
 * sovellukselle väliaikaisen taustasallimuksen service-käynnistykseen).
 */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var buzzHandler: Handler? = null
    private var buzzRunnable: Runnable? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var focusRequest: AudioFocusRequest? = null

    // Service ei ole "bound" — palauttamalla null kerromme, että palvelua
    // käytetään vain startForegroundService-komennolla, ei liitännän kautta.
    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Palvelun sydän: tämä kutsutaan aina, kun palvelu käynnistetään
     * (myös, jos järjestelmä käynnistää sen uudelleen).
     *
     * Palautusarvo kertoo, mitä Androidin tulee tehdä, jos prosessi
     * tapetaan kesken:
     * - START_NOT_STICKY: älä käynnistä uudelleen
     * - START_REDELIVER_INTENT: käynnistä uudelleen SAMALLA intentillä
     *   (hälytys ei saa kadota, vaikka prosessi tapettaisiin)
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent.action == ACTION_STOP) {
            stopAll()
            stopSelf()
            return START_NOT_STICKY
        }
        val alarmType = intent.getStringExtra(AlarmReceiver.EXTRA_ALARM_TYPE) ?: AlarmReceiver.ALARM_VIBRATE
        val title = intent.getStringExtra(AlarmReceiver.EXTRA_TITLE) ?: "Muistutus"
        val dateTime = intent.getStringExtra(AlarmReceiver.EXTRA_DATE_TIME) ?: ""

        createChannel()
        startForegroundNotification(title, dateTime)
        isActive = true
        acquireWakeLock()
        when (alarmType) {
            AlarmReceiver.ALARM_SOUND -> {
                startSound()
                startVibration() // värinä tehostaa äänihälytystä
            }
            else -> startVibration()
        }
        return START_REDELIVER_INTENT
    }

    /** Jatkuva hälytysnotifikaatio (LOW importance, ei omaa värähdystä):
     *  sisältäisi avaa AlarmActivityn ja "Lopeta" -napin. */
    private fun startForegroundNotification(title: String, dateTime: String) {
        // setOngoing(true): notifikaatiota ei voi pyyhkiä pois napauttamalla.
        // setFullScreenIntent: myös lukitusnäytöllä näytetään koko näytön varoitus.
        val openPi = PendingIntent.getActivity(
            this,
            NOTIFY_ID_OPEN,
            Intent(this, AlarmActivity::class.java)
                .putExtra(AlarmReceiver.EXTRA_TITLE, title)
                .putExtra(AlarmReceiver.EXTRA_DATE_TIME, dateTime),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPi = PendingIntent.getBroadcast(
            this,
            NOTIFY_ID_STOP,
            Intent(this, AlarmControlReceiver::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle("⏰ $title")
            .setContentText(if (dateTime.isEmpty()) "Hälytys käynnissä" else dateTime)
            .setOngoing(true)
            .setContentIntent(openPi)
            .setFullScreenIntent(openPi, true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Lopeta", stopPi)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            // HIGH: jotta fullScreenIntent launchautuu myös lukitusnäytöltä.
            // Ääni/värähdys kanavasta pois: hälytystä soi/järisee AlarmService.
            val channel = NotificationChannel(CHANNEL_ID, "Hälytys käynnissä", NotificationManager.IMPORTANCE_HIGH)
            channel.description = "Näyttää hälytyksen tilan ja tarjoaa lopetusnapin"
            channel.enableVibration(false)
            channel.setSound(null, null)
            nm.createNotificationChannel(channel)
        }
    }

    /** Ääni: MediaPlayer + USAGE_ALARM-attribuutit, toistoaikaa kunnes lopetetaan. */
    private fun startSound() {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(this@AlarmService, uri)
                isLooping = true
                setAudioAttributes(alarmAttributes())
                prepare()
                start()
            }
        }
        requestAlarmFocus()
    }

    private fun requestAlarmFocus() {
        if (Build.VERSION.SDK_INT < 26) return
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(alarmAttributes())
            .build()
        focusRequest = req
        runCatching { am.requestAudioFocus(req) }
    }

    /**
     * Värinä: 700 ms one-shot joka toinen sekunti, USAGE_ALARM-attribuuteilla.
     *
     * Kotlin-vinkki: "object : Runnable { ... }" on anonyymi objekti —
     * luodaan yksi Runnable-olio, joka ylikirjoittaa run()-metodin.
     * handler.postDelayed(this, 1000) tekee toistosta silmukan: runnable
     * asettaa itsensä takaisin jonoon, kunnes stopAll() poistaa sen.
     */
    private fun startVibration() {
        val vm: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        val v: Vibrator = vm ?: return
        vibrator = v
        val handler = Handler(Looper.getMainLooper())
        buzzHandler = handler
        val runnable = object : Runnable {
            override fun run() {
                runCatching {
                    if (Build.VERSION.SDK_INT >= 26) {
                        v.vibrate(
                            VibrationEffect.createOneShot(700, VibrationEffect.DEFAULT_AMPLITUDE),
                            alarmAttributes()
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(700)
                    }
                }
                handler.postDelayed(this, 1000)
            }
        }
        buzzRunnable = runnable
        handler.post(runnable)
    }

    override fun onDestroy() {
        stopAll()
        isActive = false
        super.onDestroy()
    }

    /** Sammuttaa kaikki hälytyslähteet. Kutsutaan sekä lopetuksesta
     *  että onDestroy:ssa — varmuuden vuoksi mitään ei jää päälle. */
    private fun stopAll() {
        // ?.let { } = "jos ei-null, aja tämä lohko sille".
        // removeCallbacks poistaa jonotetun toistotehtävän.
        buzzRunnable?.let { buzzHandler?.removeCallbacks(it) }
        buzzRunnable = null
        buzzHandler = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        player?.let { p -> runCatching { p.stop(); p.release() } }
        player = null
        if (Build.VERSION.SDK_INT >= 26) {
            focusRequest?.let {
                (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.abandonAudioFocusRequest(it)
            }
        }
        focusRequest = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun alarmAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

    /**
     * PARTIAL_WAKE_LOCK pitää prosessorin hereillä (mutta ei näyttöä),
     * jotta hälytys jatkuu vaikka laite menisi uneen.
     *
     * acquire(15 min) on turvamekanismi: lukko vapautuu itse 15 minuutin
     * kuluttua, jotta hälytys ei jää ikuisesti päälle jos jotain menee pieleen.
     */
    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Assistentti:AlarmWakeLock")
            wakeLock?.acquire(15 * 60 * 1000L)
        }
    }

    companion object {
        const val ACTION_STOP = "com.example.assistentti.STOP_ALARM"

        /** True kun hälytyspalvelu on käynnissä (AlarmActivity tarkistaa tämän).
         *
         *  @Volatile: muuttuja luetaan/kirjoitetaan suoraan päämuistista,
         *  ei välimuistista — tärkeää, koska eri säikeet (Service, Activity)
         *  lukevat sitä. "private set" estää asettamisen luokan ulkopuolella.
         */
        @Volatile
        var isActive: Boolean = false
            private set

        private const val CHANNEL_ID = "alarm_active"
        private const val NOTIFICATION_ID = 4712
        private const val NOTIFY_ID_OPEN = 4713
        private const val NOTIFY_ID_STOP = 4714
    }
}
