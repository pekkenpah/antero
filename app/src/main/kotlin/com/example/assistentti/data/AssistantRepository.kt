package com.example.assistentti.data

import android.content.Context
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
class AssistantRepository(context: Context) {

    private val file = File(context.filesDir, "assistentti_data.json")

    private val _events = MutableStateFlow<List<Event>>(emptyList())
    val events: StateFlow<List<Event>> = _events

    private val _notes = MutableStateFlow<List<NoteItem>>(emptyList())
    val notes: StateFlow<List<NoteItem>> = _notes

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
                    durationMinutes = o.optInt("durationMinutes", 0)
                )
            }.sortedWith(compareBy({ it.date }, { it.time }))
            val noteArr = root.optJSONArray("notes") ?: JSONArray()
            _notes.value = (0 until noteArr.length()).map { i ->
                val o = noteArr.getJSONObject(i)
                NoteItem(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    text = o.getString("text"),
                    done = o.optBoolean("done")
                )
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
                    }
                )
            }
            val noteArr = JSONArray()
            _notes.value.forEach { n ->
                noteArr.put(
                    JSONObject().apply {
                        put("id", n.id)
                        put("text", n.text)
                        put("done", n.done)
                    }
                )
            }
            root.put("events", evArr)
            root.put("notes", noteArr)
            file.writeText(root.toString(2))
        }
    }

    // ---- Kalenteri ----

    fun addEvent(title: String, date: String, time: String, note: String, durationMinutes: Int = 0) {
        val newEvent = Event(UUID.randomUUID().toString(), title.trim(), date, time, note.trim(), durationMinutes)
        _events.value = (_events.value + newEvent).sortedWith(compareBy({ it.date }, { it.time }))
        save()
    }

    fun deleteEvent(id: String) {
        _events.value = _events.value.filterNot { it.id == id }
        save()
    }

    // ---- Muistiinpanot ----

    fun addNote(text: String) {
        if (text.isBlank()) return
        _notes.value = _notes.value + NoteItem(UUID.randomUUID().toString(), text.trim())
        save()
    }

    fun toggleNote(id: String) {
        _notes.value = _notes.value.map { if (it.id == id) it.copy(done = !it.done) else it }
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
