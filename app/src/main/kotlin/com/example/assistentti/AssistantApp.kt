package com.example.assistentti

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.assistentti.ui.AddEventDialog
import com.example.assistentti.ui.AddNoteDialog
import com.example.assistentti.ui.CalendarContent
import com.example.assistentti.ui.NotesContent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantApp(viewModel: AssistantViewModel = viewModel()) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showEventDialog by rememberSaveable { mutableStateOf(false) }
    var showNoteDialog by rememberSaveable { mutableStateOf(false) }

    val events by viewModel.events.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(if (selectedTab == 0) "Kalenteri" else "Muistiinpanot") })
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { if (selectedTab == 0) showEventDialog = true else showNoteDialog = true }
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
                onDelete = viewModel::deleteEvent,
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            NotesContent(
                notes = notes,
                onToggle = viewModel::toggleNote,
                onDelete = viewModel::deleteNote,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }

    if (showEventDialog) {
        AddEventDialog(
            onDismiss = { showEventDialog = false },
            onConfirm = { title, date, time, note, durationMinutes ->
                viewModel.addEvent(title, date, time, note, durationMinutes)
                showEventDialog = false
            }
        )
    }

    if (showNoteDialog) {
        AddNoteDialog(
            onDismiss = { showNoteDialog = false },
            onConfirm = { text ->
                viewModel.addNote(text)
                showNoteDialog = false
            }
        )
    }
}
