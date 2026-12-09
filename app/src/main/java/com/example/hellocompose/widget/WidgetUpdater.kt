package com.example.hellocompose.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

/**
 * Единая точка обновления виджетов.
 *
 * Потоки задач и состояния приходят часто, поэтому [request] склеивает
 * изменения за 150 мс и обновляет оба виджета. Действия виджета вызывают
 * [updateNow] и получают свежий RemoteViews до завершения процесса.
 */
object WidgetUpdater {

    private const val DEBOUNCE_MS = 150L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var pending: Job? = null

    fun request(context: Context) {
        val app = context.applicationContext
        synchronized(this) {
            pending?.cancel()
            pending = scope.launch {
                delay(DEBOUNCE_MS)
                updateNow(app)
            }
        }
    }

    suspend fun updateNow(context: Context) {
        mutex.withLock {
            runCatching { JarvisWidget().updateAll(context) }
                .onFailure { Timber.w(it, "Jarvis widget update failed") }
            runCatching { TasksWidget().updateAll(context) }
                .onFailure { Timber.w(it, "Tasks widget update failed") }
        }
    }
}
