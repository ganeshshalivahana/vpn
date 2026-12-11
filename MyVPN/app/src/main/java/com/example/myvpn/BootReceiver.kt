package com.example.myvpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Starts the last-used server after reboot, only when the user enabled
 * "Connect on boot" in Settings. Skips silently when VPN consent has not
 * been granted yet (`VpnService.prepare` != null): consent can only be
 * given in the foreground, so in that case the user connects manually
 * after unlocking the phone — the tunnel then comes up from the app.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON"
        ) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = AppSettings(context).load()
                if (!settings.connectOnBoot) return@launch
                if (settings.lastServerId.isBlank()) return@launch
                if (VpnService.prepare(context) != null) return@launch

                val server = ServerStore(context).load()
                    .firstOrNull { it.id == settings.lastServerId } ?: return@launch
                val effective = EffectiveConfig.applyWith(server, settings)
                ServerStore.validate(effective.config)
                VpnManager.connect(context, effective)
            } catch (_: Throwable) {
                // Nothing sensible to surface at boot; the user can connect manually.
            } finally {
                pending.finish()
            }
        }
    }
}
