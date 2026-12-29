package com.wac.worktrack.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wac.worktrack.core.Day
import com.wac.worktrack.core.db
import com.wac.worktrack.core.timeLabel
import com.wac.worktrack.core.write
import com.wac.worktrack.data.Reminder
import com.wac.worktrack.notify.ReminderAlarms
import com.wac.worktrack.ui.AddFab
import com.wac.worktrack.ui.AppCard
import com.wac.worktrack.ui.Bad
import com.wac.worktrack.ui.ChipPicker
import com.wac.worktrack.ui.DatePickerDialogFor
import com.wac.worktrack.ui.EmptyState
import com.wac.worktrack.ui.FieldLabel
import com.wac.worktrack.ui.Good
import com.wac.worktrack.ui.LocalToday
import com.wac.worktrack.ui.PickerField
import com.wac.worktrack.ui.SectionHeader
import com.wac.worktrack.ui.SheetForm
import com.wac.worktrack.ui.Tag
import com.wac.worktrack.ui.TextInput
import com.wac.worktrack.ui.TimePickerDialog
import com.wac.worktrack.ui.Warn
import com.wac.worktrack.ui.rememberFlow
import kotlinx.coroutines.delay

@Composable
fun RemindersScreen(modifier: Modifier) {
    val context = LocalContext.current
    val today = LocalToday.current
    val all = rememberFlow<List<Reminder>?>(null) { context.db.reminders().reminders() }
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var adding by remember { mutableStateOf(false) }
    // Ticks each minute so reminders move from upcoming to overdue while the screen is open.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = System.currentTimeMillis()
        }
    }
    val open = all.orEmpty().filter { it.doneAt == null }
    val overdue = open.filter { it.atMillis <= now }
    val upcoming = open.filter { it.atMillis > now }
    val done = all.orEmpty().filter { it.doneAt != null }.sortedByDescending { it.doneAt }

    Box(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
            if (all != null && all.isEmpty()) {
                EmptyState(
                    Icons.Rounded.NotificationsNone, "No reminders yet",
                    "Add a date and time. You'll get a notification a day before, and again at the time.",
                )
            }
            listOf("Overdue" to overdue, "Upcoming" to upcoming, "Done" to done.take(20)).forEach { (title, list) ->
                if (list.isNotEmpty()) {
                    SectionHeader(title)
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        list.forEach { r -> ReminderCard(r, now, today, { editing = r }) { toggleReminder(context, r) } }
                    }
                }
            }
        }
        AddFab("Reminder", { adding = true }, Modifier.align(Alignment.BottomEnd).padding(20.dp))
    }

    if (adding) ReminderSheet(null) { adding = false }
    editing?.let { ReminderSheet(it) { editing = null } }
}

/** Ticks a reminder off (its alerts are cancelled) or back on (they're set again). */
private fun toggleReminder(context: Context, reminder: Reminder) {
    val updated = reminder.copy(doneAt = if (reminder.doneAt == null) System.currentTimeMillis() else null)
    context.write {
        reminders().save(updated)
        if (updated.doneAt == null) ReminderAlarms.schedule(context, updated) else ReminderAlarms.cancel(context, updated.id)
    }
}

private fun leftText(atMillis: Long, now: Long, today: Long): String {
    val days = Day.ofMillis(atMillis) - today
    val minutes = (atMillis - now) / 60_000
    return when {
        minutes < 0 -> "overdue"
        minutes < 60 -> "in $minutes min"
        days == 0L -> "in ${minutes / 60} h"
        days == 1L -> "tomorrow"
        else -> "in $days days"
    }
}

@Composable
private fun ReminderCard(reminder: Reminder, now: Long, today: Long, onClick: () -> Unit, onToggle: () -> Unit) {
    val done = reminder.doneAt != null
    val left = reminder.atMillis - now
    val color = when {
        done -> Good
        left <= 0 -> Bad
        left <= ReminderAlarms.DAY_BEFORE_MILLIS -> Warn
        else -> MaterialTheme.colorScheme.primary
    }
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    reminder.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                )
                if (reminder.note.isNotBlank()) {
                    Text(reminder.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                Tag(
                    ReminderAlarms.label(reminder.atMillis, today) + if (done) "" else " · ${leftText(reminder.atMillis, now, today)}",
                    color, icon = Icons.Rounded.Notifications,
                )
            }
            Spacer(Modifier.width(8.dp))
            CheckCircle(done, onToggle, size = 36.dp)
        }
    }
}

@Composable
private fun ReminderSheet(existing: Reminder?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val today = LocalToday.current
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var day by remember { mutableLongStateOf(existing?.let { Day.ofMillis(it.atMillis) } ?: (today + 1)) }
    var minutes by remember { mutableIntStateOf(existing?.let { Day.minutesOfMillis(it.atMillis) } ?: (9 * 60)) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    val at = Day.millisAt(day, minutes)
    val inPast = at <= System.currentTimeMillis()
    val quick = listOf("Today" to 0L, "Tomorrow" to 1L, "In 3 days" to 3L, "Next week" to 7L, "In a month" to 30L)
    SheetForm(
        if (existing == null) "New reminder" else "Edit reminder",
        canSave = title.isNotBlank() && (!inPast || existing?.doneAt != null), onDismiss = onDismiss,
        onSave = {
            val reminder = (existing ?: Reminder(title = "", note = "", atMillis = at))
                .copy(title = title.trim(), note = note.trim(), atMillis = at)
            context.write {
                val id = reminders().save(reminder)
                ReminderAlarms.schedule(context, if (reminder.id == 0L) reminder.copy(id = id) else reminder)
            }
        },
        onDelete = existing?.let {
            {
                context.write {
                    reminders().delete(it)
                    ReminderAlarms.cancel(context, it.id)
                }
            }
        },
    ) {
        TextInput(title, { title = it }, "What should you remember?")
        TextInput(note, { note = it }, "Note (optional)")
        FieldLabel("When")
        ChipPicker(quick.map { it.first }, quick.firstOrNull { today + it.second == day }?.first, { it ?: "" }, { label ->
            day = today + quick.first { it.first == label }.second
        })
        PickerField("Date", Day.long(day), Icons.Rounded.CalendarMonth, onClick = { pickDate = true })
        PickerField("Time", timeLabel(minutes), Icons.Rounded.Schedule, onClick = { pickTime = true })
        Text(
            when {
                inPast -> "That time has already passed. Pick a later one."
                at - System.currentTimeMillis() > ReminderAlarms.DAY_BEFORE_MILLIS ->
                    "You'll be notified ${ReminderAlarms.label(at - ReminderAlarms.DAY_BEFORE_MILLIS, today)}, and again at the time."
                else -> "Less than a day away, so you'll be notified at the time."
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (inPast) Bad else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (pickDate) DatePickerDialogFor(day, { pickDate = false }) { day = it; pickDate = false }
    if (pickTime) TimePickerDialog(minutes, { pickTime = false }) { minutes = it; pickTime = false }
}
