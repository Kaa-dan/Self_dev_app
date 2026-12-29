package com.wac.worktrack.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wac.worktrack.core.Day
import com.wac.worktrack.core.Leaves
import com.wac.worktrack.core.db
import com.wac.worktrack.core.write
import com.wac.worktrack.data.Leave
import com.wac.worktrack.ui.AppCard
import com.wac.worktrack.ui.Bad
import com.wac.worktrack.ui.ChipPicker
import com.wac.worktrack.ui.DatePickerDialogFor
import com.wac.worktrack.ui.FieldLabel
import com.wac.worktrack.ui.Good
import com.wac.worktrack.ui.IconBadge
import com.wac.worktrack.ui.ListRow
import com.wac.worktrack.ui.LocalToday
import com.wac.worktrack.ui.PickerField
import com.wac.worktrack.ui.PrimaryButton
import com.wac.worktrack.ui.SheetForm
import com.wac.worktrack.ui.TextInput
import com.wac.worktrack.ui.rememberFlow

/** "Today", "Mon, 5 Jan – Wed, 7 Jan". */
fun leaveRange(leave: Leave, today: Long): String =
    if (leave.fromDay == leave.toDay) Day.label(leave.fromDay, today)
    else "${Day.label(leave.fromDay, today)} – ${Day.label(leave.toDay, today)}"

/**
 * On the Today screen: "on leave today" with a way to end it, the next leave coming up, or a way
 * to take a day off.
 */
@Composable
fun LeaveCard(leaves: List<Leave>?, today: Long) {
    if (leaves == null) return
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    if (open) LeaveSheet { open = false }
    val now = Leaves.onNow(leaves, today)
    val next = leaves.filter { it.fromDay > today }.minByOrNull { it.fromDay }
    val card = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)

    if (now != null) {
        AppCard(card, color = Good.copy(alpha = 0.12f), onClick = { open = true }, padding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🌴", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("You're on leave today", style = MaterialTheme.typography.titleMedium)
                    Text(
                        (if (now.toDay == today) "Just today" else "Until ${Day.label(now.toDay, today)}") +
                            " · no alarms or reminders" + (if (now.note.isNotBlank()) "\n${now.note}" else ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                PrimaryButton("End leave", { context.write { Leaves.end(context, now, today) } }, small = true, outlined = true)
            }
        }
    } else {
        AppCard(card, padding = PaddingValues(4.dp), onClick = { open = true }) {
            ListRow(
                if (next == null) "Take a day off" else "Leave · ${leaveRange(next, today)}",
                sub = if (next == null) "No alarms or reminders on the days you pick" else "Alarms and reminders stay quiet then. Tap to change.",
                leading = { IconBadge(Icons.Rounded.BeachAccess, Good, 36.dp) },
                onClick = { open = true },
            )
        }
    }
}

/** Book leave for a day or a few, and see or remove leave already booked. */
@Composable
fun LeaveSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val today = LocalToday.current
    val booked = rememberFlow<List<Leave>?>(null, today) { context.db.leaves().current(today) }.orEmpty()
    var from by remember { mutableLongStateOf(today) }
    var to by remember { mutableLongStateOf(today) }
    var note by remember { mutableStateOf("") }
    var pickFrom by remember { mutableStateOf(false) }
    var pickTo by remember { mutableStateOf(false) }

    val saturday = Day.weekStart(today) + 5
    val quick = listOf(
        "Today" to (today to today),
        "Tomorrow" to (today + 1 to today + 1),
        "This weekend" to (maxOf(today, saturday) to saturday + 1),
    )

    SheetForm(
        "Take leave", canSave = to >= from, onDismiss = onDismiss, saveLabel = "Take leave", pinSave = true,
        onSave = { context.write { Leaves.save(context, Leave(fromDay = from, toDay = to, note = note.trim())) } },
    ) {
        ChipPicker(quick.map { it.first }, quick.firstOrNull { it.second == (from to to) }?.first, { it ?: "" }, { label ->
            quick.first { it.first == label }.second.let { (f, t) -> from = f; to = t }
        })
        PickerField("From", Day.long(from), Icons.Rounded.CalendarMonth, onClick = { pickFrom = true })
        PickerField("To", Day.long(to), Icons.Rounded.CalendarMonth, onClick = { pickTo = true })
        TextInput(note, { note = it }, "Note (optional)")
        Text(
            "No habit alarms or reminders on these days, and your streaks won't break. " +
                "Reminders due then move to the next working day, same time.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (booked.isNotEmpty()) {
            FieldLabel("Booked")
            booked.forEach { l ->
                ListRow(
                    leaveRange(l, today), sub = l.note.ifBlank { null },
                    leading = { IconBadge(Icons.Rounded.BeachAccess, Good, 32.dp) },
                    trailing = {
                        TextButton(onClick = { context.write { leaves().delete(l) } }) {
                            Text("Remove", color = Bad, style = MaterialTheme.typography.labelLarge)
                        }
                    },
                )
            }
        }
    }
    if (pickFrom) DatePickerDialogFor(from, { pickFrom = false }) {
        from = it
        if (to < it) to = it
        pickFrom = false
    }
    if (pickTo) DatePickerDialogFor(to, { pickTo = false }) {
        to = maxOf(it, from)
        pickTo = false
    }
}
