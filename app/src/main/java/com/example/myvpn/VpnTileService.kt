package com.example.myvpn

import android.annotation.SuppressLint
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Android Quick Settings tile: tap to connect/disconnect the last-used server. */
class VpnTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningCache = false

    override fun onStartListening() {
        super.onStartListening()
        val status = VpnManager.status.value
        runningCache = status.state == VpnManager.State.CONNECTED ||
            status.state == VpnManager.State.CONNECTING
        applyTile(runningCache, status.serverName)
        scope.launch {
            try {
                val running = VpnManager.isRunning(applicationContext)
                if (running != runningCache) {
                    runningCache = running
                    Handler(Looper.getMainLooper()).post {
                        applyTile(running, VpnManager.status.value.serverName)
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) {
            unlockAndRun { toggle() }
        } else {
            toggle()
        }
    }

    private fun toggle() {
        VpnToggle.toggle(this)
        runningCache = !runningCache
        applyTile(runningCache, "")
        // Reconcile the optimistic state with reality shortly after (the toggle
        // itself is async and may open the app or fail consent).
        scope.launch {
            delay(900)
            try {
                val running = VpnManager.isRunning(applicationContext)
                if (running != runningCache) {
                    runningCache = running
                    Handler(Looper.getMainLooper()).post {
                        applyTile(running, VpnManager.status.value.serverName)
                    }
                }
            } catch (_: Throwable) {
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    @SuppressLint("NewApi")
    private fun applyTile(active: Boolean, serverName: String) {
        val tile = qsTile ?: return
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "MyVPN"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile)
        tile.contentDescription = if (active) "MyVPN connected. Tap to disconnect." else "MyVPN disconnected. Tap to connect."
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                active && serverName.isNotBlank() -> serverName
                active -> "Connected"
                else -> "Tap to connect"
            }
        }
        tile.updateTile()
    }
}
