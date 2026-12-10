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
 */
class AssistantRepository(appContext: Context) {

    private val context = appContext
    private val file = File(context.filesDir, "assistentti_data.json")

    private val _events = MutableStateFlow<List<Event>>(emptyList())
    val events: StateFlow<List<Event>> = _events

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes

    init {
        load()
    }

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
                    alarmType = o.optString("alarmType", "none")
                )
            }.sortedWith(compareBy({ it.date }, { it.time }))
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

    fun addEvent(
        title: String,
        date: String,
        time: String,
        note: String,
        durationMinutes: Int = 0,
        alarmType: String = AlarmReceiver.ALARM_NONE
    ) {
        val newEvent = Event(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            date = date,
            time = time,
            note = note.trim(),
            durationMinutes = durationMinutes,
            alarmType = alarmType
        )
        _events.value = (_events.value + newEvent).sortedWith(compareBy({ it.date }, { it.time }))
        save()
        scheduleAlarm(newEvent)
    }

    /** Päivittää olemassa olevan merkinnän ja ajastaa hälytyksen uudelleen. */
    fun updateEvent(
        id: String,
        title: String,
        date: String,
        time: String,
        note: String,
        durationMinutes: Int,
        alarmType: String
    ) {
        cancelAlarm(id)
        val updated = Event(
            id = id,
            title = title.trim(),
            date = date,
            time = time,
            note = note.trim(),
            durationMinutes = durationMinutes,
            alarmType = alarmType
        )
        _events.value = (_events.value.map { if (it.id == id) updated else it })
            .sortedWith(compareBy({ it.date }, { it.time }))
        save()
        scheduleAlarm(updated)
    }

    fun deleteEvent(id: String) {
        cancelAlarm(id)
        _events.value = _events.value.filterNot { it.id == id }
        save()
    }

    // ---- Hälytykset ----

    /** Ajastaa merkinnän hälytyksen AlarmManagerille, jos aika on tulevaisuudessa. */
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
                // Tarkkoja hälytyksiä ei sallita -> epä tarkka hälytys, joka toimii myös virransäästössä.
                am.setAndAllowWhileIdle(0, triggerAt, pi)
            }
        }
    }

    /** Ajastaa uudelleen kaikki tulevat hälytykset, esim. laitteen käynnistyessä. */
    fun rescheduleAllAlarms() {
        _events.value.forEach { scheduleAlarm(it) }
    }

    private fun cancelAlarm(eventId: String) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, AlarmReceiver::class.java)
                .setAction(AlarmReceiver.ACTION_ALARM_FIRED)
            val pi = PendingIntent.getBroadcast(
                context,
                eventId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pi)
        }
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

    /** Merkinnän päivä + aika -> epoch-millis, tai null jos muoto on virheellinen. */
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

    /** Luo uuden muistiinpanon: lista (itemit) tai vapaamuotoinen teksti. */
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

    /** Paivittaa tekstimuistiinpanon sisallon. */
    fun updateNoteText(id: String, text: String) {
        _notes.value = _notes.value.map { if (it.id == id) it.copy(content = text.trim()) else it }
        save()
    }

    fun addItem(noteId: String, text: String) {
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

    companion object {
        /** Muotoilee päivämäärän suomeksi, esim. "Perjantai 12.12.2026". */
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
