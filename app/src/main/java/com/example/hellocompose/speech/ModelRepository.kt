package com.example.hellocompose.speech

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.vosk.Model
import timber.log.Timber

/**
 * Process-wide cache of loaded Vosk models.
 *
 * The full Russian model is >1 GB and takes seconds to load, so it is kept in memory
 * while the process lives. When the service stops, unloading can be postponed:
 * 0 minutes (unload now), 5/15 minutes, or kept until the process is killed.
 */
object ModelRepository {

    const val KEEP_FOREVER = -1

    private val models = mutableMapOf<String, Model>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var unloadJob: Job? = null

    @Synchronized
    fun get(path: String): Model? {
        models[path]?.let { return it }
        val model = runCatching { Model(path) }
            .onFailure { Timber.e(it, "Model load failed: %s", path) }
            .getOrNull()
        if (model != null) {
            models[path] = model
            Timber.i("Model loaded into RAM: %s", path)
        }
        return model
    }

    @Synchronized
    fun isLoaded(path: String): Boolean = models.containsKey(path)

    @Synchronized
    fun loadedPaths(): Set<String> = models.keys.toSet()

    suspend fun preload(paths: List<String>) {
        touch()
        kotlinx.coroutines.withContext(Dispatchers.IO) { paths.forEach { get(it) } }
    }

    /** Cancels a pending unload (called whenever models are used again). */
    fun touch() {
        unloadJob?.cancel()
        unloadJob = null
    }

    /**
     * Schedules unloading after the service stops.
     * 0 = unload immediately, -1 = keep until process death, otherwise minutes.
     */
    fun scheduleUnload(minutes: Int) {
        unloadJob?.cancel()
        unloadJob = null
        when {
            minutes == KEEP_FOREVER -> Timber.i("Keeping models in RAM indefinitely")
            minutes <= 0 -> unloadNow()
            else -> {
                Timber.i("Models will be unloaded in %d min", minutes)
                unloadJob = scope.launch {
                    delay(minutes * 60_000L)
                    unloadNow()
                }
            }
        }
    }

    @Synchronized
    fun unloadNow() {
        if (models.isEmpty()) return
        models.values.forEach { runCatching { it.close() } }
        models.clear()
        Timber.i("Models unloaded from RAM")
    }
}
