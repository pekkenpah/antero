package com.example.assistentti

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.assistentti.data.AssistantRepository
import com.example.assistentti.data.Event
import com.example.assistentti.data.Note
import kotlinx.coroutines.flow.StateFlow

class AssistantViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = AssistantRepository(app)

    val events: StateFlow<List<Event>> = repo.events
    val notes: StateFlow<List<Note>> = repo.notes

    fun addEvent(
        title: String,
        date: String,
        time: String,
        note: String,
        durationMinutes: Int = 0,
        alarmType: String = "none"
    ) = repo.addEvent(title, date, time, note, durationMinutes, alarmType)

    fun updateEvent(
        id: String,
        title: String,
        date: String,
        time: String,
        note: String,
        durationMinutes: Int,
        alarmType: String
    ) = repo.updateEvent(id, title, date, time, note, durationMinutes, alarmType)

    fun deleteEvent(id: String) = repo.deleteEvent(id)

    fun addNote(title: String, kind: String) = repo.addNote(title, kind)

    fun renameNote(id: String, title: String) = repo.renameNote(id, title)

    fun updateNoteText(id: String, text: String) = repo.updateNoteText(id, text)

    fun addItem(noteId: String, text: String) = repo.addItem(noteId, text)

    fun updateItem(noteId: String, itemId: String, text: String) = repo.updateItem(noteId, itemId, text)

    fun toggleItem(noteId: String, itemId: String) = repo.toggleItem(noteId, itemId)

    fun deleteItem(noteId: String, itemId: String) = repo.deleteItem(noteId, itemId)

    fun deleteNote(id: String) = repo.deleteNote(id)
}
