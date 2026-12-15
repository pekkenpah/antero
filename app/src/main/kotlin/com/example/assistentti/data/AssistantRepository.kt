package com.example.assistentti.data

import android.app.AlarmManager
import com.example.assistentti.AlarmActivity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.assistentti.AlarmReceiver
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.UUID

/**
 * Pitää kaiken datan muistissa ja tallentaa sen JSON-tiedostoon
 * sovelluksen omalla tallennusalueella (filesDir).
 *
 * "Yhden totuuden lähde" (single source of truth): kaikki luku ja kirjoitus
 * kulkee tästä luokasta, joten data ei pääse koskaan epäsynkroonaan.
 *
 * Kotlin-vinkki: "class AssistantRepository(appContext: Context)" on
 * primäärikonstruktori — parametri otetaan talteen omaksi ominaisuudeksi
 * (context), jotta metodeissa ei tarvitse sitä aina erikseen pyytää.
 */
class AssistantRepository(appContext: Context) {

    private val context = appContext
    // Sovelluksen yksityinen tallennusalue: sisältöä ei näytetä muille,
    // ja tiedosto poistuu, kun sovellus poistetaan laitteesta.
    private val file = File(context.filesDir, "assistentti_data.json")

    // "_"-alkuinen backing state: luokka lukee ja kirjoittaa tätä, mutta
    // ulkomaailma saa nähdä vain StateFlow-näkymän (alempi rivi). Näin kukaan
    // ei voi asettaa listaa väärässä kohtaa ohittaessa tallennuksen.
    private val _events = MutableStateFlow<List<Event>>(emptyList())
    val events: StateFlow<List<Event>> = _events

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes

    // init-lohko ajetaan automaattisesti, kun luokka rakennetaan —
    // eli data luetaan levyltä heti ensimmäisen kerran.
    init {
        load()
    }

    /**
     * Lukee JSON-tiedoston ja palauttaa datan muistiin.
     *
     * Kotlin-vinkki 1: "runCatching { ... }" ajaa lohkon ja nappaa
     * mahdollisen poikkeuksen Result-objektiin sen sijaan, että se kaataisi
     * sovelluksen. Tiedosto voi olla korruptoitunut -> ei kaaduta, vaan
     * toimitaan tyhjällä datalla.
     *
     * Kotlin-vinkki 2: "if (!file.exists()) return" palauttaa KOKO
     * load()-funktion (ns. non-local return), ei vain lambdaa.
     *
     * Kotlin-vinkki 3: opt*-funktiot (optString, optInt, ...) ovat
     * "palauta oletusarvo, jos avain puuttuu" -versio heittävistä optioista.
     */
    private fun load() {
        runCatching {
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            val evArr = root.optJSONArray("events") ?: JSONArray()
            _events.value = (0 until evArr.length()).map { i ->
                val o = evArr.getJSONObject(i)
                Event(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    title = o.optString("title"),
                    date = o.optString("date"),
                    time = o.optString("time"),
                    note = o.optString("note"),
                    durationMinutes = o.optInt("durationMinutes", 0),
                    alarmType = o.optString("alarmType", "none"),
                    preAlertMinutes = o.optInt("preAlertMinutes", 0)
                )
            }.sortedWith(compareBy({ it.date }, { it.time }))
            // compareBy lajittelee usean avaimen mukaan: ensin päivä, sen
            // sisällä aika. "it" on implisiittinen lambda-parametri = yksi
            // Event. ISO-muodoissa (yyyy-MM-dd) merkkijonolajittelu vastaa
            // aikajärjestystä, joten numeerista muunnosta ei tarvita.
            val noteArr = root.optJSONArray("notes") ?: JSONArray()
            val parsedNotes = mutableListOf<Note>()
            val legacyItems = mutableListOf<NoteItem>()
            for (i in 0 until noteArr.length()) {
                val o = noteArr.getJSONObject(i)
                val kind = o.optString("kind", "")
                if (kind.isEmpty()) {
                    // Vanha litteä muoto: yksittäinen listamerkinta.
                    legacyItems.add(
                        NoteItem(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            text = o.optString("text"),
                            done = o.optBoolean("done")
                        )
                    )
                } else {
                    val itemsArr = o.optJSONArray("items") ?: JSONArray()
                    val items = (0 until itemsArr.length()).map { j ->
                        val it = itemsArr.getJSONObject(j)
                        NoteItem(
                            id = it.optString("id", UUID.randomUUID().toString()),
                            text = it.optString("text"),
                            done = it.optBoolean("done")
                        )
                    }
                    parsedNotes.add(
                        Note(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            title = o.optString("title"),
                            kind = kind,
                            content = o.optString("content"),
                            items = items,
                            createdAt = o.optLong("createdAt", 0)
                        )
                    )
                }
            }
            _notes.value = when {
                parsedNotes.isNotEmpty() -> parsedNotes
                legacyItems.isNotEmpty() -> listOf(
                    Note(
                        id = UUID.randomUUID().toString(),
                        title = "Kauppalista",
                        kind = Note.KIND_LIST,
                        items = legacyItems
                    )
                )
                else -> emptyList()
            }
        }
    }

    /**
     * Serialisoi koko tilan JSON-tiedostoon. Kutsutaan aina jokaisen
     * muutoksen jälkeen — tiedosto pidetään ajantasaisena.
     *
     * Kotlin-vinkki: "JSONObject().apply { ... }" asettaa objektin ja
     * palauttaa OMAN itsensä, joten put-kutsut voidaan ketjuttaa.
     */
    private fun save() {
        runCatching {
            val root = JSONObject()
            val evArr = JSONArray()
            _events.value.forEach { e ->
                evArr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("title", e.title)
                        put("date", e.date)
                        put("time", e.time)
                        put("note", e.note)
                        if (e.durationMinutes > 0) put("durationMinutes", e.durationMinutes)
                        if (e.alarmType != "none") put("alarmType", e.alarmType)
                        if (e.preAlertMinutes > 0) put("preAlertMinutes", e.preAlertMinutes)
                    }
                )
            }
            val noteArr = JSONArray()
            _notes.value.forEach { n ->
                val itemsArr = JSONArray()
                n.items.forEach { item ->
                    itemsArr.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("text", item.text)
                            put("done", item.done)
                        }
                    )
                }
                noteArr.put(
                    JSONObject().apply {
                        put("id", n.id)
                        put("title", n.title)
                        put("kind", n.kind)
                        put("content", n.content)
                        put("items", itemsArr)
                        if (n.createdAt > 0) put("createdAt", n.createdAt)
                    }
                )
            }
            root.put("events", evArr)
            root.put("notes", noteArr)
            file.writeText(root.toString(2))
        }
    }

    // ---- Kalenteri ----

    /**
     * Lisää uuden kalenterimerkinnän. Toimintajärjestys on tarkoituksenmukainen:
     * 1) päivitä muistissa oleva lista -> StateFlow -> UI päivittyy
     * 2) tallenna levylle
     * 3) ajasta hälytys ja (tarvittaessa) esilmoitus
     */
    fun addEvent(
        title: String,
        date: String,
        time: String,
        note: String,
        durationMinutes: Int = 0,
        alarmType: String = AlarmReceiver.ALARM_NONE,
        preAlertMinutes: Int = 0
    ) {
        val newEvent = Event(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            date = date,
            time = time,
            note = note.trim(),
            durationMinutes = durationMinutes,
            alarmType = alarmType,
            preAlertMinutes = preAlertMinutes
        )
        // "+ newEvent" luo uuden listan (alkuperäinen ei muutu — immuuttisuus).
        // sortedWith pitää datan aikajanajärjestyksessä.
        _events.value = (_events.value + newEvent).sortedWith(compareBy({ it.date }, { it.time }))
        save()
        scheduleAlarm(newEvent)
        schedulePreAlert(newEvent)
    }

    /**
     * Päivittää olemassa olevan merkinnän ja ajastaa hälytyksen uudelleen.
     * Peruuta aina vanha hälytys ensin, jotta sama merkintä ei soidu kahdesti.
     */
    fun updateEvent(
        id: String,
        title: String,
        date: String,
        time: String,
        note: String,
        durationMinutes: Int,
        alarmType: String,
        preAlertMinutes: Int = 0
    ) {
        cancelAlarm(id)
        val updated = Event(
            id = id,
            title = title.trim(),
            date = date,
            time = time,
            note = note.trim(),
            durationMinutes = durationMinutes,
            alarmType = alarmType,
            preAlertMinutes = preAlertMinutes
        )
        // map { } + if = immuuttabeli "korvaa kohdassa" -muokkaus: käydään
        // lista läpi, matching-olio korvataan, lopputulos on uusi lista.
        // Alkuperäistä listaa ei muuteta lainkaan.
        _events.value = (_events.value.map { if (it.id == id) updated else it })
            .sortedWith(compareBy({ it.date }, { it.time }))
        save()
        scheduleAlarm(updated)
        schedulePreAlert(updated)
    }

    fun deleteEvent(id: String) {
        // filterNot = "pidä kaikki muut paitsi tämä" — sama immuuttisuusperiaate.
        cancelAlarm(id)
        _events.value = _events.value.filterNot { it.id == id }
        save()
    }

    // ---- Hälytykset ----

    /**
     * Ajastaa merkinnän hälytyksen AlarmManagerille, jos aika on tulevaisuudessa.
     *
     * PendingIntent on "valtuuskortti Androidille": se kertoo, mitä tapahtuu
     * myöhemmin (tässä: broadcast AlarmReceiverille). Tärkeä, koska
     * AlarmManager laukaisee hälytyksen vaikka sovellus olisi täysin kiinni —
     * prosessin ei tarvitse olla elossa ajastushetkellä.
     *
     * requestId (event.id.hashCode()) erottaa hälytykset toisistaan:
     * sama id -> olemassa oleva ajastus korvataan, eri id -> kaksi hälytystä.
     */
    private fun scheduleAlarm(event: Event) {
        if (event.alarmType == AlarmReceiver.ALARM_NONE) return
        val triggerAt = eventMillis(event) ?: return
        if (triggerAt <= System.currentTimeMillis()) return
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = alarmPendingIntent(event)
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                // Järjestelmätason herätyskello: luotettavin tapa OxygenOS:lla.
                // Sovellusta ei pysäyteta taustalla edes näytön ollessa suljettuna,
                // ja statusbariin tulee herätyskello-ikoni.
                am.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAt, alarmShowIntent(event)),
                    pi
                )
            } else {
                // Tarkkoja hälytyksiä ei sallita -> epätarkka hälytys, joka toimii myös virransäästössä.
                am.setAndAllowWhileIdle(0, triggerAt, pi)
            }
        }
    }

    /** Ajastaa uudelleen kaikki tulevat hälytykset, esim. laitteen käynnistyessä. */
    fun rescheduleAllAlarms() {
        _events.value.forEach {
            scheduleAlarm(it)
            schedulePreAlert(it)
        }
    }

    /**
     * Peruuttaa merkinnän hälytyksen ja esilmoituksen.
     * Tärkeä: PendingIntent haetaan täsmälleen samoilla parametreilla
     * (sama requestId + sama intent + samat flagit), jotta AlarmManager
     * tunnistaa alkuperäisen ajastuksen ja poistaa sen.
     */
    private fun cancelAlarm(eventId: String) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val alarmPi = PendingIntent.getBroadcast(
                context,
                eventId.hashCode(),
                Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_ALARM_FIRED),
                flags
            )
            am.cancel(alarmPi)
            val prePi = PendingIntent.getBroadcast(
                context,
                eventId.hashCode() + 13,
                Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_PRE_ALERT_FIRED),
                flags
            )
            am.cancel(prePi)
        }
    }

    /**
     * Ajastaa hiljaisen varoitusnotifikaation [preAlertMinutes] minuuttia
     * ennen merkintaa. Epä-tarkka, Doze-yhteensopiva ajastus — ei herätyskello-
     * hälytystä, ei ääntä eikä värinää, vain notifikaatio.
     */
    private fun schedulePreAlert(event: Event) {
        if (event.preAlertMinutes <= 0) return
        val triggerAt = eventMillis(event)?.minus(event.preAlertMinutes * 60_000L) ?: return
        if (triggerAt <= System.currentTimeMillis()) return
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.setAndAllowWhileIdle(0, triggerAt, preAlertPendingIntent(event))
        }
    }

    private fun preAlertPendingIntent(event: Event): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_PRE_ALERT_FIRED
            putExtra(AlarmReceiver.EXTRA_EVENT_ID, event.id)
            putExtra(AlarmReceiver.EXTRA_TITLE, event.title)
            putExtra(AlarmReceiver.EXTRA_DATE, event.date)
            putExtra(AlarmReceiver.EXTRA_TIME, event.time)
            putExtra(AlarmReceiver.EXTRA_PRE_ALERT_MINUTES, event.preAlertMinutes)
        }
        return PendingIntent.getBroadcast(
            context,
            event.id.hashCode() + 13,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun alarmPendingIntent(event: Event): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_ALARM_FIRED
            putExtra(AlarmReceiver.EXTRA_EVENT_ID, event.id)
            putExtra(AlarmReceiver.EXTRA_ALARM_TYPE, event.alarmType)
            putExtra(AlarmReceiver.EXTRA_TITLE, event.title)
            putExtra(AlarmReceiver.EXTRA_DATE, event.date)
            putExtra(AlarmReceiver.EXTRA_TIME, event.time)
        }
        return PendingIntent.getBroadcast(
            context,
            event.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Statusbarin herätyskelloikon napautus avaa hälytysnäkymän. */
    private fun alarmShowIntent(event: Event): PendingIntent {
        val dateTime = listOfNotNull(event.date, event.time).joinToString(" ")
        val intent = Intent(context, AlarmActivity::class.java).apply {
            putExtra(AlarmReceiver.EXTRA_ALARM_TYPE, event.alarmType)
            putExtra(AlarmReceiver.EXTRA_TITLE, event.title)
            putExtra(AlarmReceiver.EXTRA_DATE_TIME, dateTime)
        }
        return PendingIntent.getActivity(
            context,
            event.id.hashCode() + 7,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Merkinnän päivä + aika -> epoch-millis (millisekuntteja vuodesta 1970),
     * tai null jos muoto on virheellinen.
     *
     * runCatching { ... }.getOrNull() muuntaa "saattaa heittää" -funktion
     * "null on mahdollinen tulos" -funktioksi: jos jotain menee vikaan
     * (esim. muunnos heittää), tulos on null sen sijaan, että sovellus kaatuisi.
     *
     * Huomaa non-local return: "return null" runCatchingin sisällä palauttaa
     * KOKO eventMillis-funktion, ei vain lambdaa.
     *
     * Kalenterin kuukaudet ovat 0-indeksoituja (tammikuu = 0), joten
     * kuukautta pienennetään yhdellä.
     */
    private fun eventMillis(event: Event): Long? = runCatching {
        val d = event.date.split("-")
        val t = event.time.split(":")
        if (d.size != 3 || t.size != 2) return null
        val c = Calendar.getInstance()
        c.set(d[0].toInt(), d[1].toInt() - 1, d[2].toInt(), t[0].toInt(), t[1].toInt(), 0)
        c.set(Calendar.MILLISECOND, 0)
        c.timeInMillis
    }.getOrNull()

    // ---- Muistiinpanot ----

    /**
     * Luo uuden muistiinpanon: lista (itemit) tai vapaamuotoinen teksti.
     *
     * Kotlin-vinkki: "title.trim().ifEmpty { ... }" — ifEmpty on Stringin
     * laajennusfunktio (extension function): jos merkkijono on tyhjä,
     * palautetaan lambda-tulos; muuten alkujaan annettu merkkijono.
     * trim() poistaa turhat välilyönnot alusta ja loppupäästä.
     */
    fun addNote(title: String, kind: String) {
        val t = title.trim().ifEmpty {
            if (kind == Note.KIND_TEXT) "Muistiinpano" else "Kauppalista"
        }
        _notes.value = _notes.value + Note(
            id = UUID.randomUUID().toString(),
            title = t,
            kind = kind,
            createdAt = System.currentTimeMillis()
        )
        save()
    }

    fun renameNote(id: String, title: String) {
        _notes.value = _notes.value.map { if (it.id == id) it.copy(title = title.trim()) else it }
        save()
    }

    /** Päivittää tekstimuistiinpanon sisällön. */
    fun updateNoteText(id: String, text: String) {
        _notes.value = _notes.value.map { if (it.id == id) it.copy(content = text.trim()) else it }
        save()
    }

    // Itemitoiminnot noudattavat samaa immuuttabelia muokkauskaavaa:
    // 1) map { } käy kaikki muistiinpanot läpi ja rakentaa uuden listan
    // 2) copy() luo muutetun muistiinpanon, loput säilyvät ennallaan
    // 3) save() kirjoittaa kaiken levylle
    // Alkuperäistä Note-listaa ei muuteta ollenkaan.
    fun addItem(noteId: String, text: String) {
        // isBlank() = onko merkkijono tyhjä vai vain tyhjä/valkilyöntimerkkejä
        if (text.isBlank()) return
        _notes.value = _notes.value.map { n ->
            if (n.id == noteId) n.copy(items = n.items + NoteItem(UUID.randomUUID().toString(), text.trim()))
            else n
        }
        save()
    }

    fun updateItem(noteId: String, itemId: String, text: String) {
        if (text.isBlank()) return
        _notes.value = _notes.value.map { n ->
            if (n.id == noteId) n.copy(
                items = n.items.map { if (it.id == itemId) it.copy(text = text.trim()) else it }
            )
            else n
        }
        save()
    }

    fun toggleItem(noteId: String, itemId: String) {
        _notes.value = _notes.value.map { n ->
            if (n.id == noteId) n.copy(
                items = n.items.map { if (it.id == itemId) it.copy(done = !it.done) else it }
            )
            else n
        }
        save()
    }

    fun deleteItem(noteId: String, itemId: String) {
        _notes.value = _notes.value.map { n ->
            if (n.id == noteId) n.copy(items = n.items.filterNot { it.id == itemId })
            else n
        }
        save()
    }

    fun deleteNote(id: String) {
        _notes.value = _notes.value.filterNot { it.id == id }
        save()
    }

    // Samat muotoilufunktiot käytetään sekä UI:ssa että hälytyskoodeissa,
    // joten ne ovat täällä (ei toistoa).
    companion object {
        /** Muotoilee päivämäärän suomeksi, esim. "Perjantai 12.12.2026".
         *
         *  Kotlin-vinkki: SimpleDateFormatin "EEEE" = viikonpäivän nimi,
         *  "d.M.yyyy" = päivä.kuukausi.vuosi. replaceFirstChar { } muuntaa
         *  vain ensimmäisen kirjaimen (suomalainen iso alkukirjasääntö).
         */
        fun formatDateFi(dateIso: String): String {
            return runCatching {
                val parts = dateIso.split("-")
                if (parts.size != 3) return dateIso
                val cal = Calendar.getInstance()
                cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
                val sdf = java.text.SimpleDateFormat("EEEE d.M.yyyy", java.util.Locale.forLanguageTag("fi-FI"))
                sdf.format(cal.time).replaceFirstChar { it.uppercase() }
            }.getOrDefault(dateIso)
        }

        /** Muotoilee aikaleiman suomeksi: "11.12.2026 klo 14:30". */
        fun formatDateTimeFi(millis: Long): String {
            val sdf = java.text.SimpleDateFormat("d.M.yyyy 'klo' HH:mm", java.util.Locale.forLanguageTag("fi-FI"))
            return sdf.format(java.util.Date(millis))
        }

        /** Muotoilee keston suomeksi: 90 -> "1 t 30 min", 45 -> "45 min". */
        fun formatDurationFi(minutes: Int): String {
            val h = minutes / 60
            val m = minutes % 60
            return when {
                h > 0 && m > 0 -> "$h t $m min"
                h > 0 -> "$h t"
                else -> "$m min"
            }
        }

        /** Laskee merkinnän päättymisajan, esim. "09:00" + 90 min -> "10:30". */
        fun endTimeFrom(time: String, durationMinutes: Int): String? {
            return runCatching {
                val parts = time.split(":")
                if (parts.size != 2) return null
                val cal = Calendar.getInstance()
                cal.set(Calendar.HOUR_OF_DAY, parts[0].toInt())
                cal.set(Calendar.MINUTE, parts[1].toInt())
                cal.set(Calendar.SECOND, 0)
                cal.add(Calendar.MINUTE, durationMinutes)
                String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
            }.getOrNull()
        }
    }
}
