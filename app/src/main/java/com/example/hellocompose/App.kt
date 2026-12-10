package com.example.hellocompose

import android.app.Application
import android.os.StrictMode
import com.example.hellocompose.chat.ChatDrafts
import com.example.hellocompose.chat.ChatRepository
import com.example.hellocompose.customtools.CustomToolStore
import com.example.hellocompose.data.AgentProfileHistory
import com.example.hellocompose.device.DeviceControl
import com.example.hellocompose.device.TorchController
import com.example.hellocompose.documents.DocumentRepository
import com.example.hellocompose.memory.MemoryRepository
import com.example.hellocompose.memory.EntityRepository
import com.example.hellocompose.notes.NotesRepository
import com.example.hellocompose.phone.PhoneFiles
import com.example.hellocompose.proactive.ProactiveScheduler
import com.example.hellocompose.python.PythonSandbox
import com.example.hellocompose.prompts.PromptPresetStore
import com.example.hellocompose.reminders.ReminderNotifier
import com.example.hellocompose.reminders.ReminderRepository
import com.example.hellocompose.runs.RunRecovery
import com.example.hellocompose.runs.RunRepository
import com.example.hellocompose.schedule.AgentScheduleRepository
import com.example.hellocompose.schedule.ScheduleNotifier
import com.example.hellocompose.schedule.ScheduleScheduler
import com.example.hellocompose.skills.Sandbox
import com.example.hellocompose.ssh.SshServerStore
import com.example.hellocompose.update.UpdateNotifier
import com.example.hellocompose.update.UpdateWorker
import com.example.hellocompose.update.Updater
import com.example.hellocompose.ai.ToolPolicy
import com.example.hellocompose.service.UiPrefs
import com.example.hellocompose.service.JarvisState
import com.example.hellocompose.widget.WidgetUpdater
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Application entry point.
 *
 * Debug builds get:
 *  - Timber logging (tag = class name)
 *  - StrictMode with penaltyLog (main-thread disk/network I/O, leaks, unclosed resources)
 *
 * Release builds stay silent and fast.
 */
class App : Application() {

    override fun onCreate() {
        super.onCreate()
        ChatRepository.init(this)
        ChatDrafts.init(this)
        NotesRepository.init(this)
        MemoryRepository.init(this)
        EntityRepository.init(this)
        ReminderRepository.init(this)
        RunRepository.init(this)
        RunRecovery.recover(this)
        AgentScheduleRepository.init(this)
        AgentProfileHistory.init(this)
        DocumentRepository.init(this)
        ReminderNotifier.ensureChannels(this)
        ScheduleNotifier.ensureChannel(this)
        ScheduleScheduler.rescheduleAll(this)
        ProactiveScheduler.reschedule(this)
        DeviceControl.init(this)
        TorchController.init(this)
        Sandbox.init(this)
        PhoneFiles.init(this)
        SshServerStore.init(this)
        CustomToolStore.init(this)
        PromptPresetStore.init(this)
        PythonSandbox.init(this)
        ToolPolicy.load(UiPrefs.toolModes(this))
        UpdateNotifier.ensureChannel(this)
        Updater.init(this)
        UpdateWorker.schedule(this)
        Updater.autoCheckOnStart(this)
        WidgetUpdater.request(this)
        val widgetScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default
        )
        widgetScope.launch {
            NotesRepository.tasks.collect {
                WidgetUpdater.request(this@App)
            }
        }
        widgetScope.launch {
            JarvisState.status
                .map { it.running to it.phase }
                .distinctUntilChanged()
                .collect {
                    WidgetUpdater.request(this@App)
                }
        }
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
            enableStrictMode()
            Timber.d("App started (debug)")
        }
    }

    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build()
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build()
        )
        Timber.d("StrictMode enabled (penaltyLog)")
    }
}
