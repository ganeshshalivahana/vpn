package com.example.myvpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel

/**
 * Custom Android VPN Service built on android.net.VpnService.
 * Reference: https://developer.android.com/develop/connectivity/vpn
 *
 * Responsibilities:
 * 1. Runs as a Foreground Service with an ongoing notification.
 * 2. Protects the underlying tunnel UDP socket via VpnService.protect() to prevent routing loops.
 * 3. Configures the virtual TUN network interface using VpnService.Builder.
 * 4. Reads outgoing IP packets from the TUN file descriptor, encapsulates/forwards them to the
 *    VPN server, and writes incoming packets back to the TUN interface.
 * 5. Exposes reactive connection state and live traffic counters to the UI.
 */
class MyVpnService : VpnService() {

    enum class VpnState {
        DISCONNECTED,
        CONNECTING,
        CONNECTED,
        ERROR
    }

    data class VpnStatus(
        val state: VpnState = VpnState.DISCONNECTED,
        val serverEndpoint: String = "",
        val assignedIp: String = "10.8.0.2",
        val bytesSent: Long = 0L,
        val bytesReceived: Long = 0L,
        val connectedSinceEpochMs: Long = 0L,
        val errorMessage: String? = null
    )

    companion object {
        private const val TAG = "MyVpnService"
        private const val NOTIFICATION_CHANNEL_ID = "my_vpn_channel"
        private const val NOTIFICATION_ID = 1001

        const val ACTION_CONNECT = "com.example.myvpn.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.example.myvpn.ACTION_DISCONNECT"

        const val EXTRA_SERVER_HOST = "EXTRA_SERVER_HOST"
        const val EXTRA_SERVER_PORT = "EXTRA_SERVER_PORT"
        const val EXTRA_CLIENT_IP = "EXTRA_CLIENT_IP"
        const val EXTRA_DNS_SERVER = "EXTRA_DNS_SERVER"
        const val EXTRA_EXCLUDED_PACKAGE = "EXTRA_EXCLUDED_PACKAGE"

        private val _vpnStatus = MutableStateFlow(VpnStatus())
        val vpnStatus: StateFlow<VpnStatus> = _vpnStatus.asStateFlow()
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunnelJob: Job? = null
    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CONNECT -> {
                val host = intent.getStringExtra(EXTRA_SERVER_HOST) ?: "203.0.113.10"
                val port = intent.getIntExtra(EXTRA_SERVER_PORT, 51820)
                val clientIp = intent.getStringExtra(EXTRA_CLIENT_IP) ?: "10.8.0.2"
                val dns = intent.getStringExtra(EXTRA_DNS_SERVER) ?: "1.1.1.1"
                val excludedPkg = intent.getStringExtra(EXTRA_EXCLUDED_PACKAGE).orEmpty()

                startForegroundWithNotification("Connecting to $host:$port...")
                startVpnTunnel(
                    serverHost = host,
                    serverPort = port,
                    clientAddress = clientIp,
                    dnsServer = dns,
                    excludedPackage = excludedPkg
                )
            }
            ACTION_DISCONNECT -> {
                stopVpnTunnel()
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startVpnTunnel(
        serverHost: String,
        serverPort: Int,
        clientAddress: String,
        dnsServer: String,
        excludedPackage: String
    ) {
        tunnelJob?.cancel()
        tunnelJob = serviceScope.launch {
            var tunnelChannel: DatagramChannel? = null
            try {
                _vpnStatus.value = VpnStatus(
                    state = VpnState.CONNECTING,
                    serverEndpoint = "$serverHost:$serverPort",
                    assignedIp = clientAddress
                )

                // Step 1: Open a DatagramChannel and protect its socket so VPN traffic itself
                // bypasses the virtual TUN interface and avoids a circular routing loop.
                tunnelChannel = DatagramChannel.open()
                if (!protect(tunnelChannel.socket())) {
                    throw IllegalStateException("Failed to protect underlying VPN tunnel socket")
                }
                tunnelChannel.configureBlocking(false)
                tunnelChannel.connect(InetSocketAddress(serverHost, serverPort))

                // Step 2: Configure the local virtual TUN interface via VpnService.Builder
                val builder = Builder()
                    .setSession("MyVpnApp-$serverHost")
                    .setMtu(1420)
                    .addAddress(clientAddress, 24)
                    .addRoute("0.0.0.0", 0) // Route all IPv4 traffic through the tunnel
                    .addDnsServer(dnsServer)

                // Prevent our own app from routing back into the tunnel
                try {
                    builder.addDisallowedApplication(packageName)
                } catch (e: Exception) {
                    Log.w(TAG, "Unable to exclude self package: ${e.message}")
                }

                // Optional split-tunneling exclusion for a specific package
                if (excludedPackage.isNotBlank()) {
                    try {
                        builder.addDisallowedApplication(excludedPackage.trim())
                    } catch (e: Exception) {
                        Log.w(TAG, "Excluded package not found: $excludedPackage")
                    }
                }

                // Step 3: Establish the TUN interface
                vpnInterface?.close()
                vpnInterface = builder.establish()
                    ?: throw IllegalStateException("VpnService.Builder.establish() returned null (permission revoked)")

                val tunFd = vpnInterface!!.fileDescriptor
                val tunInput = FileInputStream(tunFd)
                val tunOutput = FileOutputStream(tunFd)

                val connectedTimestamp = System.currentTimeMillis()
                var totalSent = 0L
                var totalReceived = 0L

                _vpnStatus.value = VpnStatus(
                    state = VpnState.CONNECTED,
                    serverEndpoint = "$serverHost:$serverPort",
                    assignedIp = clientAddress,
                    bytesSent = 0L,
                    bytesReceived = 0L,
                    connectedSinceEpochMs = connectedTimestamp
                )
                updateNotification("Connected to $serverHost:$serverPort")

                val outgoingBuffer = ByteBuffer.allocate(32767)
                val incomingBuffer = ByteBuffer.allocate(32767)

                // Step 4: Bidirectional packet forwarding loop between TUN FD and protected socket
                while (isActive) {
                    var idle = true

                    // Read outbound IP packet from device TUN interface -> send to VPN gateway
                    val readBytes = tunInput.read(outgoingBuffer.array())
                    if (readBytes > 0) {
                        outgoingBuffer.limit(readBytes)
                        outgoingBuffer.position(0)
                        val written = tunnelChannel.write(outgoingBuffer)
                        if (written > 0) {
                            totalSent += written
                        }
                        outgoingBuffer.clear()
                        idle = false
                    }

                    // Read inbound packet from VPN gateway -> write to device TUN interface
                    incomingBuffer.clear()
                    val receivedBytes = tunnelChannel.read(incomingBuffer)
                    if (receivedBytes > 0) {
                        tunOutput.write(incomingBuffer.array(), 0, receivedBytes)
                        totalReceived += receivedBytes
                        idle = false
                    }

                    if (!idle) {
                        _vpnStatus.value = _vpnStatus.value.copy(
                            bytesSent = totalSent,
                            bytesReceived = totalReceived
                        )
                    } else {
                        delay(10)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "VPN tunnel error", e)
                _vpnStatus.value = VpnStatus(
                    state = VpnState.ERROR,
                    serverEndpoint = "$serverHost:$serverPort",
                    errorMessage = e.localizedMessage ?: "Tunnel connection failed"
                )
            } finally {
                try {
                    tunnelChannel?.close()
                } catch (_: Exception) {}
                closeTunInterface()
            }
        }
    }

    private fun stopVpnTunnel() {
        tunnelJob?.cancel()
        tunnelJob = null
        closeTunInterface()
        _vpnStatus.value = VpnStatus(state = VpnState.DISCONNECTED)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun closeTunInterface() {
        try {
            vpnInterface?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing TUN interface", e)
        } finally {
            vpnInterface = null
        }
    }

    /**
     * Called by the Android system when the user revokes VPN permission from system settings
     * or starts another VPN app.
     */
    override fun onRevoke() {
        Log.i(TAG, "VPN permission revoked by system or user")
        stopVpnTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpnTunnel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundWithNotification(contentText: String) {
        val notification = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(contentText: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    private fun buildNotification(contentText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val disconnectIntent = Intent(this, MyVpnService::class.java).apply {
            action = ACTION_DISCONNECT
        }
        val disconnectPendingIntent = PendingIntent.getService(
            this,
            1,
            disconnectIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("MyVPN Active")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Disconnect",
                disconnectPendingIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "VPN Connection Status",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Displays active VPN connection status"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }
}
