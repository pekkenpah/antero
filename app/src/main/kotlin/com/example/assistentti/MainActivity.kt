package com.example.assistentti

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.assistentti.ui.theme.AssistenttiTheme

/**
 * Sovelluksen ainoa pää-Activity: sisältää koko Compose-Käyttöliittymän.
 * ComponentActivity on Android X:n versio Activity:stä, joka tukee Composea.
 */
class MainActivity : ComponentActivity() {
    /**
     * Activityn elinkaaren ensimmäinen vaihe. "savedInstanceState" sisältää
     * tilan, jonka Android saattoi vapauttaa muistista (esim. ruudun pyöriessä) —
     * Compose hoitaa tilan palauttamisen itse, joten sitä ei täällä käytetä.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Android 13+: kysy notifikaatiolupa, jotta hälytykset voivat näyttää
        // full-screen -ilmoituksen (myös hiljaisessa tilassa).
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            @Suppress("DEPRECATION")
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4711)
        }

        // OxygenOS voi pysäyttää taustalla hälyttävän palvelun: pyydetään
        // sovellus akun optimoinnin ulkopuolelle (käyttäjän hyväksymämä).
        requestIgnoreBatteryOptimizations()

        enableEdgeToEdge()
        setContent {
            AssistenttiTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AssistantApp()
                }
            }
        }
    }

    /**
     * Pyytää järjestelmää sallimaan sovelluksen ajamisen taustalla ilman
     * akun optimointia — OxygenOS saattaa muuten tappaa hälytyspalvelun.
     * Käyttäjä hyväksyy pyynnön järjestelmän dialogissa.
     */
    private fun requestIgnoreBatteryOptimizations() {
        // runCatching: jos laite ei tue tätä intenttiä, heitettään poikkeus
        // ei kaada sovellusta; result hylätään (emme välitä onnistummeko).
        runCatching {
            // "as" = turvaava käännös (cast). Jos saisimme väärän tyyppisen
            // palvelun, tämä heittää — ja runCatching ottaa sen hoitaakseen.
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }
    }
}
