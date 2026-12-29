package com.wac.worktrack.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wac.worktrack.ui.PillTabs
import com.wac.worktrack.ui.ScreenTitle

enum class PlanTab(val label: String, val subtitle: String) {
    Goals("Goals", "Decide it, date it, do it"),
    Reminders("Reminders", "A nudge the day before, and on time"),
    Notes("Notes", "Jot it down under a date"),
}

/** Goals, reminders and notes, under one tab with small tabs at the top. */
@Composable
fun PlanScreen(modifier: Modifier, tab: PlanTab, onTab: (PlanTab) -> Unit) {
    Column(modifier) {
        ScreenTitle("Plan", subtitle = tab.subtitle)
        PillTabs(PlanTab.entries, tab, { it.label }, onTab)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            val section = Modifier.fillMaxSize()
            when (tab) {
                PlanTab.Goals -> GoalsScreen(section)
                PlanTab.Reminders -> RemindersScreen(section)
                PlanTab.Notes -> NotesScreen(section)
            }
        }
    }
}
