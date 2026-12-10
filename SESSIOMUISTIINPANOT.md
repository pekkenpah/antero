# Sessiomuistiinpanot - Assistentti-sovelluksen ensimmäinen build
Päiväys: 9.12.2026

## Tavoite
Rakentaa Android-puhelimelle personal assistant -sovellus:
- Kalenterimerkinnät (otsikko, päivämäärä, aika, lisätiedot)
- Yksinkertaiset muistiinpanot / kauppalista (ruksittavia kohtia)
- Tiedot tallentuvat paikallisesti (JSON), toimii offline

## Tekninen valinta
- Kotlin + Jetpack Compose, Material 3
- Android Studio Rabbit (2026.2.x), SDK Platform 17 (API 37)
- AGP 9.0.1, Gradle 9.1.0, Kotlin 2.3.20
- compileSdk/targetSdk 37, minSdk 24
- Pakkaus: com.example.assistentti

## Projektin sijainti
C:\Users\Pekka\AndroidStudioProjects\Assistentti

Tärkeät tiedostot:
- MainActivity.kt, AssistantApp.kt (navigointi, FAB, dialogit)
- AssistantViewModel.kt
- data/Models.kt (Event, NoteItem)
- data/AssistantRepository.kt (JSON-tallennus: filesDir/assistentti_data.json)
- ui/CalendarScreen.kt, ui/NotesScreen.kt, ui/theme/*
- gradle/libs.versions.toml (riippuvuusversiot)

## Ratkaistut ongelmat
1. PowerShell/winget eivät toimi tässä ympäristössä -> käytetty Pythonia ja cmd-komentoja.
2. gradlew.bat ei toiminut ("not recognized"):
   a) Tiedosto oli LF-rivinvaihtoilla -> muutettu CRLF-muotoon.
   b) Varsinainen syy: järjestelmästä puuttuu .BAT/.CMDPATHEXT-muuttujasta
      (arvo oli vain .EXE;.COM). Kiertotie: gradle-wrapper.jar ajetaan suoraan
      Javalla (run_build.bat).
   Suositus: korjaa PATHEXT arvoksi .COM;.EXE;.BAT;.CMD;.VBS;.VBE;.JS;.JSE;.WSF;.WSH;.MSC
3. Build kaatui virheeseen "java.io.IOException: Invalid file path":
   syy: local.properties tiedoston sdk.dir-polku oli väärin muotoiltu.
   korjaus: sdk.dir=C:/Users/Pekka/AppData/Local/Android/Sdk (eteenmerkkitiedostot).

## RAM-tilanne (huomio)
- ~16 Gt RAMia, käytössä ~93 % (paikallinen AI-malli). Vapaa levytila n. 140 Gt.
- Buildit onnistuneet silti (1 min 3 s), mutta Gradle-daemon vie muistia.
- Emulaattori (2-4 Gt) raskas; suositus testata fyysisellä puhelimella (adb).

## Nykytila
- BUILD ONNISTUI (BUILD SUCCESSFUL, 36 taskia)
- APK: app\build\outputs\apk\debug\app-debug.apk (11,9 Mt)

## Seuraavat askeleet
1. Asenna APK puhelimelle (USB-debugging + adb install) tai avaa Android Studiossa.
2. Testaa: kalenterimerkinnän lisäys, muistiinpanojen lisäys, kauppalistan ruksaus.
3. Jatkokehitysideat: muokkaus, muistutusilmoitukset, jakaminen, tumma teema, pilvisynkronointi.

## Päivitys 10.12.2026: kalenterinäkymä + merkinnän kesto
- Kalenterivälilehti uudistui: kuukasinäkymä (päiväruudukko maanantai-ensimmäisenä,
  viikonpäiväotsikot Ma-Su, kuukauden nimi suomeksi), edellinen/seuraava-nuolet
  ja "Tänään"-painike.
- Päivinä, joilla on merkintöjä, näkyy pieni piste. Valittu päivä korostetaan,
  tämän päivä erillisellä värillä. Valitun päivän merkinnät listalla päivän otsikon alla.
- Event-malliin lisättiin durationMinutes (kesto minuutteina, 0 = ei kesto).
  Tallentuu JSON-tiedostoon avaimella "durationMinutes".
- Uuden merkinnän dialogissa kestovalinta: Ei / 15 min / 30 min / 1 t / 2 t / 3 t /
  Muu (vapaasti minuutteina). Merkintäkortti näyttää päättymisajan ja keston,
  esim. "09:00–10:30  •  Kesto: 1 t 30 min".
- Uudet apufunktiot: AssistantRepository.formatDurationFi(minutes) ja
  endTimeFrom(time, durationMinutes).
- BUILD ONNISTUI (8 s), APK: app\build\outputs\apk\debug\app-debug.apk (11,9 Mt).
- Huomio: FlowRow:n @OptIn-annotaatio on paketissa
  androidx.compose.foundation.layout.ExperimentalLayoutApi (ei androidx.compose.foundation).

## Sessio 2026-12-10 (jatko): valittu paiva + haraytys

BUILD SUCCESSFUL (8 s). APK: app\uild\outputspk\debugpp-debug.apk.

1. Kalenterin valittu paiva siirtyi AssistantApp-tason tilaksi (selYear/selMonth/
   selDay, rememberSaveable). AddEventDialog saa parametrit defaultYear/Month/Day,
   joten uuden merkinnan oletuspaiva on kalenterissa valittya paiva (aika = nyt).
   CalendarContent: selectedYear/Month/Day + onDaySelected-yhdistelija.
2. Haraytys: Event.alarmType = "none" | "vibrate" | "sound" (tallentuu JSONiin
   vain jos != "none"). Dialogissa chipit Ei / Varina / Aani; menneeseen aikaan
   varoitus, halytysta ei aseteta. Kortissa halytysmerki (Varina/Aani).
3. Halytys toteutus: AlarmManager + AlarmReceiver (varina = aaltoformaatiokuvio;
   aani = jarjestelman halytysaani ~8 s). PendingIntent FLAG_IMMUTABLE.
   HUOM: API 37:lla setExactAndAllowWhileIdle/setAndAllowWhileIdle vaativat
   ID-parametrin (0) - kaksiparametrinen versio poistynyt. Jos
   canScheduleExactAlarms() false -> setAndAllowWhileIdle-varavariantti.
4. BootReceiver ajastaa kaikki halytykset uudestaan BOOT_COMPLETED:sta
   (AlarmManager ei sadeyda kaynnistysten yli).
5. Manifestiin luvat: VIBRATE, RECEIVE_BOOT_COMPLETED, SCHEDULE_EXACT_ALARM,
   USE_EXACT_ALARM (sideload-helpotus; Play Store ei salli USE_EXACT_ALARMia).
6. CLI-buildiin JAVA_HOME: "C:\Program Files\Android\Android Studio\jbr".
