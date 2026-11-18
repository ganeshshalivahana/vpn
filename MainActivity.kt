package com.example.myvpn

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

private val BgObsidianTop = Color(0xFF060A12)
private val BgObsidianMid = Color(0xFF0B1324)
private val BgObsidianBottom = Color(0xFF070C17)
private val CardGlassBg = Color(0xFF111A2E)
private val CardGlassBorder = Color(0xFF1F2E4D)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)
private val TextMuted = Color(0xFF64748B)

private val AccentEmerald = Color(0xFF10B981)
private val AccentCyan = Color(0xFF06B6D4)
private val AccentAmber = Color(0xFFF59E0B)
private val AccentCrimson = Color(0xFFEF4444)
private val AccentIndigo = Color(0xFF6366F1)

private val VpnDarkColorScheme = darkColorScheme(
    primary = AccentCyan,
    secondary = AccentEmerald,
    background = BgObsidianTop,
    surface = CardGlassBg,
    onPrimary = Color.Black,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

data class ServerPreset(
    val name: String,
    val region: String,
    val host: String,
    val port: String,
    val dns: String
)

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

        window.statusBarColor = android.graphics.Color.parseColor("#060A12")
        window.navigationBarColor = android.graphics.Color.parseColor("#070C17")

        setContent {
            MaterialTheme(colorScheme = VpnDarkColorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BgObsidianTop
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
    val presets = remember {
        listOf(
            ServerPreset("Private Gateway", "Custom VPS • WireGuard", "203.0.113.10", "51820", "1.1.1.1"),
            ServerPreset("Singapore Edge", "Asia Pacific • Ultra Low Latency", "198.51.100.24", "51820", "1.1.1.1"),
            ServerPreset("Frankfurt Core", "Europe Central • Privacy Shield", "198.51.100.88", "51820", "9.9.9.9"),
            ServerPreset("Mumbai Direct", "India West • High Speed", "203.0.113.55", "51820", "8.8.8.8")
        )
    }

    var selectedPresetIndex by rememberSaveable { mutableIntStateOf(0) }
    var serverHost by rememberSaveable { mutableStateOf(presets[0].host) }
    var serverPortText by rememberSaveable { mutableStateOf(presets[0].port) }
    var clientIp by rememberSaveable { mutableStateOf("10.8.0.2") }
    var dnsServer by rememberSaveable { mutableStateOf(presets[0].dns) }
    var excludedPackage by rememberSaveable { mutableStateOf("") }
    var showAdvancedConfig by rememberSaveable { mutableStateOf(false) }

    val isConnected = status.state == MyVpnService.VpnState.CONNECTED
    val isConnecting = status.state == MyVpnService.VpnState.CONNECTING
    val isError = status.state == MyVpnService.VpnState.ERROR

    val primaryStateColor by animateColorAsState(
        targetValue = when (status.state) {
            MyVpnService.VpnState.CONNECTED -> AccentEmerald
            MyVpnService.VpnState.CONNECTING -> AccentAmber
            MyVpnService.VpnState.ERROR -> AccentCrimson
            MyVpnService.VpnState.DISCONNECTED -> AccentCyan
        },
        animationSpec = tween(500),
        label = "stateColor"
    )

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(BgObsidianTop, BgObsidianMid, BgObsidianBottom)
                )
            )
    ) {
        // Ambient Background Cyber Glow
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryStateColor.copy(alpha = 0.16f),
                        primaryStateColor.copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.34f),
                    radius = size.width * 0.78f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.34f),
                radius = size.width * 0.78f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top App Header Bar
            TopHeaderBar(
                state = status.state,
                accentColor = primaryStateColor
            )

            Spacer(modifier = Modifier.height(26.dp))

            // Interactive Centerpiece Power Shield Orb
            PowerOrbButton(
                state = status.state,
                accentColor = primaryStateColor,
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
                }
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Connection Status Pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(primaryStateColor.copy(alpha = 0.14f))
                    .border(1.dp, primaryStateColor.copy(alpha = 0.45f), RoundedCornerShape(50))
                    .padding(horizontal = 18.dp, vertical = 7.dp)
            ) {
                Text(
                    text = when (status.state) {
                        MyVpnService.VpnState.CONNECTED -> "TUNNEL ENCRYPTED & ACTIVE"
                        MyVpnService.VpnState.CONNECTING -> "HANDSHAKING GATEWAY..."
                        MyVpnService.VpnState.ERROR -> "TUNNEL CONNECTION FAILED"
                        MyVpnService.VpnState.DISCONNECTED -> "TAP SHIELD TO CONNECT"
                    },
                    color = primaryStateColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Monospace Uptime Timer
            Text(
                text = formatDuration(elapsedSeconds),
                color = if (isConnected) TextPrimary else TextMuted,
                fontSize = 38.sp,
                fontWeight = FontWeight.Light,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 2.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "VIRTUAL IP • $clientIp/24   |   DNS • $dnsServer",
                color = TextSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )

            if (isError && !status.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = status.errorMessage,
                    color = AccentCrimson,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentCrimson.copy(alpha = 0.12f))
                        .padding(10.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Live Telemetry Bento Row (Download & Upload)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TelemetryCard(
                    modifier = Modifier.weight(1f),
                    title = "DOWNLOAD",
                    value = formatBytes(status.bytesReceived),
                    accentColor = AccentCyan,
                    isDownlink = true
                )
                TelemetryCard(
                    modifier = Modifier.weight(1f),
                    title = "UPLOAD",
                    value = formatBytes(status.bytesSent),
                    accentColor = AccentEmerald,
                    isDownlink = false
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quick Server Profiles Row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CardGlassBg)
                    .border(1.dp, CardGlassBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "GATEWAY NODE",
                            color = TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = presets[selectedPresetIndex].name,
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$serverHost:$serverPortText  •  ${presets[selectedPresetIndex].region}",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentIndigo.copy(alpha = 0.18f))
                            .border(1.dp, AccentIndigo.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .clickable { showAdvancedConfig = !showAdvancedConfig }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (showAdvancedConfig) "Hide Config" else "Customize",
                            color = Color(0xFFA5B4FC),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Horizontal Node Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEachIndexed { index, preset ->
                        val isSelected = index == selectedPresetIndex
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) primaryStateColor.copy(alpha = 0.2f)
                                    else BgObsidianTop.copy(alpha = 0.65f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) primaryStateColor else CardGlassBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !isConnected && !isConnecting) {
                                    selectedPresetIndex = index
                                    serverHost = preset.host
                                    serverPortText = preset.port
                                    dnsServer = preset.dns
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = preset.name,
                                color = if (isSelected) TextPrimary else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Expandable Advanced Tunnel & Split-Tunneling Drawer
                AnimatedVisibility(visible = showAdvancedConfig) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp)
                    ) {
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentCyan,
                            unfocusedBorderColor = CardGlassBorder,
                            disabledBorderColor = CardGlassBorder.copy(alpha = 0.5f),
                            focusedLabelColor = AccentCyan,
                            unfocusedLabelColor = TextSecondary,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            disabledTextColor = TextMuted,
                            cursorColor = AccentCyan
                        )

                        OutlinedTextField(
                            value = serverHost,
                            onValueChange = { serverHost = it },
                            label = { Text("VPN Server IP / Hostname") },
                            enabled = !isConnected && !isConnecting,
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = serverPortText,
                                onValueChange = { serverPortText = it },
                                label = { Text("UDP Port") },
                                enabled = !isConnected && !isConnecting,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )

                            OutlinedTextField(
                                value = clientIp,
                                onValueChange = { clientIp = it },
                                label = { Text("Tunnel IPv4 (/24)") },
                                enabled = !isConnected && !isConnecting,
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = dnsServer,
                            onValueChange = { dnsServer = it },
                            label = { Text("DNS Resolver") },
                            enabled = !isConnected && !isConnecting,
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = excludedPackage,
                            onValueChange = { excludedPackage = it },
                            label = { Text("Split Tunnel Excluded App Package") },
                            placeholder = { Text("e.g. com.android.chrome", color = TextMuted) },
                            enabled = !isConnected && !isConnecting,
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun TopHeaderBar(
    state: MyVpnService.VpnState,
    accentColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Custom Shield Emblem
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(AccentCyan.copy(alpha = 0.25f), AccentEmerald.copy(alpha = 0.15f))
                        )
                    )
                    .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val w = size.width
                    val h = size.height
                    val shieldPath = Path().apply {
                        moveTo(w * 0.5f, h * 0.08f)
                        lineTo(w * 0.88f, h * 0.24f)
                        lineTo(w * 0.88f, h * 0.55f)
                        cubicTo(w * 0.88f, h * 0.78f, w * 0.5f, h * 0.94f, w * 0.5f, h * 0.94f)
                        cubicTo(w * 0.5f, h * 0.94f, w * 0.12f, h * 0.78f, w * 0.12f, h * 0.55f)
                        lineTo(w * 0.12f, h * 0.24f)
                        close()
                    }
                    drawPath(
                        path = shieldPath,
                        color = accentColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                Text(
                    text = "AETHER VPN",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "WireGuard • Kernel VpnService",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        // Live Connection Dot Badge
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(CardGlassBg)
                .border(1.dp, CardGlassBorder, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = when (state) {
                    MyVpnService.VpnState.CONNECTED -> "PROTECTED"
                    MyVpnService.VpnState.CONNECTING -> "SYNCING"
                    MyVpnService.VpnState.ERROR -> "ALERT"
                    MyVpnService.VpnState.DISCONNECTED -> "STANDBY"
                },
                color = TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        }
    }
}

@Composable
private fun PowerOrbButton(
    state: MyVpnService.VpnState,
    accentColor: Color,
    onClick: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orbPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val sweepRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweepRotation"
    )

    val isActive = state == MyVpnService.VpnState.CONNECTED || state == MyVpnService.VpnState.CONNECTING

    Box(
        modifier = Modifier
            .size(210.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Outer Animated Radar Rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2.6f

            // Outer pulsing halo
            drawCircle(
                color = accentColor.copy(alpha = if (isActive) 0.16f else 0.07f),
                radius = baseRadius * (if (isActive) pulseScale * 1.18f else 1.15f),
                center = center
            )

            // Secondary ring
            drawCircle(
                color = accentColor.copy(alpha = if (isActive) 0.32f else 0.15f),
                radius = baseRadius * (if (isActive) pulseScale else 1.02f),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            // Rotating cyber arc
            drawArc(
                color = accentColor.copy(alpha = 0.75f),
                startAngle = sweepRotation,
                sweepAngle = if (isActive) 110f else 60f,
                useCenter = false,
                topLeft = Offset(center.x - baseRadius * 0.92f, center.y - baseRadius * 0.92f),
                size = Size(baseRadius * 1.84f, baseRadius * 1.84f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Core Tactile Button Sphere
        Box(
            modifier = Modifier
                .size(134.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isActive) 0.35f else 0.18f),
                            CardGlassBg
                        )
                    )
                )
                .border(
                    width = 2.5.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(accentColor, accentColor.copy(alpha = 0.3f))
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Vector Power Icon drawn on Canvas
                Canvas(modifier = Modifier.size(40.dp)) {
                    val strokePx = 3.5.dp.toPx()
                    val radius = size.minDimension * 0.38f
                    val center = Offset(size.width / 2f, size.height / 2f + 2.dp.toPx())

                    // Power circle arc (leaves gap at top)
                    drawArc(
                        color = TextPrimary,
                        startAngle = -55f,
                        sweepAngle = 290f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    // Vertical power stem
                    drawLine(
                        color = accentColor,
                        start = Offset(center.x, center.y - radius * 1.15f),
                        end = Offset(center.x, center.y - radius * 0.15f),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (isActive) "STOP" else "START",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp
                )
            }
        }
    }
}

@Composable
private fun TelemetryCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    accentColor: Color,
    isDownlink: Boolean
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(CardGlassBg)
            .border(1.dp, CardGlassBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(14.dp)) {
                    val w = size.width
                    val h = size.height
                    val stroke = 2.dp.toPx()
                    if (isDownlink) {
                        drawLine(accentColor, Offset(w / 2f, h * 0.15f), Offset(w / 2f, h * 0.85f), stroke, StrokeCap.Round)
                        drawLine(accentColor, Offset(w * 0.2f, h * 0.55f), Offset(w / 2f, h * 0.85f), stroke, StrokeCap.Round)
                        drawLine(accentColor, Offset(w * 0.8f, h * 0.55f), Offset(w / 2f, h * 0.85f), stroke, StrokeCap.Round)
                    } else {
                        drawLine(accentColor, Offset(w / 2f, h * 0.85f), Offset(w / 2f, h * 0.15f), stroke, StrokeCap.Round)
                        drawLine(accentColor, Offset(w * 0.2f, h * 0.45f), Offset(w / 2f, h * 0.15f), stroke, StrokeCap.Round)
                        drawLine(accentColor, Offset(w * 0.8f, h * 0.45f), Offset(w / 2f, h * 0.15f), stroke, StrokeCap.Round)
                    }
                }
            }

            Text(
                text = title,
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = value,
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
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
