package com.example.myvpn

import android.annotation.SuppressLint
import android.content.Context
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayInputStream

/** Drives the real WireGuard engine (wireguard-go via GoBackend). */
object VpnManager {

    enum class State { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

    data class Status(
        val state: State = State.DISCONNECTED,
        val serverId: String = "",
        val serverName: String = "",
        val rx: Long = 0,
        val tx: Long = 0,
        val since: Long = 0,
        /** Epoch millis of the latest WireGuard handshake with the peer, 0 if none yet. */
        val handshakeEpochMillis: Long = 0,
        val error: String? = null
    )

    /** Real system Always-On VPN / lockdown state, as reported by the backend. */
    data class SystemVpnStatus(
        val alwaysOn: Boolean? = null,
        val lockdown: Boolean? = null
    )

    private const val TUNNEL_NAME = "myvpn"

    private val tunnel = object : Tunnel {
        override fun getName(): String = TUNNEL_NAME
        override fun onStateChange(newState: Tunnel.State) {}
    }

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _systemStatus = MutableStateFlow(SystemVpnStatus())
    val systemStatus: StateFlow<SystemVpnStatus> = _systemStatus.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    // Safe static: GoBackend is only ever constructed with applicationContext
    // (see backend()), never an Activity context, so this cannot leak a window.
    @SuppressLint("StaticFieldLeak")
    private var backend: GoBackend? = null
    private var statsJob: Job? = null

    // Synchronized: isRunning()/refreshSystemStatus() call this outside the
    // connect Mutex (tile/widget/worker threads); without it two GoBackend
    // instances could be created and tunnel control split across them.
    @Synchronized
    private fun backend(ctx: Context): GoBackend =
        backend ?: GoBackend(ctx.applicationContext).also { backend = it }

    /** True when the WireGuard tunnel interface is currently up (any process can ask). */
    fun isRunning(ctx: Context): Boolean = try {
        backend(ctx).runningTunnelNames.contains(TUNNEL_NAME)
    } catch (e: Exception) {
        false
    }

    private fun publishSurfaces(ctx: Context) {
        try {
            VpnToggle.refreshSurfaces(ctx.applicationContext)
        } catch (_: Throwable) {
        }
    }

    /** If the tunnel is still up from a previous app session, reflect that in the UI. */
    fun sync(ctx: Context) {
        scope.launch {
            lock.withLock {
                try {
                    val b = backend(ctx)
                    if (b.runningTunnelNames.contains(TUNNEL_NAME) &&
                        _status.value.state == State.DISCONNECTED
                    ) {
                        val last = AppSettings(ctx).load()
                        _status.value = Status(
                            State.CONNECTED,
                            serverId = last.lastServerId,
                            serverName = last.lastServerName.ifBlank { "Active tunnel" },
                            since = System.currentTimeMillis()
                        )
                        startStats(b)
                        AppLog.add("VPN", "synced active tunnel (${last.lastServerName})")
                        publishSurfaces(ctx)
                    }
                } catch (_: Exception) {
                }
            }
            refreshSystemStatus(ctx)
        }
    }

    fun connect(ctx: Context, server: Server) {
        scope.launch {
            lock.withLock {
                statsJob?.cancel()
                _status.value = Status(State.CONNECTING, serverId = server.id, serverName = server.name)
                try {
                    val b = backend(ctx)
                    // Re-apply the effective config here so every entry path
                    // (tile, widget, boot, schedules, deep links) gets the same
                    // full-tunnel routing, even if a caller forgot to. Idempotent.
                    val effective = EffectiveConfig.apply(ctx, server)
                    val cfg = Config.parse(ByteArrayInputStream(effective.config.toByteArray()))
                    b.setState(tunnel, Tunnel.State.UP, cfg)
                    _status.value = Status(
                        State.CONNECTED, serverId = server.id, serverName = server.name,
                        since = System.currentTimeMillis()
                    )
                    AppLog.add("VPN", "connected to ${server.name}")
                    publishSurfaces(ctx)
                    startStats(b)
                } catch (e: Exception) {
                    _status.value = Status(
                        State.ERROR, serverId = server.id, serverName = server.name,
                        error = e.localizedMessage ?: e.toString()
                    )
                    AppLog.add("VPN", "connect to ${server.name} failed: ${e.localizedMessage}")
                    publishSurfaces(ctx)
                }
            }
            refreshSystemStatus(ctx)
        }
    }

    fun disconnect(ctx: Context) {
        scope.launch {
            lock.withLock {
                statsJob?.cancel()
                try {
                    backend(ctx).setState(tunnel, Tunnel.State.DOWN, null)
                    _status.value = Status()
                    AppLog.add("VPN", "disconnected")
                    publishSurfaces(ctx)
                } catch (e: Exception) {
                    _status.value = Status(State.ERROR, error = e.localizedMessage ?: e.toString())
                    AppLog.add("VPN", "disconnect failed: ${e.localizedMessage}")
                    publishSurfaces(ctx)
                }
            }
            refreshSystemStatus(ctx)
        }
    }

    /** Re-reads Android's Always-On / lockdown VPN state and publishes it. */
    fun refreshSystemStatus(ctx: Context) {
        scope.launch {
            try {
                val b = backend(ctx)
                _systemStatus.value = SystemVpnStatus(
                    alwaysOn = b.isAlwaysOn,
                    lockdown = b.isLockdownEnabled
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _systemStatus.value = SystemVpnStatus()
            }
        }
    }

    private fun startStats(b: GoBackend) {
        statsJob?.cancel()
        statsJob = scope.launch {
            while (isActive) {
                try {
                    val s = b.getStatistics(tunnel)
                    val peerKey = s.peers().firstOrNull()
                    val handshake = peerKey?.let { s.peer(it)?.latestHandshakeEpochMillis() } ?: 0L
                    _status.update {
                        if (it.state == State.CONNECTED) it.copy(
                            rx = s.totalRx(), tx = s.totalTx(),
                            handshakeEpochMillis = handshake
                        ) else it
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Statistics can briefly fail right after connect / during switch.
                }
                // Poll fast until the first handshake lands so the UI (and the
                // IP re-check it triggers) reflects the verified tunnel quickly.
                delay(if (_status.value.handshakeEpochMillis == 0L) 250 else 1000)
            }
        }
    }
}
