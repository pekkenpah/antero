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

## Hälytyskorjaus (äänitilan riippumattomuus) - 2026-12-10
User: ääni soi vain äänellisessä tilassa; värinä ei toiminut lainkaan.
Syyt ja korjaukset (AlarmReceiver.kt):
1. Ääni: Ringtonelle asetetaan eksplisiittiset audioAttributes =
   USAGE_ALARM + CONTENT_TYPE_SONIFICATION (aiemmin oletusattribuutit,
   jotka noudattivat soittoäänen ääniprofiilia -> vaimenivat hiljaisessa
   tilassa). Lisäksi äänifocus: AudioFocusRequest(GAIN_TRANSIENT) +
   USAGE_ALARM-attribuutit, focus vapautetaan kun ääni pysäytetään (8 s).
2. Värinä: USAGE_ALARM-attribuutit vibrate(kutsuun) -> järjestelmä
   kohtelee hälytyksenä, sallitaan hiljaisessa/DND-tilassa. One-shot
   900 ms x3 Handler-postDelayed-toistolla (alkuperäinen custom waveform
   -1-repeat vaihdettu, koska ei toiminut luotettavasti). Käytetään
   applicationContextia ja null-turvallisia castteja.
3. API 37: android.media.AudioFocusRequest on nyt TOP-LEVEL-luokka
   (ei AudioManager.AudioFocusRequest-sisäluokka) -> import muuttui.
Huom: Gradle-daemon kaatui kerran (JVM crash, muistipula) -- ./gradlew --stop
ja uudelleenyritys auttoi.
Build OK, APK app\build\outputs\apk\debug\app-debug.apk.

## Full-screen -hälytys (OnePlus Nord 2 / OxygenOS) - 2026-12-10
User: ei ääni eikä värinä toiminut värinä-/äänetön-tilassa (USAGE_ALARM-attribuutit
eivät riittäneet OnePlusilla).
Ratkaisu: AlarmManagerin hälytys -> AlarmReceiver postaa full-screen -ilmoituksen
(IMPORTANCE_MAX, channel "alarms", setBypassDnd, fullScreenIntent -> AlarmActivity).
Full-screen intent herättää näytön ja ohittaa hiljaisen tilan even OEM:illä.
AlarmActivity (Compose): MediaPlayer USAGE_ALARM loop + audio focus GAIN;
värinä 700ms one-shot joka sekunti; setShowWhenLocked/setTurnScreenOn; wake lock;
"Lopeta hälytys" -nappi. Fallback (post_NOTIFICATIONS ei myönnetty): suora
Ringtone/vibrä toisto receiverista.
MainActivity kysyy POST_NOTIFICATIONS-lupaa (API 33+, requestPermissions 4711).
Manifest: +POST_NOTIFICATIONS, +WAKE_LOCK, AlarmActivity exported=false
excludeFromRecents. Repository: pending intentiin title/date/time-extrat.
Kotlin-virheet korjattu: AudioFocusRequest top-level (API 37); if-else ?: return
tulkkiintyi väärin -> pura vm ?: return.
Build OK.

## Hälytys korvattu foreground service -ravilla (OnePlus/OxygenOS) - 2026-12-10
User: full-screen -notifikaatio ei launchauttnut automaattisesti OnePlus Nord 2:lla
(OxygenOS esti taustalta launchautumisen); notifikaatio värähti kerran ja
hälytys alkoi vasta kun notifikaatiota painettiin. Ei hälytystä kun näyttö
suljettu/lukossa.
Ratkaisu: AlarmService = foreground service (type mediaPlayback):
- AlarmReceiver -> startForegroundService(AlarmService) (exact-alarm antaa
  temp whitelistin taustaksiajoon). Fallback: suora ääni/värinä jos
  SecurityException.
- Service: ääni = MediaPlayer USAGE_ALARM loop (soi kunnes Lopeta) +
  värinä 700ms/1s; FGS-notification (IMPORTANCE_LOW, ongoing) jossa
  "Lopeta"-toiminto (broadcast ACTION_STOP) + avaava contentIntent.
- AlarmActivity: pelkkä UI + Lopeta-nappi, joka broadcastoi ACTION_STOP;
  soittaa itse vain jos AlarmService.isActive == false (fallback-tapaus).
- START_REDELIVER_INTENT; wake lock 15 min; ääni focus GAIN.
- Manifestiin: FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK,
  MODIFY_AUDIO_SETTINGS + <service foregroundServiceType=mediaPlayback>.
- Poistettu full-screen -notifikaatiopolut (ei enää double-värinää).
Build OK. APK app/build/outputs/apk/debug/app-debug.apk.

## Hälytys 2. korjaus: lopetus + näytön ollessa kiinni - 2026-12-10
User: alarm ei huomaamassa kun naytto pois paalta; "Lopeta"-notifikaatio ei toiminut,
puhelin piti kaynnistaa uudelleen. ONEPLUS Nord 2, OxygenOS, targetSdk 37.

Löytyneet viat:
1. "Lopeta" ei toiminut: PendingIntent.getBroadcast osoitti Service-luokalle, mutta
   servicesit eivat ota broadcasteja -> nappi teki mitan. Uusi AlarmControlReceiver
   (exported=false) -> context.stopService. Seka notifikaation lopeta-nappietta
   AlarmActivityn stopAlarmAndFinish lahtaa nakaymaan sen.
2. Naytto kiinni = ei huimea: setExactAndAllowWhileIdle on tavallinen alarmi, jonka
   OxygenOS freezeaa deep sleepissa. Vaihdettu setAlarmClock (jarjestelmatason
   heratyskello, alarmi-ikoni statusbariin, paastoo app freeze):
   AssistantRepository.scheduleAlarm + alarmShowIntent(event) -> AlarmActivity.
3. AlarmService FGS-notifikaatio: kanava IMPORTANCE_HIGH + setSound(null,null) +
   enableVibration(false), notificationiin setFullScreenIntent(openPi, true) ->
   avaa lukitusnayton AlarActivityn.
4. MainActivity: requestIgnoreBatteryOptimizations() (REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
   -> OxygenOS ei tapa taustapalvelua.

Build OK (JAVA_HOME = C:\Program Files\Android\Android Studio\jbr, adb asenna -r).
Huom: build shellissa pitaa exportata JAVA_HOME.

## Merkintien muokkaus lisatty - 2026-12-10
User: hallitykset toimivat nyt (nayton ollessa kiinni) -> setAlarmClock + FGS +
lopetus-receiver ratkaisivat ongelman. Seuraavaksi pyydetty: muokata olemassa
olvia kalenterimerkintoja.

Toteutus:
- AssistantRepository.updateEvent(id, ...): paivittaa kentat, jarjesta,
  cancelAlarm(id) + scheduleAlarm(updated) (uusi hallitys ajastetaan puhtaalta).
- AssistantViewModel: updateEvent-lasitulkku.
- CalendarScreen:
  - EventCard saa muokkausnapin (lyijikuna-ikoni U+270F) poiston viereen.
  - CalendarContent-parametri onEdit: (Event) -> Unit.
  - AddEventDialog existing: Event? -parametri: tayttaa otsikon, laisan tiedot,
    paivan/ajan, keston (presetin ulkopuolinen kesto -> "Muu"-chip + oma kentta)
    ja hallitystyypin. Otsikko "Muokkaa merkintaa" vs "Uusi merkintä".
- AssistantApp: editingEvent-tila; EventCardin muokkaus avaa dialogin;
  onConfirm -> updateEvent tai addEvent riippuen editingEventista.

Build OK, APK 23:31; dex-tarkistus: AlarmControlReceiver + "Muokkaa merkint" +
updateEvent naytyvat. Huom: gradle saattaa sanoa UP-TO-DATE - vertaile APK:n
sisalto jos epailitat.

## Poiston vahvistusdialogi - 2026-12-10
User: lisaa "oletko varma?" poiston nayytteelle, etta muistutusta ei poisteta vahingossa.
Toteutus (AssistantApp):
- pendingDeleteEvent / pendingDeleteNoteId -tilat; poistonapp asettaa ne sijaan
  etta poistaisi heti.
- AlertDialog "Poista merkint?" (otsikko, pvm+klo, "Toimintoa ei voi peruua")
  ja "Poista muistiinpano?" -> Poista / Peruuta.
- CalendarContent.onede-signatuuri muutettu (Event) -> Unit, jotta dialogi
  nayttaa merkinnan tiedot.
Build OK 23:58, dex-tarkistys OK.

## Muistiinpanoiden muokkaus - 2026-12-11
User: muistiinpanot-osiossa uuden luominen + helppo muokkaus (kauppalistan
itemien lisays/poisto), vain poisto kysyy vahvistusta.
Toteutus:
- Repository.updateNote(id, text) + ViewModel-pass-through.
- NotesScreen: NoteRowssa muokkausnappi (lyijikona) ja teksti klikattava
  -> EditNoteDialog (esitaytetty teksti, Tallenna/Peruuta).
- Poisto: edellinen vahvistusdialogi (pendingDeleteNoteId) pysyy.
- AssistantApp: editingNote-tila + EditNoteDialog-wiring.
Build OK 00:12, dex-tarkistus OK.

## Muistiinpano-objektit (lista vs. teksti) - 2026-12-11
User: muistiinpanot olivat litteita kauppalista-itemeita; halutaan
muistiinpano-objekteja, joilla joko itemilista TAI vapaamuotoinen teksti.
Toteutus:
- Models.kt: uusi Note(id, title, kind=list/text, content, items).
- Repository: notes StateFlow<List<Note>>; addNote(title, kind),
  renameNote, updateNoteText, addItem/updateItem/toggleItem/deleteItem
  (noteId+itemId), deleteNote. Loadissa migraatio: vanhat litteat
  NoteItemit -> yksi "Kauppalista" -listamuistiinpano.
- NotesScreen: NoteCardit (laajennettavat), listan itemirivit
  (ruksi/muokkaa/poista + "Lisaa itemi"), tekstin muistiinpano
  (napauta teksta -> muokkaus). NewNoteDialog (FilterChip Lista/Teksti),
  yleinen SimpleTextDialog.
- AssistantApp: wiring + poistovahvistus mainitsee nimen; vain
  koko muistiinpanon poisto kysyy, itemien poisto ei.
Build OK 00:39, dex-tarkistus OK.

## Kohde-sana + aikaleima - 2026-12-11
User: "itemi"-sana pois -> suomenkielinen vaihtoehto; muistiinpanojen
otsikoihin automaattinen aikaleima.
Toteutus:
- sanat: "Lisaa kohde", "Muokkaa kohdetta", label "Kohde, esim. maito..."
  (NotesScreen + AssistantApp). Koodikommentit saivat "itemi"-sanat talteen.
- Note.createdAt: Long (epoch millis), setataan addNote:ssa; save/load
  kirjaavat "createdAt"-kentan.
- AssistantRepository.formatDateTimeFi(millis) -> "11.12.2026 klo 14:30".
- NoteCardin toinen rivi = aikaleima + " . " + tilannekatsaus
  (lista: x/y valmista, teksti: ensimmainen rivi), maxLines=1 ellipsis.
Build OK 00:49, dex-tarkistus OK (uudet tekstit, vanha poissa).

## Nimi Antero - 2026-12-11
User: sovelluksen nimi "Antero" "Assistenttin" sijaan.
Toteutus: res/values/strings.xml app_name -> "Antero" (manifestin
android:label viittaa siihen). Pakkausnimi com.example.assistentti
ja tarunimet (Theme.Assistentti, AssistenttiTheme) jivat sisaisiksi.
Build OK 00:55; resources.arsc sisaltaa "Antero".

## Esilmoitus 10 min ennen merkintaa (notifikaationa) - 2026-12-15
User: toteuta kohta 4 (esiahalytys) mutta vain notifikaationa, ei halytyksena;
varoitusnotifikaatio 10 min ennen merkintaa.

Toteutus:
1. Models.kt: Event + `preAlertMinutes: Int = 0` (0 = ei esilmoitusta).
2. AssistantRepository: addEvent/updateEvent ottavat preAlertMinutes-parametrin;
   tallennus JSONiin ("preAlertMinutes" jos > 0); load() lukee sen.
   schedulePreAlert(event): ajastaa setAndAllowWhileIdle (epatas, Doze-yhteensopiva,
   EI setAlarmClock -> ei halytyskaytymysta) trigger = event - preAlertMinutes.
   PendingIntent: action ACTION_PRE_ALERT_FIRED, requestCode eventId.hashCode() + 13.
   cancelAlarm peruu myos esilmoituksen (+13-requestCode). rescheduleAllAlarms
   ajastaa myos esilmoitukset (boot-completeen).
3. AlarmReceiver: ACTION_PRE_ALERT_FIRED -> postPreAlertNotification:
   hiljainen notifikaatio (kanava "pre_alert", IMPORTANCE_DEFAULT, setSound(null,null),
   enableVibration(false)); otsikko "Merkintä lähestyy", teksti "'<otsikko>' alkaa
   <pv> <aika> (10 min päästä)"; auto-cancel; napautus avaa sovelluksen.
   Ei ääntä, ei värinää, ei full-screen-intentiä.
4. CalendarScreen.AddEventDialog: Switch "Esilmoitus 10 min ennen" (oletus ON
   uusille merkinnille; muokattavassa merkinnän oma arvo). onConfirm signature
   + 7. param (Int, 10 tai 0).
5. AssistantViewModel + AssistantApp: preAlertMinutes-kulku läpi.

BUILD SUCCESSFUL, app-debug.apk 12.0 MB, 2026-12-15 22:46.
