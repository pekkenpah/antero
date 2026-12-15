package com.example.assistentti

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.assistentti.ui.theme.AssistenttiTheme

/**
 * Hälytysnäkymä: avataan hälytysnotifikaatiosta (tai fallback-polut).
 * Jos AlarmService on käynnissä, se hoitää äänen/värinän ja näkymä vain
 * tarjoaa "Lopeta" -napin. Jos palvelua ei ole (fallback), näkymä soi
 * hälytyksen itse.
 */
class AlarmActivity : ComponentActivity() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var buzzHandler: Handler? = null
    private var buzzRunnable: Runnable? = null
    private var focusRequest: AudioFocusRequest? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Herätä näyttö ja näytä hälytys vaikka laite on lukittuna.
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val alarmType = intent.getStringExtra(AlarmReceiver.EXTRA_ALARM_TYPE)
        if (!AlarmService.isActive) {
            // Fallback: hälytyspalvelua ei käynnissä -> näkymä hoitää hälytyksen itse.
            if (alarmType == AlarmReceiver.ALARM_SOUND) startSound() else startVibration()
        }

        val title = intent.getStringExtra(AlarmReceiver.EXTRA_TITLE) ?: "Muistutus"
        val dateTime = intent.getStringExtra(AlarmReceiver.EXTRA_DATE_TIME) ?: ""
        setContent {
            AssistenttiTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AlarmScreen(title, dateTime) { stopAlarmAndFinish() }
                }
            }
        }
    }

    /**
     * Hälytysnäkymän sisältö.
     *
     * Kotlin/Compose-vinkki: onStop on funktiotyyppinen parametri
     * ("() -> Unit" = funktio, jolla ei ole parametreja eikä paluuarvoa).
     * Napautus kutsuu sitä — luokan stopAlarmAndFinish-funktio annetaan
     * tänne luokasta, jolloin Activity hoitaa lopetuksen.
     */
    @Composable
    private fun AlarmScreen(title: String, dateTime: String, onStop: () -> Unit) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("⏰", fontSize = 72.sp)
            Spacer(Modifier.height(20.dp))
            Text(
                title,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (dateTime.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    dateTime,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(56.dp))
            Button(onClick = onStop, modifier = Modifier.fillMaxWidth(0.72f).height(64.dp)) {
                Text("Lopeta hälytys", fontSize = 20.sp)
            }
        }
    }

    private fun stopAlarmAndFinish() {
        // Pysäytä myös hälytyspalvelu, jos se on käynnissä taustalla.
        sendBroadcast(Intent(this, AlarmControlReceiver::class.java).setAction(AlarmService.ACTION_STOP))
        stopAll()
        finish()
    }

    // onDestroy varmistaa, että ääni/värähdys loppuu AINA, vaikka käyttäjä
    // painaisi "Takaisin"-nappia äläkä "Lopeta hälytystä" -nappia.
    override fun onDestroy() {
        stopAll()
        super.onDestroy()
    }

    private fun startSound() {
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: return
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(this@AlarmActivity, uri)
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

    /** Sammuttaa äänen, värinän ja äänifokuksen (sama kaava kuin AlarmServicessä). */
    private fun stopAll() {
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
    }

    private fun alarmAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
}
