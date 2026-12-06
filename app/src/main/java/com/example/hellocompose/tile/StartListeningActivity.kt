package com.example.hellocompose.tile

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.example.hellocompose.service.JarvisService
import com.example.hellocompose.service.ListeningRegistry

/**
 * Invisible trampoline used by the quick-settings tile.
 *
 * Android 14+ forbids starting a microphone foreground service from the
 * background (a tile click is background). An activity window makes the app
 * foreground, so the FGS may legally call startForeground(MICROPHONE).
 *
 * The activity stays visible only until the service reports that it is
 * listening, then finishes without showing any UI.
 */
class StartListeningActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var waitedMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        JarvisService.start(applicationContext)
        pollServiceStart()
    }

    private fun pollServiceStart() {
        if (ListeningRegistry.isRunning(this)) {
            finish()
            return
        }
        if (waitedMs >= MAX_WAIT_MS) {
            Toast.makeText(this, "Не удалось включить прослушивание", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        waitedMs += STEP_MS
        handler.postDelayed({ pollServiceStart() }, STEP_MS)
    }

    override fun onResume() {
        super.onResume()
        runCatching { overridePendingTransition(0, 0) }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private companion object {
        const val STEP_MS = 100L
        const val MAX_WAIT_MS = 4_000L
    }
}
