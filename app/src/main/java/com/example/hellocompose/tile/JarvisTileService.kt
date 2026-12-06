package com.example.hellocompose.tile

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.hellocompose.R
import com.example.hellocompose.service.JarvisService

/**
 * Quick Settings tile.
 *
 * A microphone FGS cannot be started from a tile (background context), so the
 * tile launches an invisible trampoline activity that turns the app foreground
 * and starts listening without opening the UI.
 */
class JarvisTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        val running = com.example.hellocompose.service.ListeningRegistry.isRunning(this)
        if (running) {
            // Optimistically paint the tile before the service tears down,
            // otherwise MIUI keeps the old state until the shade is reopened.
            com.example.hellocompose.service.ListeningRegistry.set(this, false)
            qsTile?.let {
                it.state = Tile.STATE_INACTIVE
                it.updateTile()
            }
            JarvisService.stop(this)
            updateTile()
        } else {
            startListeningWithoutUi()
        }
    }

    private fun startListeningWithoutUi() {
        val intent = Intent(this, StartListeningActivity::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                2,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val running = com.example.hellocompose.service.ListeningRegistry.isRunning(this)
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_jarvis)
        tile.updateTile()
    }
}
