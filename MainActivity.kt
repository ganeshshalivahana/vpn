package com.example.myvpn

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Main UI Activity for the Android VPN client using Jetpack Compose.
 *
 * Handles:
 * 1. Requesting system VPN consent via VpnService.prepare().
 * 2. Starting and stopping MyVpnService with user-configured server settings.
 * 3. Observing live connection status, uptime, and upload/download byte counters.
 */
class MainActivity : ComponentActivity() {

    private var pendingStartIntent: Intent? = null

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingStartIntent?.let { startVpnServiceCompat(it) }
        }
        pendingStartIntent = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val vpnStatus by MyVpnService.vpnStatus.collectAsState()

                    VpnDashboardScreen(
                        status = vpnStatus,
                        onConnectRequested = { host, port, clientIp, dns, excludedPkg ->
                            requestVpnPermissionAndConnect(
                                serverHost = host,
                                serverPort = port,
                                clientIp = clientIp,
                                dnsServer = dns,
                                excludedPackage = excludedPkg
                            )
                        },
                        onDisconnectRequested = {
                            val stopIntent = Intent(this, MyVpnService::class.java).apply {
                                action = MyVpnService.ACTION_DISCONNECT
                            }
                            startService(stopIntent)
                        }
                    )
                }
            }
        }
    }

    private fun requestVpnPermissionAndConnect(
        serverHost: String,
        serverPort: Int,
        clientIp: String,
        dnsServer: String,
        excludedPackage: String
    ) {
        val serviceIntent = Intent(this, MyVpnService::class.java).apply {
            action = MyVpnService.ACTION_CONNECT
            putExtra(MyVpnService.EXTRA_SERVER_HOST, serverHost)
            putExtra(MyVpnService.EXTRA_SERVER_PORT, serverPort)
            putExtra(MyVpnService.EXTRA_CLIENT_IP, clientIp)
            putExtra(MyVpnService.EXTRA_DNS_SERVER, dnsServer)
            putExtra(MyVpnService.EXTRA_EXCLUDED_PACKAGE, excludedPackage)
        }

        // Always call VpnService.prepare() before starting the service in case another VPN app
        // took over the active VPN slot since the last session.
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            pendingStartIntent = serviceIntent
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            startVpnServiceCompat(serviceIntent)
        }
    }

    private fun startVpnServiceCompat(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}

@Composable
fun VpnDashboardScreen(
    status: MyVpnService.VpnStatus,
    onConnectRequested: (
        host: String,
        port: Int,
        clientIp: String,
        dns: String,
        excludedPkg: String
    ) -> Unit,
    onDisconnectRequested: () -> Unit
) {
    var serverHost by rememberSaveable { mutableStateOf("203.0.113.10") }
    var serverPortText by rememberSaveable { mutableStateOf("51820") }
    var clientIp by rememberSaveable { mutableStateOf("10.8.0.2") }
    var dnsServer by rememberSaveable { mutableStateOf("1.1.1.1") }
    var excludedPackage by rememberSaveable { mutableStateOf("") }

    val isConnected = status.state == MyVpnService.VpnState.CONNECTED
    val isConnecting = status.state == MyVpnService.VpnState.CONNECTING

    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(status.state, status.connectedSinceEpochMs) {
        if (status.state == MyVpnService.VpnState.CONNECTED && status.connectedSinceEpochMs > 0L) {
            while (true) {
                elapsedSeconds = (System.currentTimeMillis() - status.connectedSinceEpochMs) / 1000L
                delay(1000L)
            }
        } else {
            elapsedSeconds = 0L
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "MyVPN Client",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Android VpnService Tunnel Controller",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Status Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = when (status.state) {
                    MyVpnService.VpnState.CONNECTED -> Color(0xFFE8F5E9)
                    MyVpnService.VpnState.CONNECTING -> Color(0xFFFFF8E1)
                    MyVpnService.VpnState.ERROR -> Color(0xFFFFEBEE)
                    MyVpnService.VpnState.DISCONNECTED -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = status.state.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (status.state) {
                        MyVpnService.VpnState.CONNECTED -> Color(0xFF1B5E20)
                        MyVpnService.VpnState.CONNECTING -> Color(0xFFE65100)
                        MyVpnService.VpnState.ERROR -> Color(0xFFB71C1C)
                        MyVpnService.VpnState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                if (isConnected) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Uptime: ${formatDuration(elapsedSeconds)} | Tunnel IP: ${status.assignedIp}",
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "Uploaded", fontSize = 12.sp)
                            Text(
                                text = formatBytes(status.bytesSent),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "Downloaded", fontSize = 12.sp)
                            Text(
                                text = formatBytes(status.bytesReceived),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }

                status.errorMessage?.let { err ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = err,
                        fontSize = 13.sp,
                        color = Color(0xFFB71C1C)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Configuration Fields
        OutlinedTextField(
            value = serverHost,
            onValueChange = { serverHost = it },
            label = { Text("VPN Server IP / Hostname") },
            enabled = !isConnected && !isConnecting,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = serverPortText,
                onValueChange = { serverPortText = it },
                label = { Text("UDP Port") },
                enabled = !isConnected && !isConnecting,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )

            OutlinedTextField(
                value = clientIp,
                onValueChange = { clientIp = it },
                label = { Text("Tunnel IPv4 (/24)") },
                enabled = !isConnected && !isConnecting,
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = dnsServer,
            onValueChange = { dnsServer = it },
            label = { Text("DNS Server") },
            enabled = !isConnected && !isConnecting,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = excludedPackage,
            onValueChange = { excludedPackage = it },
            label = { Text("Split Tunnel Excluded App Package (Optional)") },
            placeholder = { Text("e.g. com.android.chrome") },
            enabled = !isConnected && !isConnecting,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                if (isConnected || isConnecting) {
                    onDisconnectRequested()
                } else {
                    val port = serverPortText.toIntOrNull() ?: 51820
                    onConnectRequested(
                        serverHost.trim(),
                        port,
                        clientIp.trim(),
                        dnsServer.trim(),
                        excludedPackage.trim()
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isConnected || isConnecting) {
                    Color(0xFFC62828)
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        ) {
            Text(
                text = if (isConnected || isConnecting) "Disconnect VPN" else "Connect VPN",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.2f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

private fun formatDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}
