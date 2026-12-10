package com.example.assistentti

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.assistentti.data.AssistantRepository
import com.example.assistentti.data.Event
import com.example.assistentti.data.NoteItem
import kotlinx.coroutines.flow.StateFlow

class AssistantViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = AssistantRepository(app)

    val events: StateFlow<List<Event>> = repo.events
    val notes: StateFlow<List<NoteItem>> = repo.notes

    fun addEvent(
        title: String,
        date: String,
        time: String,
        note: String,
        durationMinutes: Int = 0,
        alarmType: String = "none"
    ) = repo.addEvent(title, date, time, note, durationMinutes, alarmType)

    fun deleteEvent(id: String) = repo.deleteEvent(id)

    fun addNote(text: String) = repo.addNote(text)

    fun toggleNote(id: String) = repo.toggleNote(id)

    fun deleteNote(id: String) = repo.deleteNote(id)
}
