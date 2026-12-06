package com.example.hellocompose.service

import android.content.Context

/**
 * "Is listening" state shared by the service and the quick-settings tile.
 *
 * The flag is intentionally process-local: the tile lives in the same process
 * as [JarvisService], so if that process was (re)created the service is not
 * running. Persisting it across process death produced a stale "active" tile
 * after MIUI killed the app or the user force-stopped it.
 */
object ListeningRegistry {

    @Volatile
    private var serviceAlive = false

    /** Called by [JarvisService] when it starts/stops caring about the mic. */
    fun set(context: Context, running: Boolean) {
        serviceAlive = running
    }

    fun isRunning(context: Context): Boolean = serviceAlive
}
