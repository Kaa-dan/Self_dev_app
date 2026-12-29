package com.wac.worktrack

import android.app.Application
import com.wac.worktrack.cloud.CloudBackup
import com.wac.worktrack.notify.HabitAlarms
import com.wac.worktrack.notify.ReminderAlarms
import com.wac.worktrack.widget.TaskWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class WorkTrackApp : Application() {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        HabitAlarms.createChannels(this)
        ReminderAlarms.createChannel(this)
        TaskWidget.watch(this)
        CloudBackup.schedule(this)
    }
}
