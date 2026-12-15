package com.example.assistentti.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.FilterChip
import com.example.assistentti.data.Note
import com.example.assistentti.data.AssistantRepository
import com.example.assistentti.data.NoteItem

/**
 * Muistiinpanovälilehden sisältö: muistiinpanokortit listana.
 *
 * expandedId = auki olevan kortin id (null = kaikki kiinni).
 */
@Composable
fun NotesContent(
    notes: List<Note>,
    onRenameNote: (Note) -> Unit,
    onEditText: (Note) -> Unit,
    onDeleteNote: (String) -> Unit,
    onAddItem: (Note) -> Unit,
    onEditItem: (Note, NoteItem) -> Unit,
    onToggleItem: (String, String) -> Unit,
    onDeleteItem: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedId by remember { mutableStateOf<String?>(null) }

    // Tyhjä tila: neuvo käyttäjälle, miten muistiinpanoja luodaan.
    if (notes.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Ei muistiinpanoja.\n\nLuo + -painikkeella lista (esim. kauppalista)\ntai vapaamuotoinen tekstimuistiinpano.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(32.dp)
            )
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)
        ) {
            items(notes, key = { it.id }) { note ->
                NoteCard(
                    note = note,
                    expanded = expandedId == note.id,
                    onToggleExpanded = { expandedId = if (expandedId == note.id) null else note.id },
                    onRename = { onRenameNote(note) },
                    onEditText = { onEditText(note) },
                    onDelete = { onDeleteNote(note.id) },
                    onAddItem = { onAddItem(note) },
                    onEditItem = { item -> onEditItem(note, item) },
                    onToggleItem = { itemId -> onToggleItem(note.id, itemId) },
                    onDeleteItem = { itemId -> onDeleteItem(note.id, itemId) }
                )
                HorizontalDivider()
            }
        }
    }
}

/** Yksi muistiinpanokortti: otsikko + toiminnot, laajennettava sisalto. */
@Composable
fun NoteCard(
    note: Note,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onRename: () -> Unit,
    onEditText: () -> Unit,
    onDelete: () -> Unit,
    onAddItem: () -> Unit,
    onEditItem: (NoteItem) -> Unit,
    onToggleItem: (String) -> Unit,
    onDeleteItem: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpanded),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = note.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = noteSubtitle(note),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onRename) { Text("\u270F\uFE0F", fontSize = 16.sp) }
            TextButton(onClick = onDelete) { Text("\uD83D\uDDD1", fontSize = 16.sp) }
            Text(
                text = if (expanded) "\u25B2" else "\u25BC",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (expanded) {
            Spacer(Modifier.height(6.dp))
            if (note.kind == Note.KIND_LIST) {
                if (note.items.isEmpty()) {
                    Text(
                        text = "Lista on tyhjä. Lisää kohde alla olevalla painikkeella.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    note.items.forEach { item ->
                        NoteItemRow(
                            item = item,
                            onEdit = { onEditItem(item) },
                            onToggle = { onToggleItem(item.id) },
                            onDelete = { onDeleteItem(item.id) }
                        )
                    }
                }
                TextButton(onClick = onAddItem) {
                    Text("\uFF0B Lisää kohde", fontWeight = FontWeight.SemiBold)
                }
            } else {
                if (note.content.isBlank()) {
                    TextButton(onClick = onEditText) {
                        Text("\uFF0B Kirjoita muistiinpano", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Text(
                        text = note.content,
                        fontSize = 16.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onEditText)
                            .padding(bottom = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Kortin aliotsikkorivi: aikaleima + tilanne ("3/5 valmista" tai
 * ensimmäinen tyhjästä poikkeamaton tekstirivi katkaistuna).
 *
 * Kotlin-vinkki: lineSequence() + firstOrNull { } + ?.let { } on
 * idioomaattinen tapa "etsi ensimmäinen sopiva rivi tai luovu":
 * - lineSequence() = laiska jono riveittäin (ei kopiota koko tekstistä)
 * - firstOrNull palauttaa ensimmäisen oman tai nullia, jos ei löytynyt
 * - ?.let { } ajaa lohkon vain jos rivi löytyi
 */
private fun noteSubtitle(note: Note): String {
    val parts = mutableListOf<String>()
    if (note.createdAt > 0) parts.add(AssistantRepository.formatDateTimeFi(note.createdAt))
    when (note.kind) {
        Note.KIND_LIST -> parts.add("${note.items.count { it.done }}/${note.items.size} valmista")
        else -> note.content.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.let { parts.add(if (it.length > 48) it.take(45) + "..." else it) }
    }
    return parts.joinToString(" \u00b7 ")
}

/** Listan yksittainen itemi: ruksitus, teksti, muokkaus, poisto. */
@Composable
fun NoteItemRow(item: NoteItem, onEdit: () -> Unit, onToggle: () -> Unit, onDelete: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = item.done, onCheckedChange = { onToggle() })
        Text(
            text = item.text,
            modifier = Modifier.weight(1f).clickable(onClick = onEdit),
            fontSize = 16.sp,
            textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
            color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        )
        TextButton(onClick = onEdit) { Text("\u270F\uFE0F", fontSize = 16.sp) }
        TextButton(onClick = onDelete) { Text("\uD83D\uDDD1", fontSize = 16.sp) }
    }
}

/** Uuden muistiinpanon dialogi: valitse lista vai teksti. */
@Composable
fun NewNoteDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(Note.KIND_LIST) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Uusi muistiinpano") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = kind == Note.KIND_LIST,
                        onClick = { kind = Note.KIND_LIST },
                        label = { Text("\uD83D\uDED2 Lista") }
                    )
                    FilterChip(
                        selected = kind == Note.KIND_TEXT,
                        onClick = { kind = Note.KIND_TEXT },
                        label = { Text("\uD83D\uDCDD Teksti") }
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = {
                        Text(if (kind == Note.KIND_LIST) "Nimi, esim. Kauppalista" else "Nimi (valinnainen)")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 1
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(title, kind) }) { Text("Luo") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Peruuta") }
        }
    )
}

/** Yleinen tekstidialogi: itemien lisays/muokkaus, muistiinpanon teksti ja nimen muutos. */
@Composable
fun SimpleTextDialog(
    dialogTitle: String,
    label: String,
    initial: String,
    confirmLabel: String = "Tallenna",
    minLines: Int = 2,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                modifier = Modifier.fillMaxWidth(),
                minLines = minLines
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank()
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Peruuta") }
        }
    )
}
