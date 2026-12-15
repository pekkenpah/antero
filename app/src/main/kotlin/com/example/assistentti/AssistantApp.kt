package com.example.assistentti

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.assistentti.data.AssistantRepository
import com.example.assistentti.data.Event
import com.example.assistentti.data.Note
import com.example.assistentti.data.NoteItem
import com.example.assistentti.ui.AddEventDialog
import com.example.assistentti.ui.NewNoteDialog
import com.example.assistentti.ui.SimpleTextDialog
import com.example.assistentti.ui.CalendarContent
import com.example.assistentti.ui.NotesContent
import java.util.Calendar

/**
 * Sovelluksen juurinäkymä (root composable): alalaidan navigaatio,
 * välilehtisisällöt ja kaikki dialogit.
 *
 * Kotlin/Compose-vinkit:
 * - @Composable-funktiot eivät ole tavallisia funktioita, vaan
 *   rakennuspalikoita. Compose ajaa ne uudelleen, kun niissä luettu
 *   "state" muuttuu, ja päivittää vain muuttuneen osan näyttöstä.
 * - rememberSaveable { mutableStateOf(...) } = tila, joka säilyy myös
 *   Activityn tuhoamisen jälkeen (esim. ruudun pyöräytys).
 *   "by" + getValue/setValue tekee tilasta delegoidun ominaisuuden:
 *   luemme ja kirjoitamme sitä kuin tavallista muuttujaa, mutta Compose
 *   havaitsee muutokset automaattisesti.
 * - Suunta "ylösalasin": tila jaetaan lapsinäkymille parametreina ja
 *   takaisinpäin kuljetaan lambdoilla, esim.
 *   onDelete = { ev -> pendingDeleteEvent = ev }.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantApp(viewModel: AssistantViewModel = viewModel()) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showEventDialog by rememberSaveable { mutableStateOf(false) }
    // Muokattava merkintä (null = uusi merkintä)
    var editingEvent by remember { mutableStateOf<Event?>(null) }
    // Odottavat poistot -> "Poistetaanko?"-vahvistusdialogi
    var pendingDeleteEvent by remember { mutableStateOf<Event?>(null) }
    var pendingDeleteNoteId by remember { mutableStateOf<String?>(null) }
    var showNewNoteDialog by rememberSaveable { mutableStateOf(false) }
    var renamingNote by remember { mutableStateOf<Note?>(null) }
    var editingTextNote by remember { mutableStateOf<Note?>(null) }
    var addItemNote by remember { mutableStateOf<Note?>(null) }
    var editingItem by remember { mutableStateOf<Pair<Note, NoteItem>?>(null) }

    // Kalenterin valittu päivä (oletuksena tänään). Toimii myös
    // uuden merkinnän dialogin oletuspäivämääränä.
    val today = remember { Calendar.getInstance() }
    var selYear by rememberSaveable { mutableIntStateOf(today.get(Calendar.YEAR)) }
    var selMonth by rememberSaveable { mutableIntStateOf(today.get(Calendar.MONTH)) }
    var selDay by rememberSaveable { mutableIntStateOf(today.get(Calendar.DAY_OF_MONTH)) }

    // collectAsStateWithLifecycle lukee ViewModelin StateFlowt Compose-staaksi:
    // kun data muuttuu, tämä funktio ajetaan uudelleen ja näkymä päivittyy.
    // "withLifecycle" pysäyttää kuuntelun, kun sovellus on taustalla.
    val events by viewModel.events.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(if (selectedTab == 0) "Kalenteri" else "Muistiinpanot") })
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { if (selectedTab == 0) showEventDialog = true else showNewNoteDialog = true }
            ) {
                Text("+", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Text("\uD83D\uDCC5", fontSize = 20.sp) },
                    label = { Text("Kalenteri") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Text("\uD83D\uDCDD", fontSize = 20.sp) },
                    label = { Text("Muistiinpanot") }
                )
            }
        }
    ) { innerPadding ->
        if (selectedTab == 0) {
            CalendarContent(
                events = events,
                selectedYear = selYear,
                selectedMonth = selMonth,
                selectedDay = selDay,
                onDaySelected = { y, m, d ->
                    selYear = y
                    selMonth = m
                    selDay = d
                },
                onEdit = { ev ->
                    editingEvent = ev
                    showEventDialog = true
                },
                onDelete = { ev -> pendingDeleteEvent = ev },
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            NotesContent(
                notes = notes,
                onRenameNote = { note -> renamingNote = note },
                onEditText = { note -> editingTextNote = note },
                onDeleteNote = { id -> pendingDeleteNoteId = id },
                onAddItem = { note -> addItemNote = note },
                onEditItem = { note, item -> editingItem = note to item },
                onToggleItem = viewModel::toggleItem,
                onDeleteItem = viewModel::deleteItem,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }

    if (showEventDialog) {
        AddEventDialog(
            defaultYear = selYear,
            defaultMonth = selMonth,
            defaultDay = selDay,
            existing = editingEvent,
            onDismiss = {
                showEventDialog = false
                editingEvent = null
            },
            onConfirm = { title, date, time, note, durationMinutes, alarmType, preAlertMinutes ->
                val editing = editingEvent
                if (editing != null) {
                    viewModel.updateEvent(editing.id, title, date, time, note, durationMinutes, alarmType, preAlertMinutes)
                } else {
                    viewModel.addEvent(title, date, time, note, durationMinutes, alarmType, preAlertMinutes)
                }
                editingEvent = null
                showEventDialog = false
            }
        )
    }

    if (pendingDeleteEvent != null) {
        val ev = pendingDeleteEvent!!
        AlertDialog(
            onDismissRequest = { pendingDeleteEvent = null },
            title = { Text("Poista merkintä?") },
            text = {
                Text(
                    "Poistetaanko \"${ev.title}\" (${AssistantRepository.formatDateFi(ev.date)} " +
                        "klo ${ev.time})? Toimintoa ei voi perua."
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteEvent(ev.id)
                    pendingDeleteEvent = null
                }) { Text("Poista") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEvent = null }) { Text("Peruuta") }
            }
        )
    }

    if (pendingDeleteNoteId != null) {
        val noteId = pendingDeleteNoteId!!
        val noteTitle = notes.find { it.id == noteId }?.title ?: "muistiinpano"
        AlertDialog(
            onDismissRequest = { pendingDeleteNoteId = null },
            title = { Text("Poista muistiinpano?") },
            text = { Text("Poistetaanko \"$noteTitle\"? Toimintoa ei voi perua.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteNote(noteId)
                    pendingDeleteNoteId = null
                }) { Text("Poista") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNoteId = null }) { Text("Peruuta") }
            }
        )
    }

    if (showNewNoteDialog) {
        NewNoteDialog(
            onDismiss = { showNewNoteDialog = false },
            onConfirm = { title, kind ->
                viewModel.addNote(title, kind)
                showNewNoteDialog = false
            }
        )
    }

    if (renamingNote != null) {
        val note = renamingNote!!
        SimpleTextDialog(
            dialogTitle = "Muokkaa nimeä",
            label = "Nimi",
            initial = note.title,
            onDismiss = { renamingNote = null },
            onConfirm = { text ->
                viewModel.renameNote(note.id, text)
                renamingNote = null
            }
        )
    }

    if (editingTextNote != null) {
        val note = editingTextNote!!
        SimpleTextDialog(
            dialogTitle = "Muokkaa muistiinpanoa",
            label = "Muistiinpanon sisältö",
            initial = note.content,
            minLines = 5,
            onDismiss = { editingTextNote = null },
            onConfirm = { text ->
                viewModel.updateNoteText(note.id, text)
                editingTextNote = null
            }
        )
    }

    if (addItemNote != null) {
        val note = addItemNote!!
        SimpleTextDialog(
            dialogTitle = "Lisää kohde",
            label = "Kohde, esim. maito, leipä...",
            initial = "",
            confirmLabel = "Lisää",
            onDismiss = { addItemNote = null },
            onConfirm = { text ->
                viewModel.addItem(note.id, text)
                addItemNote = null
            }
        )
    }

    if (editingItem != null) {
        val (note, item) = editingItem!!
        SimpleTextDialog(
            dialogTitle = "Muokkaa kohdetta",
            label = "Kohde",
            initial = item.text,
            onDismiss = { editingItem = null },
            onConfirm = { text ->
                viewModel.updateItem(note.id, item.id, text)
                editingItem = null
            }
        )
    }
}
