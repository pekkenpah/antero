package com.example.assistentti.data

/**
 * Kalenterimerkintä. Päivämäärä muodossa "yyyy-MM-dd", aika muodossa "HH:mm".
 * durationMinutes: kesto minuutteina; 0 = kestoa ei asetettu.
 * alarmType: hälytyksen tyyppi "none" (ei hälytystä), "vibrate" (värinä) tai "sound" (ääni).
 */
data class Event(
    val id: String,
    val title: String,
    val date: String,
    val time: String,
    val note: String = "",
    val durationMinutes: Int = 0,
    val alarmType: String = "none"
)

/** Yksinkertainen muistiinpano / kauppalistaerä. */
data class NoteItem(
    val id: String,
    val text: String,
    val done: Boolean = false
)
