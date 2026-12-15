package com.example.assistentti

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.assistentti.data.AssistantRepository
import com.example.assistentti.data.Event
import com.example.assistentti.data.Note
import kotlinx.coroutines.flow.StateFlow

/**
 * MVVM-arkkitehtuurin "välitila" (ViewModel). Näkymät (Composable) eivät
 * lue tai kirjoita dataa suoraan, vaan kysyvät kaiken täältä; ViewModel
 * puolestaan delegoi pyynnöt AssistantRepositorylle. Näin UI ei tarvitse
 * tietää mitään tallennuksesta tai hälytysajastuksesta.
 *
 * AndroidViewModel-referenssiin upotettu Application-context elää koko
 * sovelluksen ajan, joten se on turvallinen anchor repositoriolle.
 */
class AssistantViewModel(app: Application) : AndroidViewModel(app) {

    // Repositorio on ainoa datalähde. "private" = näkyy vain tässä luokassa,
    // "val" = viitetta ei voi vaihtaa (itse objekti silti voi muuttua).
    private val repo = AssistantRepository(app)

    // StateFlow = "havaittava" arvo: kun repo päivittää datan, UI päivittyy
    // automaattisesti (collectAsStateWithLifecycle lukee sen). Tässä
    // näytetään ulospäin vain vain luku -näkymä (StateFlow), jotta kukaan
    // ei voi asettaa listaa väärässä kohtaa ohittaen tallennuksen.
    val events: StateFlow<List<Event>> = repo.events
    val notes: StateFlow<List<Note>> = repo.notes

    fun addEvent(
        title: String,
        date: String,
        time: String,
        note: String,
        durationMinutes: Int = 0,
        alarmType: String = "none",
        preAlertMinutes: Int = 0
    ) = repo.addEvent(title, date, time, note, durationMinutes, alarmType, preAlertMinutes)

    fun updateEvent(
        id: String,
        title: String,
        date: String,
        time: String,
        note: String,
        durationMinutes: Int,
        alarmType: String,
        preAlertMinutes: Int = 0
    ) = repo.updateEvent(id, title, date, time, note, durationMinutes, alarmType, preAlertMinutes)

    fun deleteEvent(id: String) = repo.deleteEvent(id)

    fun addNote(title: String, kind: String) = repo.addNote(title, kind)

    fun renameNote(id: String, title: String) = repo.renameNote(id, title)

    fun updateNoteText(id: String, text: String) = repo.updateNoteText(id, text)

    fun addItem(noteId: String, text: String) = repo.addItem(noteId, text)

    fun updateItem(noteId: String, itemId: String, text: String) = repo.updateItem(noteId, itemId, text)

    fun toggleItem(noteId: String, itemId: String) = repo.toggleItem(noteId, itemId)

    fun deleteItem(noteId: String, itemId: String) = repo.deleteItem(noteId, itemId)

    // Kaikki yllä olevat funktiot ovat ohuita välittäjiä ("expression body"
    // = suora palautus ilman return-komentoa). Plussaksi: AssistantApp.kt
    // voi kutsua niitä myös metodiviitteinä, esim. viewModel::toggleItem.
    fun deleteNote(id: String) = repo.deleteNote(id)
}
