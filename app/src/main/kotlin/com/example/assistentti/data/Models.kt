package com.example.assistentti.data

/**
 * Kalenterimerkintä. Päivämäärä muodossa "yyyy-MM-dd", aika muodossa "HH:mm".
 * durationMinutes: kesto minuutteina; 0 = kestoa ei asetettu.
 * alarmType: hälytyksen tyyppi "none" (ei hälytystä), "vibrate" (värinä) tai "sound" (ääni).
 *
 * Kotlin-vinkki: "data class" on dataluokka, jolle kielgeneraattori tekee
 * ilmaiseksi equals()/hashCode() (vertailu sisällön mukaan, ei viitteen mukaan),
 * toString(), copy()-funktion ja destrukturoinnin.
 *
 * Koska ominaisuudet ovat "val" (lukittavia), muutos tehdään copy()-kopion kautta:
 *   val uusi = event.copy(title = "uusi otsikko")
 * Muita kenttiä ei tarvitse mainita — ne kopioidaan sellaisenaan.
 * Oletusarvot (esim. note = "", durationMinutes = 0) tarkoittavat, että
 * soitto voi jättää ne pois.
 */
data class Event(
    val id: String,
    val title: String,
    val date: String,
    val time: String,
    val note: String = "",
    val durationMinutes: Int = 0,
    val alarmType: String = "none",
    /** Minuutteja ennen merkintaa naytettava hiljainen varoitusnotifikaatio; 0 = ei varoitusta. */
    val preAlertMinutes: Int = 0
)

/** Yksittäinen listamuistiinpanon itemi (esim. kauppalistaerä). */
data class NoteItem(
    val id: String,
    val text: String,
    val done: Boolean = false
)

/**
 * Muistiinpano-objekti: joko listamuistiinpano (items, kauppalista tms.)
 * tai vapaamuotoinen tekstimuistiinpano (content).
 */
data class Note(
    val id: String,
    val title: String,
    val kind: String = KIND_LIST,
    val content: String = "",
    val items: List<NoteItem> = emptyList(),
    val createdAt: Long = 0
) {
    /**
     * Kotlin-vinkki: "companion object" on luokan staattinen tila.
     * Vakiot näkyvät luokasta Note.KIND_LIST-kaavalla, vaikka luokasta
     * ei olisi luotu instanssia. "const val" = käännösvaiheessa korvattava
     * vakio (nopeampi käyttö kuin tavallinen "val").
     */
    companion object {
        const val KIND_LIST = "list"
        const val KIND_TEXT = "text"
    }
}
