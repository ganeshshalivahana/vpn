package com.example.myvpn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Connect/disconnect toggling from surfaces that have no Compose UI
 * (Quick Settings tile, home-screen widget). Falls back to opening the
 * app when there is no server or VPN consent has not been granted yet.
 */
object VpnToggle {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun toggle(context: Context) {
        val appCtx = context.applicationContext
        scope.launch {
            try {
                val settings = AppSettings(appCtx).load()
                if (settings.appLockEnabled) {
                    // App Lock on: tile/widget taps must authenticate in the app
                    // instead of toggling the tunnel behind the lock.
                    AppLog.add("Toggle", "app lock enabled — opening app instead of toggling")
                    openApp(appCtx)
                    return@launch
                }
                if (VpnManager.isRunning(appCtx)) {
                    AppLog.add("Toggle", "disconnect requested from tile/widget")
                    VpnManager.disconnect(appCtx)
                } else {
                    val servers = ServerStore(appCtx).load()
                    val server = servers.firstOrNull { it.id == settings.lastServerId }
                        ?: servers.firstOrNull()
                    if (server == null || VpnService.prepare(appCtx) != null) {
                        openApp(appCtx)
                    } else {
                        AppLog.add("Toggle", "connect to ${server.name} from tile/widget")
                        VpnManager.connect(appCtx, EffectiveConfig.apply(appCtx, server))
                    }
                }
            } catch (e: Exception) {
                AppLog.add("Toggle", "failed: ${e.localizedMessage}")
                openApp(appCtx)
            }
            delay(700)
            refreshSurfaces(appCtx)
        }
    }

    fun openApp(context: Context) {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    /** Refreshes widget + QS tile visuals to match the current tunnel state. */
    fun refreshSurfaces(context: Context) {
        try {
            WidgetUpdater.updateAll(context.applicationContext)
        } catch (_: Throwable) {
        }
        try {
            TileService.requestListeningState(
                context.applicationContext,
                ComponentName(context.applicationContext, VpnTileService::class.java)
            )
        } catch (_: Throwable) {
        }
        // Also nudge on the main thread in case a bound tile is listening.
        Handler(Looper.getMainLooper()).post { }
    }
}
