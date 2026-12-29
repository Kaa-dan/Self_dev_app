package com.wac.worktrack.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wac.worktrack.core.Day
import com.wac.worktrack.core.db
import com.wac.worktrack.core.write
import com.wac.worktrack.data.Note
import com.wac.worktrack.ui.AddFab
import com.wac.worktrack.ui.AppCard
import com.wac.worktrack.ui.DatePickerDialogFor
import com.wac.worktrack.ui.EmptyState
import com.wac.worktrack.ui.LocalToday
import com.wac.worktrack.ui.PickerField
import com.wac.worktrack.ui.SectionHeader
import com.wac.worktrack.ui.SheetForm
import com.wac.worktrack.ui.TextInput
import com.wac.worktrack.ui.rememberFlow

@Composable
fun NotesScreen(modifier: Modifier) {
    val context = LocalContext.current
    val today = LocalToday.current
    val notes = rememberFlow<List<Note>?>(null) { context.db.notes().notes() }
    var editing by remember { mutableStateOf<Note?>(null) }
    var adding by remember { mutableStateOf(false) }

    Box(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
            if (notes != null && notes.isEmpty()) {
                EmptyState(Icons.AutoMirrored.Rounded.StickyNote2, "No notes yet", "Write something down and file it under a date.")
            }
            // Newest date first; each date its own group.
            notes.orEmpty().groupBy { it.date }.forEach { (date, list) ->
                SectionHeader(Day.label(date, today))
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    list.forEach { n -> NoteCard(n) { editing = n } }
                }
            }
        }
        AddFab("Note", { adding = true }, Modifier.align(Alignment.BottomEnd).padding(20.dp))
    }

    if (adding) NoteSheet(null) { adding = false }
    editing?.let { NoteSheet(it) { editing = null } }
}

@Composable
private fun NoteCard(note: Note, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(14.dp)) {
        if (note.title.isNotBlank()) {
            Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (note.body.isNotBlank()) {
            Text(note.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun NoteSheet(existing: Note?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val today = LocalToday.current
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var body by remember { mutableStateOf(existing?.body ?: "") }
    var date by remember { mutableLongStateOf(existing?.date ?: today) }
    var pickDate by remember { mutableStateOf(false) }
    SheetForm(
        if (existing == null) "New note" else "Edit note",
        canSave = title.isNotBlank() || body.isNotBlank(), onDismiss = onDismiss, pinSave = true,
        onSave = {
            val note = (existing ?: Note(title = "", body = "", date = date, updatedAt = 0))
                .copy(title = title.trim(), body = body.trim(), date = date, updatedAt = System.currentTimeMillis())
            context.write { notes().save(note) }
        },
        onDelete = existing?.let { { context.write { notes().delete(it) } } },
    ) {
        TextInput(title, { title = it }, "Title")
        TextInput(body, { body = it }, "Note", minLines = 5)
        PickerField("Date", Day.long(date), Icons.Rounded.CalendarMonth, onClick = { pickDate = true })
    }
    if (pickDate) DatePickerDialogFor(date, { pickDate = false }) { date = it; pickDate = false }
}
