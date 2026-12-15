package com.example.myvpn

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.net.TrafficStats
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.location.LocationManager
import android.provider.DocumentsContract
import android.provider.Settings
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Palette is restated from the active theme in setContent (SideEffect).
private var Bg by mutableStateOf(Color(0xFF070D1F))
private var Card by mutableStateOf(Color(0xFF141E33))
private var Accent by mutableStateOf(Color(0xFF3DDC97))
private var Dim by mutableStateOf(Color(0xFF8C97B2))
private var OnBg by mutableStateOf(Color.White)
private var Subtle by mutableStateOf(Color(0xFF2A3852))
private var GradTop by mutableStateOf(Color(0xFF0D1B3E))
private var GradBottom by mutableStateOf(Color(0xFF04060D))
private val Warn = Color(0xFFFFB454)
private val Bad = Color(0xFFFF6B6B)

private val AccentChoices = mapOf(
    "emerald" to Color(0xFF3DDC97),
    "cyan" to Color(0xFF22D3EE),
    "violet" to Color(0xFFA78BFA),
    "amber" to Color(0xFFFBBF24),
    "rose" to Color(0xFFFB7185)
)

private enum class Tab { HOME, SERVERS, TOOLS, SETTINGS }

/** Coarse continent boxes (lonMin, latMin, lonMax, latMax) for the dotted world map. */
private val LandBoxes = listOf(
    doubleArrayOf(-168.0, 15.0, -52.0, 72.0),   // North America
    doubleArrayOf(-58.0, 60.0, -20.0, 84.0),    // Greenland
    doubleArrayOf(-80.0, -55.0, -35.0, 12.0),   // South America
    doubleArrayOf(-10.0, 36.0, 45.0, 70.0),     // Europe
    doubleArrayOf(-18.0, -35.0, 52.0, 37.0),    // Africa
    doubleArrayOf(45.0, 8.0, 180.0, 75.0),      // Asia
    doubleArrayOf(92.0, -11.0, 142.0, 21.0),    // SE Asia / Indonesia
    doubleArrayOf(112.0, -48.0, 178.0, -11.0)   // Oceania
)

class MainActivity : FragmentActivity() {

    private lateinit var store: ServerStore
    private lateinit var appSettingsStore: AppSettings
    private var servers by mutableStateOf<List<Server>>(emptyList())
    private var settings by mutableStateOf(AppSettingsData())
    private var history by mutableStateOf<List<HistoryEntry>>(emptyList())
    private var pendingConnect: Server? = null

    // ---- SettingsTab staged-edit state (activity-scoped) ----
    // Hoisted from SettingsTab's remember mirrors so unsaved edits survive tab
    // switches (previously switching tabs silently discarded every staged
    // change). Initialized from persisted settings in onCreate and re-synced
    // only on explicit saves (saveSettingsAndReconnect), never on incidental
    // persistSettings() calls (e.g. lastServerId updates while connecting).
    private var themeMode by mutableStateOf("system")
    private var accent by mutableStateOf("emerald")
    private var dynamicColor by mutableStateOf(true)
    private var autoConnect by mutableStateOf(false)
    private var connectOnBoot by mutableStateOf(false)
    private var confirmDisc by mutableStateOf(false)
    private var appLock by mutableStateOf(false)
    private var autoSwitch by mutableStateOf(true)
    private var dns by mutableStateOf("")
    private var mtuText by mutableStateOf("")
    private var portOverride by mutableStateOf(0)
    private var splitMode by mutableStateOf(SplitMode.OFF)
    private var splitApps by mutableStateOf<Set<String>>(emptySet())
    private var untrustedWifi by mutableStateOf(false)
    private var disconnectTrusted by mutableStateOf(false)
    private var mobileOnly by mutableStateOf(false)
    private var trustedSsids by mutableStateOf<Set<String>>(emptySet())
    private var subsText by mutableStateOf("")
    private var newSubUrl by mutableStateOf("")
    private var webDavUrl by mutableStateOf("")
    private var webDavUser by mutableStateOf("")
    private var webDavPass by mutableStateOf("")
    private var textSizeMode by mutableStateOf("normal")
    private var hapticsEnabled by mutableStateOf(true)
    private var appIconKey by mutableStateOf("default")
    private var openWifiWarn by mutableStateOf(true)
    private var scheduleEnabled by mutableStateOf(false)
    private var scheduleStart by mutableStateOf("09:00")
    private var scheduleEnd by mutableStateOf("17:00")
    private var scheduleDays by mutableStateOf<Set<Int>>(setOf(1, 2, 3, 4, 5))
    private var geofenceEnabled by mutableStateOf(false)
    private var geofenceDiscHome by mutableStateOf(false)
    private var homeLatTxt by mutableStateOf("")
    private var homeLonTxt by mutableStateOf("")
    private var geofenceRadiusTxt by mutableStateOf("250")
    private var webDavAutoBackup by mutableStateOf(false)
    private var backupPass by mutableStateOf("")
    private var updateRepoText by mutableStateOf("ganeshshalivahana/my-vpn-android")
    private var slowdownEnabled by mutableStateOf(true)
    private var dataCapText by mutableStateOf("")
    private var ipv6OnlyState by mutableStateOf(false)
    private var rotateEnabled by mutableStateOf(false)
    private var rotateMinutes by mutableStateOf(60)
    private var captivePortal by mutableStateOf(true)
    private var disableIpv6 by mutableStateOf(false)
    private var driveAutoBackup by mutableStateOf(false)

    /** Re-initializes staged Settings fields from [s] (onCreate + explicit saves). */
    private fun syncSettingsStagedState(s: AppSettingsData) {
        themeMode = s.themeMode
        accent = s.accent
        dynamicColor = s.dynamicColor
        autoConnect = s.autoConnect
        connectOnBoot = s.connectOnBoot
        confirmDisc = s.confirmDisconnect
        appLock = s.appLockEnabled
        autoSwitch = s.autoSwitch
        dns = s.dnsOverride
        mtuText = s.mtu.takeIf { it > 0 }?.toString() ?: ""
        portOverride = s.endpointPortOverride
        splitMode = s.splitMode
        splitApps = s.splitApps
        untrustedWifi = s.autoConnectUntrustedWifi
        disconnectTrusted = s.disconnectOnTrustedWifi
        mobileOnly = s.mobileDataOnly
        trustedSsids = s.trustedSsids
        subsText = s.subscriptions
        newSubUrl = ""
        webDavUrl = s.webDavUrl
        webDavUser = s.webDavUser
        webDavPass = SecurePrefs.get(this, "webdav_password")
        textSizeMode = s.textSizeMode
        hapticsEnabled = s.hapticsEnabled
        appIconKey = s.appIcon
        openWifiWarn = s.openWifiWarning
        scheduleEnabled = s.scheduleEnabled
        scheduleStart = s.scheduleStart
        scheduleEnd = s.scheduleEnd
        scheduleDays = s.scheduleDays.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
            .ifEmpty { setOf(1, 2, 3, 4, 5) }
        geofenceEnabled = s.geofenceEnabled
        geofenceDiscHome = s.geofenceDisconnectHome
        homeLatTxt = s.homeLat
        homeLonTxt = s.homeLon
        geofenceRadiusTxt = s.geofenceRadiusM.toString()
        webDavAutoBackup = s.webDavAutoBackup
        backupPass = SecurePrefs.get(this, "webdav_backup_passphrase")
        updateRepoText = s.updateRepo
        slowdownEnabled = s.slowdownSwitchEnabled
        dataCapText = s.dataCapMb.takeIf { it > 0 }?.toString() ?: ""
        ipv6OnlyState = s.ipv6Only
        rotateEnabled = s.rotateEnabled
        rotateMinutes = s.rotateMinutes
        captivePortal = s.captivePortalHandling
        disableIpv6 = s.disableIpv6
        driveAutoBackup = s.driveAutoBackup
    }

    // UI state (activity-scoped so every tab/dialog can share it)
    private var tab by mutableStateOf(Tab.HOME)
    private var selectedId by mutableStateOf("")
    private var query by mutableStateOf("")
    private var sortMode by mutableStateOf("country") // country | fastest | name
    private var showPaste by mutableStateOf(false)
    private var showUrl by mutableStateOf(false)
    private var confirmDisconnect by mutableStateOf(false)
    private var serverToDelete by mutableStateOf<Server?>(null)
    private var serverToEdit by mutableStateOf<Server?>(null)
    private var serverToShare by mutableStateOf<Server?>(null)
    private var serverForQr by mutableStateOf<Server?>(null)
    private val pingResults = mutableStateMapOf<String, String>()
    private val pingMsResults = mutableStateMapOf<String, Long?>()
    private var ipInfo by mutableStateOf<IpInfo?>(null)
    private var ipLoading by mutableStateOf(false)
    private var ipBeforeConnect: String? = null
    private var quickConnecting by mutableStateOf(false)
    private var freeLoading by mutableStateOf(false)
    private var trafficSamples by mutableStateOf<List<Pair<Long, Long>>>(emptyList())
    private var ratePromptServerId by mutableStateOf<String?>(null)
    private var ratePromptServerName by mutableStateOf("")
    private var bestSpeedRunning by mutableStateOf(false)
    private var portalDetectedAt = 0L
    private var pendingPortalReconnect = false
    private var showConfetti by mutableStateOf(false)
    private var showPanicDialog by mutableStateOf(false)
    private var networkPromptSsid by mutableStateOf<String?>(null)
    private var homeEditMode by mutableStateOf(false)
    private var lastAppliedSsid: String? = null
    private var pendingSetupData: String? = null
    private var shareSetupText by mutableStateOf<String?>(null)
    private var refreshingSubs by mutableStateOf(false)
    private var pingAllLoading by mutableStateOf(false)
    private var webDavBusy by mutableStateOf(false)
    private var unlocked by mutableStateOf(true)
    private var showPassphrase by mutableStateOf(false)
    private var passPurpose by mutableStateOf("") // exportEnc | importEnc | webdavUp | webdavDown
    private var pendingEncImportUri: Uri? = null
    private var pendingExportPassphrase: String? = null
    private var autoSwitchAttempts = 0
    private var switchedForSince = 0L
    private var lastNetKey: String? = null
    // v2.3 state
    private var scores by mutableStateOf<Map<String, ServerScoreStore.Stats>>(emptyMap())
    private val serverGeo = mutableStateMapOf<String, GeoPoint?>()
    private var clipboardOffer by mutableStateOf<String?>(null)
    private var lastClipboardText: String? = null
    private var folderOffer by mutableStateOf<List<Pair<String, Uri>>>(emptyList())
    private var updateInfo by mutableStateOf<UpdateInfo?>(null)
    private var showWhatsNew by mutableStateOf(false)
    private var onboardingPage by mutableStateOf(0)
    private var scoredSuccessSince = 0L
    private var serverToDetails by mutableStateOf<Server?>(null)
    private var serverToOverride by mutableStateOf<Server?>(null)
    private var serverToRawEdit by mutableStateOf<Server?>(null)

    private val vpnPermission = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val s = pendingConnect
        pendingConnect = null
        if (result.resultCode == Activity.RESULT_OK && s != null) VpnManager.connect(this, s)
    }

    private val notifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { proceedConnect() }

    private val importFiles = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) importUris(uris) }

    private val importQrImage = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) importQrImage(uri) }

    private val importBackup = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) importBackup(uri) }

    private val exportBackup = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) exportBackup(uri) }

    private val exportEnc = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) exportEncrypted(uri) }

    private val importEnc = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) { pendingEncImportUri = uri; passPurpose = "importEnc"; showPassphrase = true } }

    private val netPerm = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { evaluateNetworkRules(force = true) }

    private val qrScan = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val text = result.data?.getStringExtra(QrScanActivity.EXTRA_CONFIG)
            if (!text.isNullOrBlank()) addScannedConfig(text)
        }
    }

    private val treePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val granted = try {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                true
            } catch (e: Exception) {
                AppLog.add("FolderWatch", "persistable permission failed: ${e.localizedMessage}")
                false
            }
            if (granted) {
                persistSettings(settings.copy(downloadsTreeUri = uri.toString()))
                toast("Watching this folder for new .conf files")
                checkDownloadsFolder()
            } else {
                toast("Couldn't get lasting access to that folder — pick it again or choose Downloads")
            }
        }
    }

    private val profileExport = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                val ok = try {
                    contentResolver.openOutputStream(uri, "wt")?.use {
                        it.write(settingsProfileJson().toByteArray())
                    }
                    true
                } catch (e: Exception) {
                    AppLog.add("Profile", "export failed: ${e.localizedMessage}")
                    false
                }
                withContext(Dispatchers.Main) {
                    toast(if (ok) "Settings profile exported (no private keys)" else "Profile export failed")
                }
            }
        }
    }

    private val profileImport = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                val ok = try {
                    val text = contentResolver.openInputStream(uri)?.use { it.readBounded(2 * 1024 * 1024) }
                        ?.decodeToString()
                    text != null && applySettingsProfile(text)
                } catch (e: Exception) {
                    AppLog.add("Profile", "import failed: ${e.localizedMessage}")
                    false
                }
                withContext(Dispatchers.Main) {
                    if (ok) {
                        toast("Settings profile imported")
                        recreate()
                    } else {
                        toast("Couldn't import that profile (not a MyVPN settings file?)")
                    }
                }
            }
        }
    }

    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = evaluateNetworkRules()
        override fun onCapabilitiesChanged(network: Network, caps: android.net.NetworkCapabilities) =
            evaluateNetworkRules()
        override fun onLost(network: Network) = evaluateNetworkRules()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ServerStore(this)
        appSettingsStore = AppSettings(this)
        settings = appSettingsStore.load()
        syncSettingsStagedState(settings)
        servers = store.load()
        history = appSettingsStore.loadHistory()
        scores = ServerScoreStore.loadAll(this)
        selectedId = settings.lastServerId
        if (settings.appLockEnabled) unlocked = false
        VpnManager.sync(this)
        SubscriptionRefresher.enqueuePeriodic(this)
        PeriodicJobs.enqueueAll(this)

        setContent {
            val ctx = LocalContext.current
            val s = settings
            val dark = when (s.themeMode) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            val accentColor = AccentChoices[s.accent] ?: AccentChoices.getValue("emerald")
            val dynamicScheme = if (s.dynamicColor && Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            } else null
            val scheme = dynamicScheme ?: if (dark) {
                darkColorScheme(primary = accentColor, background = Color(0xFF070D1F), surface = Color(0xFF111A2E))
            } else {
                lightColorScheme(primary = accentColor, background = Color(0xFFF2F5FC), surface = Color.White)
            }
            SideEffect {
                Bg = scheme.background
                Card = scheme.surface
                Accent = if (s.dynamicColor && Build.VERSION.SDK_INT >= 31) scheme.primary else accentColor
                OnBg = scheme.onBackground
                Dim = if (dark) Color(0xFF93A4C4) else Color(0xFF5B6B8C)
                Subtle = if (dark) Color(0xFF2A3852) else Color(0xFFD7DEED)
                GradTop = if (dark) Color(0xFF0D1B3E) else Color(0xFFDCE8FF)
                GradBottom = if (dark) Color(0xFF04060D) else Color(0xFFF7FAFF)
            }
            val baseDensity = LocalDensity.current
            val fontScale = when (s.textSizeMode) {
                "large" -> 1.15f
                "xlarge" -> 1.3f
                else -> 1f
            }
            MaterialTheme(colorScheme = scheme) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * fontScale)
                ) {
                    Box(
                        Modifier.fillMaxSize()
                            .background(Brush.verticalGradient(listOf(GradTop, Bg, GradBottom)))
                    ) {
                        Screen()
                    }
                }
            }
        }

        if (settings.autoConnect) {
            servers.firstOrNull { it.id == settings.lastServerId }?.let { startConnect(it, false) }
        }
        // Stale subscription refresh (24h) without blocking launch.
        val subs = settings.subscriptions.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (subs.isNotEmpty() && System.currentTimeMillis() - settings.lastSubscriptionRefresh > 24L * 3600_000) {
            refreshSubscriptions(manual = false)
        }
        refreshIp()
        // Built-in free servers: load when the list is empty, and reload when
        // stale WARP-only built-ins are still present (they always exit near
        // the user, so their country labels are misleading; the refresh
        // replaces them with real-exit servers).
        val hasStaleWarpBuiltins = servers.any { it.source == FreeWireGuardServers.SOURCE_TAG }
        if (hasStaleWarpBuiltins ||
            (servers.isEmpty() && SecurePrefs.get(this, "free_servers_loaded").isBlank())
        ) {
            loadFreeServers(manual = false)
        }
        // What's-new (only on real upgrades) + silent update check.
        val seenVer = settings.lastSeenVersion
        if (seenVer.isBlank()) {
            persistSettings(settings.copy(lastSeenVersion = BuildConfig.VERSION_NAME))
        } else if (seenVer != BuildConfig.VERSION_NAME) {
            showWhatsNew = true
        }
        checkForUpdates(manual = false)
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (unlocked && settings.onboardingDone) {
            checkClipboard()
            checkDownloadsFolder()
        }
        checkDataCap()
    }

    override fun onStart() {
        super.onStart()
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val request = NetworkRequest.Builder()
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
                .build()
            cm.registerNetworkCallback(request, netCallback)
        } catch (_: Exception) {
        }
    }

    override fun onStop() {
        try {
            (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(netCallback)
        } catch (_: Exception) {
        }
        if (settings.appLockEnabled) unlocked = false
        super.onStop()
    }

    // ---------- helpers ----------

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun persistServers() = store.save(servers)

    private fun persistSettings(d: AppSettingsData) {
        settings = d
        appSettingsStore.save(d)
    }

    private fun uniqueServerName(baseRaw: String): String {
        var base = baseRaw.substringBeforeLast('.').trim()
        if (base.isBlank()) base = "Server"
        val taken = servers.map { it.name }.toSet()
        var candidate = base
        var i = 2
        while (candidate in taken) {
            candidate = "$base ($i)"
            i++
        }
        return candidate
    }

    /** Adds one server on the main thread; returns false (with toast) on duplicate/invalid. */
    private fun addImportedServer(name: String, country: String, configText: String): Boolean {
        if (servers.any { it.config.trim() == configText.trim() }) {
            toast("Duplicate server skipped: $name")
            return false
        }
        return try {
            val s = ServerStore.create(uniqueServerName(name), country, configText)
            servers = servers + s
            persistServers()
            AppLog.add("Import", "added server $name")
            true
        } catch (e: Exception) {
            toast("Invalid config for $name: ${e.localizedMessage}")
            false
        }
    }

    private fun addScannedConfig(text: String) {
        if (addImportedServer("Scanned QR", "ZZ", text)) toast("Imported scanned server")
    }

    private fun refreshIp() {
        if (ipLoading) return
        ipLoading = true
        lifecycleScope.launch {
            val info = IpInfoFetcher.fetch()
            ipInfo = info
            if (info != null) IpTimeline.record(this@MainActivity, info)
            ipLoading = false
            AppLog.add("IP", if (info != null) "public IP ${info.ip} (${info.locationText})" else "IP lookup failed")
        }
    }

    private fun loadFreeServers(manual: Boolean) {
        if (freeLoading) return
        freeLoading = true
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val added = FreeWireGuardServers.load(this@MainActivity)
                SecurePrefs.put(this@MainActivity, "free_servers_loaded", "1")
                withContext(Dispatchers.Main) {
                    freeLoading = false
                    servers = store.load()
                    if (manual) {
                        toast(if (added > 0) "Loaded $added free servers" else "No free servers available right now")
                    }
                    AppLog.add("FreeServers", "auto/manual load -> $added")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    freeLoading = false
                    if (manual) toast("Couldn't load free servers: ${e.localizedMessage}")
                }
                AppLog.add("FreeServers", "load failed: ${e.localizedMessage}")
            }
        }
    }

    // ---------- connect / disconnect ----------

    private fun effectiveConfig(s: Server): Server = EffectiveConfig.applyWith(s, settings)

    private fun startConnect(server: Server, requestNotification: Boolean = true, isAutoSwitch: Boolean = false) {
        if (settings.mobileDataOnly) {
            val net = NetworkRules.current(this)
            if (net.isWifi && !NetworkRules.isTrusted(net, settings)) {
                toast("Mobile-data-only mode is ON — turn it off in Settings to connect on Wi-Fi")
                return
            }
        }
        val eff = try {
            effectiveConfig(server).also { ServerStore.validate(it.config) }
        } catch (e: Exception) {
            toast("Invalid config/settings: ${e.localizedMessage}")
            AppLog.add("VPN", "invalid effective config for ${server.name}: ${e.localizedMessage}")
            return
        }
        // Single-flight: a connect is already suspended in the notification/VPN
        // consent flow. A second request (double-tap, network callback, deep
        // link) must not silently replace the pending target — the consent
        // callback would then connect the wrong server.
        val alreadyPending = pendingConnect
        if (alreadyPending != null && alreadyPending.id != eff.id) {
            AppLog.add(
                "VPN",
                "connect to ${server.name} ignored — ${alreadyPending.name} already pending consent"
            )
            return
        }
        pendingConnect = eff
        ipBeforeConnect = ipInfo?.ip
        if (!isAutoSwitch) {
            autoSwitchAttempts = 0
            switchedForSince = 0L
        }
        val recent = (listOf(server.id) + settings.recentServerIds.split(",").map { it.trim() })
            .distinct().take(8).joinToString(",")
        persistSettings(
            settings.copy(
                lastServerId = server.id, lastServerName = server.name, recentServerIds = recent
            )
        )
        appSettingsStore.touchRecent(server.id)
        AppLog.add("VPN", "connect requested: ${server.name}")
        if (requestNotification && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            proceedConnect()
        }
    }

    private fun proceedConnect() {
        val s = pendingConnect ?: return
        val prepare = VpnService.prepare(this)
        if (prepare != null) {
            vpnPermission.launch(prepare)
        } else {
            pendingConnect = null
            VpnManager.connect(this, s)
        }
    }

    private fun removeServer(s: Server) {
        servers = servers.filter { it.id != s.id }
        persistServers()
        if (settings.lastServerId == s.id) {
            persistSettings(settings.copy(lastServerId = "", lastServerName = ""))
        }
        if (selectedId == s.id) selectedId = ""
        AppLog.add("Server", "deleted ${s.name}")
    }

    // ---------- ping / quick connect ----------

    private suspend fun pingAllMs(list: List<Server>): Map<String, Long?> = coroutineScope {
        val semaphore = Semaphore(8)
        val results = list.map { s ->
            async(Dispatchers.IO) {
                semaphore.withPermit { s.id to ServerStore.pingMs(s.config) }
            }
        }.awaitAll().toMap()
        ServerScoreStore.recordPings(this@MainActivity, results)
        if (results.values.any { it != null }) scores = ServerScoreStore.loadAll(this@MainActivity)
        results
    }

    private fun pingServer(s: Server) {
        pingResults[s.id] = "…"
        lifecycleScope.launch {
            val ms = ServerStore.pingMs(s.config)
            if (ms != null) {
                ServerScoreStore.recordPing(this@MainActivity, s.id, ms)
                scores = ServerScoreStore.loadAll(this@MainActivity)
            }
            pingMsResults[s.id] = ms
            pingResults[s.id] = ms?.let { "$it ms" } ?: "timeout"
        }
    }

    private fun isBatteryLow(): Boolean {
        return try {
            val bm = getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
            val pct = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val charging = bm.isCharging
            pct in 1..15 && !charging
        } catch (e: Exception) {
            false
        }
    }

    private fun pingAllServers(list: List<Server>) {
        if (list.isEmpty() || pingAllLoading) return
        if (isBatteryLow()) {
            toast("Battery low — ping skipped to save power")
            return
        }
        pingAllLoading = true
        list.forEach { pingResults[it.id] = "…" }
        lifecycleScope.launch {
            try {
                val results = pingAllMs(list)
                results.forEach { (id, ms) ->
                    pingMsResults[id] = ms
                    pingResults[id] = ms?.let { "$it ms" } ?: "timeout"
                }
                AppLog.add("Ping", "pinged ${list.size} server(s)")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.add("Ping", "ping-all failed: ${e.localizedMessage}")
            } finally {
                pingAllLoading = false
            }
        }
    }

    private fun quickConnect() {
        if (quickConnecting || servers.isEmpty()) return
        if (isBatteryLow()) {
            val fallback = servers.firstOrNull { it.id == selectedId }
                ?: servers.firstOrNull { it.id == settings.lastServerId }
                ?: servers.firstOrNull() ?: return
            toast("Battery low — connecting to ${fallback.name} without pinging")
            selectedId = fallback.id
            startConnect(fallback)
            return
        }
        quickConnecting = true
        lifecycleScope.launch {
            try {
                val results = pingAllMs(servers)
                results.forEach { (id, ms) ->
                    pingMsResults[id] = ms
                    pingResults[id] = ms?.let { "$it ms" } ?: "timeout"
                }
                val best = results.entries.filter { it.value != null }
                    .minByOrNull { (id, ms) -> ServerScoreStore.score(scores[id], ms) }
                    ?.let { (id, _) -> servers.firstOrNull { it.id == id } }
                if (best != null) {
                    selectedId = best.id
                    toast("Fastest server: ${best.name} (${results[best.id]} ms)")
                    AppLog.add("QuickConnect", "picked ${best.name} at ${results[best.id]} ms (score-aware)")
                    startConnect(best)
                } else {
                    // Servers may have changed while pinging (delete/wipe mid-flight).
                    val fallback = servers.firstOrNull { it.id == selectedId }
                        ?: servers.firstOrNull { it.id == settings.lastServerId }
                        ?: servers.firstOrNull()
                    if (fallback == null) return@launch
                    toast("No server responded to ping — connecting to ${fallback.name}")
                    selectedId = fallback.id
                    startConnect(fallback)
                }
            } finally {
                quickConnecting = false
            }
        }
    }

    // ---------- network rules ----------

    private fun evaluateNetworkRules(force: Boolean = false) {
        // Network callbacks can arrive on a binder thread; hop to main.
        HandlerMain.post {
            if (!unlocked || ::store.isInitialized.not()) return@post
            val net = NetworkRules.current(this)
            val key = "${net.isWifi}|${net.isMobile}|${net.ssid}|${net.security}|${net.validated}"
            if (!force && key == lastNetKey) return@post
            lastNetKey = key
            val st = VpnManager.status.value
            val trusted = NetworkRules.isTrusted(net, settings)
            AppLog.add("NetRules", "state wifi=${net.isWifi} mobile=${net.isMobile} ssid=${net.ssid ?: "unknown"} security=${net.security} validated=${net.validated} trusted=$trusted")

            // Captive portal: sustained unvalidated Wi-Fi -> drop tunnel so the login page can load,
            // then reconnect once validation returns.
            if (settings.captivePortalHandling && net.isWifi && !net.validated) {
                if (portalDetectedAt == 0L) {
                    portalDetectedAt = System.currentTimeMillis()
                    // Lifecycle-bound delayed re-check (a Handler.postDelayed would
                    // fire even after this Activity is destroyed).
                    lifecycleScope.launch {
                        delay(9_000)
                        if (!isFinishing && !isDestroyed) evaluateNetworkRules(force = true)
                    }
                    return@post
                }
                if (System.currentTimeMillis() - portalDetectedAt < 8_000) return@post
                if (st.state == VpnManager.State.CONNECTED) {
                    pendingPortalReconnect = true
                    VpnManager.disconnect(this)
                    toast("Captive portal detected — disconnected so you can sign in")
                    AppLog.add("NetRules", "captive portal: disconnected, will reconnect after login")
                }
                return@post
            }
            if (net.validated && portalDetectedAt != 0L) {
                portalDetectedAt = 0L
                if (pendingPortalReconnect && st.state == VpnManager.State.DISCONNECTED) {
                    pendingPortalReconnect = false
                    servers.firstOrNull { it.id == settings.lastServerId }?.let { server ->
                        AppLog.add("NetRules", "portal login complete — reconnecting ${server.name}")
                        startConnect(server, requestNotification = false)
                        return@post
                    }
                }
            }
            // Per-network profile: auto-apply the profile bound to this SSID (once per join).
            val ssidNow = net.ssid
            if (net.isWifi && ssidNow != null) {
                val prof = ProfileStore.load(this).firstOrNull { it.ssid == ssidNow }
                if (prof != null && lastAppliedSsid != ssidNow) {
                    lastAppliedSsid = ssidNow
                    AppLog.add("NetRules", "applying profile '${prof.name}' for $ssidNow")
                    toast("Applying profile '${prof.name}'")
                    applyProfile(prof)
                    return@post
                }
                // Remember-network prompt for unknown SSIDs.
                if (ssidNow !in settings.knownNetworks && ssidNow !in settings.trustedSsids &&
                    ssidNow !in settings.alwaysVpnSsids && settings.onboardingDone
                ) {
                    networkPromptSsid = ssidNow
                } else if (networkPromptSsid == ssidNow) {
                    networkPromptSsid = null
                }
            } else if (!net.isWifi) {
                lastAppliedSsid = null
                networkPromptSsid = null
            }
            when {
                net.isWifi && trusted && settings.disconnectOnTrustedWifi &&
                    st.state == VpnManager.State.CONNECTED -> {
                    VpnManager.disconnect(this)
                    toast("Trusted Wi-Fi — disconnected")
                }
                st.state == VpnManager.State.ERROR && settings.lastServerId.isNotBlank() -> {
                    // Seamless switching: tunnel errored around a network change — redial same server.
                    servers.firstOrNull { it.id == settings.lastServerId }?.let { server ->
                        AppLog.add("NetRules", "tunnel error after network change — redialing ${server.name}")
                        startConnect(server, requestNotification = false)
                    }
                }
                net.isWifi && !trusted && (settings.autoConnectUntrustedWifi ||
                    (net.ssid != null && net.ssid in settings.alwaysVpnSsids)) &&
                    st.state == VpnManager.State.DISCONNECTED -> {
                    servers.firstOrNull { it.id == settings.lastServerId }?.let { server ->
                        AppLog.add("NetRules", "untrusted Wi-Fi: auto-connecting ${server.name}")
                        startConnect(server, requestNotification = false)
                    }
                }
                net.isWifi && !trusted && net.security == "open" && settings.openWifiWarning &&
                    st.state != VpnManager.State.CONNECTED -> {
                    toast("⚠ Open Wi-Fi detected — connect MyVPN to stay protected")
                    AppLog.add("NetRules", "open Wi-Fi warning shown")
                }
            }
        }
    }

    private object HandlerMain {
        private val handler = android.os.Handler(android.os.Looper.getMainLooper())
        fun post(block: () -> Unit) = handler.post(block)
    }

    // ---------- subscriptions ----------

    private fun refreshSubscriptions(manual: Boolean) {
        if (refreshingSubs) return
        val urls = settings.subscriptions.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (urls.isEmpty()) {
            if (manual) toast("No subscription URLs yet — add one in Settings")
            return
        }
        refreshingSubs = true
        lifecycleScope.launch(Dispatchers.IO) {
            var total = 0
            var errors = 0
            for (url in urls) {
                try {
                    total += SubscriptionRefresher.refresh(this@MainActivity, url)
                } catch (e: Exception) {
                    errors++
                    AppLog.add("Subscription", "refresh failed $url: ${e.localizedMessage}")
                }
            }
            withContext(Dispatchers.Main) {
                refreshingSubs = false
                servers = store.load()
                settings = appSettingsStore.load()
                if (manual) {
                    toast(
                        "Subscriptions refreshed: $total server(s)" +
                            if (errors > 0) ", $errors failed" else ""
                    )
                }
            }
        }
    }

    // ---------- app lock ----------

    private fun authenticate() {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                unlocked = true
                // Replay any intent deferred while locked (share/VIEW/panic).
                val pending = pendingLockedIntent
                pendingLockedIntent = null
                if (pending != null) handleIncomingIntent(pending)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                AppLog.add("AppLock", "auth error $errorCode: $errString")
                if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_USER_CANCELED
                ) {
                    toast(errString.toString())
                }
            }
        }
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this), callback
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock MyVPN")
            .setSubtitle("Confirm it's you to access your VPN configs")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        try {
            prompt.authenticate(info)
        } catch (e: Exception) {
            toast("Biometric unlock unavailable: ${e.localizedMessage}")
        }
    }

    private fun biometricStatus(): Int =
        BiometricManager.from(this).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )

    // ---------- import: files / zip ----------

    private fun importUris(uris: List<Uri>) {
        lifecycleScope.launch(Dispatchers.IO) {
            var ok = 0
            var dup = 0
            var failed = 0
            val fresh = mutableListOf<Server>()
            val seen = servers.map { it.config.trim() }.toMutableSet()
            val takenNames = servers.map { it.name }.toMutableSet()
            for (uri in uris) {
                try {
                    val bytes = contentResolver.openInputStream(uri)?.use { it.readBounded(10 * 1024 * 1024) }
                        ?: throw IOException("Cannot open file")
                    for ((name, text) in decodeImport(bytes, displayName(uri))) {
                        val trimmed = text.trim()
                        if (trimmed in seen) {
                            dup++
                            continue
                        }
                        var base = name.substringBeforeLast('.').trim()
                        if (base.isBlank()) base = "Server"
                        var candidate = base
                        var i = 2
                        while (candidate in takenNames) {
                            candidate = "$base ($i)"
                            i++
                        }
                        takenNames += candidate
                        fresh += ServerStore.create(candidate, Countries.fromFileName(name), text)
                        seen += trimmed
                        ok++
                    }
                } catch (e: Exception) {
                    failed++
                }
            }
            withContext(Dispatchers.Main) {
                if (fresh.isNotEmpty()) {
                    servers = servers + fresh
                    persistServers()
                }
                AppLog.add("Import", "files: ok=$ok dup=$dup failed=$failed")
                toast(
                    "Imported $ok server(s)" +
                        if (dup > 0) ", $dup duplicate(s)" else "" +
                        if (failed > 0) ", $failed invalid" else ""
                )
            }
        }
    }

    /** Reads at most [maxBytes]; throws instead of OOM-ing on oversized/hostile inputs. */
    private fun java.io.InputStream.readBounded(maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw IOException("File too large (max ${maxBytes / (1024 * 1024)} MB)")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun decodeImport(bytes: ByteArray, fileName: String): List<Pair<String, String>> {
        val isZip = bytes.size > 4 && bytes[0].toInt() == 0x50 && bytes[1].toInt() == 0x4B
        if (!isZip) return listOf(fileName to bytes.decodeToString())
        val out = mutableListOf<Pair<String, String>>()
        var entryCount = 0
        var totalBytes = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entryCount++
                    if (entryCount > 200) throw IOException("Too many files in zip (max 200)")
                    // Per-entry + total caps stop zip bombs.
                    val data = zip.readBounded(2 * 1024 * 1024)
                    totalBytes += data.size
                    if (totalBytes > 20 * 1024 * 1024) throw IOException("Zip contents too large")
                    val entryName = entry.name.substringAfterLast('/')
                    if (entryName.endsWith(".conf", ignoreCase = true) ||
                        entryName.endsWith(".txt", ignoreCase = true) ||
                        entryName.endsWith(".config", ignoreCase = true)
                    ) {
                        out += entryName to data.decodeToString()
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (out.isEmpty()) throw IOException("No .conf files found in zip")
        return out
    }

    private fun displayName(uri: Uri): String =
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (i >= 0 && c.moveToFirst()) c.getString(i) else null
        } ?: "server.conf"

    // ---------- import: URL ----------

    private fun importFromUrl(urlStr: String, onDone: (String?) -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) {
            var error: String? = null
            var parsed: Pair<String, String>? = null
            try {
                val url = urlStr.trim()
                val data = HttpFetch.getHttps(url, 1_000_000).toByteArray()
                val seg = java.net.URL(url).path.substringAfterLast('/').ifBlank { "server.conf" }
                parsed = seg to data.decodeToString()
            } catch (e: Exception) {
                error = e.localizedMessage ?: e.toString()
            }
            withContext(Dispatchers.Main) {
                if (error == null && parsed != null) {
                    val texts = SubscriptionParser.splitConfigs(parsed!!.second)
                    if (texts.size > 1) {
                        var added = 0
                        texts.forEachIndexed { i, t ->
                            val base = parsed!!.first.substringBeforeLast('.')
                            if (addImportedServer("$base ${i + 1}", Countries.fromFileName(parsed!!.first), t)) added++
                        }
                        if (added > 0) toast("Imported $added server(s) from URL")
                    } else if (addImportedServer(parsed!!.first, Countries.fromFileName(parsed!!.first), parsed!!.second)) {
                        toast("Imported from URL")
                    }
                }
                onDone(error)
            }
        }
    }

    // ---------- import: QR from image / backup ----------

    private fun importQrImage(uri: Uri) {
        // Decode + scan OFF the main thread, with bounds sampling so a huge
        // photo cannot OOM/ANR the UI (previously a full decode on Main).
        lifecycleScope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                    if (maxDim <= 0) return@withContext null
                    var sample = 1
                    while (maxDim / sample > 2000) sample *= 2
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bitmap = contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    } ?: return@withContext null
                    val scanner = BarcodeScanning.getClient()
                    try {
                        val image = InputImage.fromBitmap(bitmap, 0)
                        com.google.android.gms.tasks.Tasks.await(scanner.process(image))
                            .firstOrNull()?.rawValue
                    } finally {
                        scanner.close()
                    }
                }
                if (raw.isNullOrBlank()) toast("No QR code found in that image")
                else addScannedConfig(raw)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                toast("That image is too large to scan")
            } catch (e: Exception) {
                toast("Could not read that image: ${e.localizedMessage}")
            }
        }
    }

    private fun importBackup(uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val text = contentResolver.openInputStream(uri)?.use { it.readBounded(8 * 1024 * 1024) }
                    ?.decodeToString() ?: throw IOException("Cannot open file")
                val imported = WebDavSync.mergeBackupJson(this@MainActivity, text)
                withContext(Dispatchers.Main) {
                    servers = store.load()
                    toast("Imported $imported backup server(s)")
                    AppLog.add("Backup", "plain import: $imported server(s)")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast("Backup import failed: ${e.localizedMessage}") }
            }
        }
    }

    private fun exportBackup(uri: Uri) {
        lifecycleScope.launch(Dispatchers.IO) {
            val result = try {
                contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    out.write(WebDavSync.backupJson(servers).toByteArray())
                } ?: throw IOException("Cannot open destination")
                null
            } catch (e: Exception) {
                e.localizedMessage ?: e.toString()
            }
            withContext(Dispatchers.Main) {
                toast(if (result == null) "Backup exported (${servers.size} server(s))" else "Export failed: $result")
            }
        }
    }

    private fun exportEncrypted(uri: Uri) {
        val pass = pendingExportPassphrase
        pendingExportPassphrase = null
        if (pass == null) return
        lifecycleScope.launch(Dispatchers.IO) {
            val result = try {
                val envelope = EncryptedBackup.encrypt(WebDavSync.backupJson(servers), pass)
                contentResolver.openOutputStream(uri, "wt")?.use { it.write(envelope.toByteArray()) }
                    ?: throw IOException("Cannot open destination")
                null
            } catch (e: Exception) {
                e.localizedMessage ?: e.toString()
            }
            withContext(Dispatchers.Main) {
                toast(if (result == null) "Encrypted backup exported (${servers.size} server(s))" else "Export failed: $result")
                AppLog.add("Backup", "encrypted export result=$result")
            }
        }
    }

    private fun importEncrypted(uri: Uri, passphrase: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val envelope = contentResolver.openInputStream(uri)?.use { it.readBounded(8 * 1024 * 1024) }
                    ?.decodeToString() ?: throw IOException("Cannot open file")
                val plain = EncryptedBackup.decrypt(envelope, passphrase)
                val imported = WebDavSync.mergeBackupJson(this@MainActivity, plain)
                withContext(Dispatchers.Main) {
                    servers = store.load()
                    toast("Imported $imported server(s) from encrypted backup")
                    AppLog.add("Backup", "encrypted import: $imported server(s)")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    toast("Encrypted import failed: ${e.localizedMessage} (wrong passphrase?)")
                }
            }
        }
    }

    private fun onPassphraseConfirmed(passphrase: String) {
        val purpose = passPurpose
        showPassphrase = false
        passPurpose = ""
        when (purpose) {
            "exportEnc" -> {
                pendingExportPassphrase = passphrase
                exportEnc.launch("myvpn-backup.enc.json")
            }
            "importEnc" -> {
                val uri = pendingEncImportUri
                pendingEncImportUri = null
                if (uri != null) importEncrypted(uri, passphrase)
            }
            "shareSetup" -> {
                val link = createSetupLink(passphrase)
                if (link != null) shareSetupText = link
                else toast("Couldn't create setup link (too much data?)")
            }
            "importSetup" -> {
                val data = pendingSetupData
                pendingSetupData = null
                if (data != null) importSetupLink(data, passphrase)
            }
            "webdavUp" -> {
                webDavBusy = true
                lifecycleScope.launch {
                    try {
                        val err = WebDavSync.upload(this@MainActivity, passphrase)
                        toast(if (err == null) "Encrypted backup uploaded to WebDAV" else "WebDAV upload failed: $err")
                        AppLog.add("WebDAV", "upload error=$err")
                    } finally {
                        webDavBusy = false
                    }
                }
            }
            "webdavDown" -> {
                webDavBusy = true
                lifecycleScope.launch {
                    try {
                        val (count, err) = WebDavSync.download(this@MainActivity, passphrase)
                        if (count > 0) servers = store.load()
                        toast(
                            if (err == null) "Downloaded backup: $count new server(s)"
                            else "WebDAV download failed: $err"
                        )
                        AppLog.add("WebDAV", "download imported=$count error=$err")
                    } finally {
                        webDavBusy = false
                    }
                }
            }
        }
    }

    private fun shareServer(s: Server) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, s.name)
            putExtra(Intent.EXTRA_TEXT, s.config)
        }
        startActivity(Intent.createChooser(intent, "Share WireGuard config"))
    }

    /** Clipboard data flagged sensitive (Android 13+ hides it in previews/history). */
    private fun sensitiveClip(label: String, text: String): android.content.ClipData {
        val clip = android.content.ClipData.newPlainText(label, text)
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                val extras = android.os.PersistableBundle()
                extras.putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                clip.description.setExtras(extras)
            } catch (_: Exception) {
            }
        }
        return clip
    }

    private fun shareText(subject: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, subject))
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            toast("Could not open link: ${e.localizedMessage}")
        }
    }

    private fun openVpnSettings() {
        try {
            startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
        } catch (e: Exception) {
            try {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {
                toast("Could not open VPN settings")
            }
        }
    }

    private fun saveSettingsAndReconnect(newData: AppSettingsData) {
        persistSettings(newData)
        // Keep staged Settings fields in sync with what was just saved (also
        // covers profile applies, which build newData from current settings).
        syncSettingsStagedState(newData)
        SubscriptionRefresher.enqueuePeriodic(this)
        PeriodicJobs.enqueueAll(this)
        lastNetKey = null
        evaluateNetworkRules(force = true)
        val status = VpnManager.status.value
        val current = servers.firstOrNull { it.id == status.serverId }
        if (status.state == VpnManager.State.CONNECTED && current != null &&
            settings.appLockEnabled == newData.appLockEnabled
        ) {
            startConnect(current, requestNotification = false)
            toast("Reconnecting with new settings")
        } else {
            toast("Settings saved")
        }
        if (newData.appLockEnabled) unlocked = true
        AppLog.add("Settings", "saved")
    }

    // ---------- incoming intents / deep links ----------

    private var pendingLockedIntent: Intent? = null

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null || !::store.isInitialized) return
        // App Lock gate: share/VIEW imports and the panic extra must not act
        // while locked (any app could otherwise plant a server or pop the
        // wipe dialog behind the biometric prompt). Stash and replay on unlock.
        if (settings.appLockEnabled && !unlocked) {
            pendingLockedIntent = Intent(intent)
            AppLog.add("Intent", "deferred until unlock: ${intent.action}")
            return
        }
        if (intent.getBooleanExtra("panic", false)) {
            showPanicDialog = true
            return
        }
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (!text.isNullOrBlank() && text.contains("[Interface]")) {
                    AppLog.add("Intent", "config received via share sheet")
                    if (addImportedServer("Shared config", "ZZ", text)) {
                        toast("Imported shared config")
                    }
                } else if (stream != null) {
                    importUris(listOf(stream))
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                val streams = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                if (!streams.isNullOrEmpty()) importUris(streams)
            }
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return
                if (data.scheme == "myvpn") {
                    if (data.host == "import") {
                        val encoded = data.getQueryParameter("data")
                        if (!encoded.isNullOrBlank()) {
                            pendingSetupData = encoded
                            passPurpose = "importSetup"
                            showPassphrase = true
                        }
                    } else {
                        handleDeepLink(data.host ?: "")
                    }
                } else {
                    importUris(listOf(data))
                }
            }
        }
    }

    private fun handleDeepLink(host: String) {
        if (!unlocked) {
            toast("Unlock MyVPN first")
            return
        }
        when (host.lowercase(Locale.ROOT)) {
            "connect" -> {
                val server = servers.firstOrNull { it.id == selectedId }
                    ?: servers.firstOrNull { it.id == settings.lastServerId }
                    ?: servers.firstOrNull()
                if (server == null) toast("No servers yet — import one first") else startConnect(server)
            }
            "disconnect" -> VpnManager.disconnect(this)
            "toggle" -> VpnToggle.toggle(this)
            "panic" -> showPanicDialog = true
            else -> AppLog.add("DeepLink", "unknown host: $host")
        }
    }

    // ---------- clipboard + watched folder ----------

    private fun checkClipboard() {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            val clip = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
            if (!clip.isNullOrBlank() && clip.contains("[Interface]") && clip.contains("PrivateKey") &&
                clip != lastClipboardText
            ) {
                lastClipboardText = clip
                clipboardOffer = clip
                AppLog.add("Clipboard", "WireGuard config detected in clipboard")
            }
        } catch (_: Exception) {
        }
    }

    private fun seenFolderNames(): MutableSet<String> = try {
        val raw = SecurePrefs.get(this, "folder_seen")
        if (raw.isBlank()) mutableSetOf() else org.json.JSONArray(raw).let { arr ->
            (0 until arr.length()).map { arr.optString(it) }.toMutableSet()
        }
    } catch (e: Exception) {
        mutableSetOf()
    }

    private fun markFolderSeen(names: Collection<String>) {
        val all = (seenFolderNames() + names).toList().takeLast(200)
        val arr = org.json.JSONArray()
        all.forEach { arr.put(it) }
        SecurePrefs.put(this, "folder_seen", arr.toString())
    }

    private fun checkDownloadsFolder() {
        val treeStr = settings.downloadsTreeUri
        if (treeStr.isBlank()) return
        val treeUri = try {
            Uri.parse(treeStr)
        } catch (e: Exception) {
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                    treeUri, DocumentsContract.getTreeDocumentId(treeUri)
                )
                val seen = seenFolderNames()
                val found = mutableListOf<Pair<String, Uri>>()
                contentResolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE
                    ),
                    null, null, null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(1) ?: continue
                        val docId = cursor.getString(0) ?: continue
                        val lower = name.lowercase(Locale.ROOT)
                        if ((lower.endsWith(".conf") || lower.endsWith(".zip")) && name !in seen) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            found += name to docUri
                        }
                    }
                }
                if (found.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        folderOffer = found
                        AppLog.add("FolderWatch", "new files: ${found.map { it.first }}")
                    }
                }
            } catch (e: Exception) {
                AppLog.add("FolderWatch", "scan failed: ${e.localizedMessage}")
            }
        }
    }

    // ---------- updates / icons / location / profiles ----------

    private fun checkForUpdates(manual: Boolean, onDone: () -> Unit = {}) {
        lifecycleScope.launch {
            try {
                val repo = settings.updateRepo
                val info = UpdateChecker.fetchLatest(repo)
                if (info != null && UpdateChecker.isNewer(info.version, BuildConfig.VERSION_NAME)) {
                    updateInfo = info
                    AppLog.add("Update", "v${info.version} available (current ${BuildConfig.VERSION_NAME})")
                    if (manual) toast("Update available: v${info.version}")
                } else if (manual) {
                    // Distinguish a failed fetch from "no update": never claim
                    // up-to-date when the check itself didn't complete.
                    if (info == null) toast("Couldn't check for updates — check your connection")
                    else toast("You're up to date (${BuildConfig.VERSION_NAME})")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.add("Update", "check failed: ${e.localizedMessage}")
                if (manual) toast("Couldn't check for updates — check your connection")
            } finally {
                onDone()
            }
        }
    }

    private fun setAppIcon(key: String) {
        val classes = mapOf(
            "default" to "com.example.myvpn.MainActivityDefault",
            "cyan" to "com.example.myvpn.IconCyan",
            "violet" to "com.example.myvpn.IconViolet",
            "amber" to "com.example.myvpn.IconAmber",
            "rose" to "com.example.myvpn.IconRose"
        )
        val pm = packageManager
        classes.forEach { (k, className) ->
            try {
                pm.setComponentEnabledSetting(
                    ComponentName(packageName, className),
                    if (k == key) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            } catch (_: Exception) {
            }
        }
        persistSettings(settings.copy(appIcon = key))
        AppLog.add("Settings", "app icon -> $key")
    }

    private fun captureHomeLocation() {
        val hasLoc = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasLoc) {
            toast("Grant location permission first")
            val perms = if (Build.VERSION.SDK_INT >= 33) {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES)
            } else {
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            netPerm.launch(perms)
            return
        }
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val provider = when {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> LocationManager.GPS_PROVIDER
            }
            val executor = ContextCompat.getMainExecutor(this)
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, null, executor) { loc ->
                    if (loc != null) {
                        persistSettings(settings.copy(homeLat = loc.latitude.toString(), homeLon = loc.longitude.toString()))
                        toast("Home location saved")
                        AppLog.add("Geofence", "home set ${loc.latitude},${loc.longitude}")
                    } else {
                        toast("Couldn't get a location fix — try again outdoors")
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                val loc = lm.getLastKnownLocation(provider)
                if (loc != null) {
                    persistSettings(settings.copy(homeLat = loc.latitude.toString(), homeLon = loc.longitude.toString()))
                    toast("Home location saved")
                } else {
                    toast("Couldn't get a location fix — try again outdoors")
                }
            }
        } catch (e: Exception) {
            toast("Location unavailable: ${e.localizedMessage}")
        }
    }

    private fun settingsProfileJson(): String {
        val s = settings
        return org.json.JSONObject()
            .put("format", "myvpn-settings-profile")
            .put("version", 1)
            .put("themeMode", s.themeMode)
            .put("accent", s.accent)
            .put("dynamicColor", s.dynamicColor)
            .put("textSizeMode", s.textSizeMode)
            .put("hapticsEnabled", s.hapticsEnabled)
            .put("appIcon", s.appIcon)
            .put("autoConnect", s.autoConnect)
            .put("connectOnBoot", s.connectOnBoot)
            .put("confirmDisconnect", s.confirmDisconnect)
            .put("appLockEnabled", s.appLockEnabled)
            .put("autoSwitch", s.autoSwitch)
            .put("openWifiWarning", s.openWifiWarning)
            .put("dnsOverride", s.dnsOverride)
            .put("mtu", s.mtu)
            .put("endpointPortOverride", s.endpointPortOverride)
            .put("splitMode", s.splitMode.name)
            .put("splitApps", org.json.JSONArray(s.splitApps.toList()))
            .put("autoConnectUntrustedWifi", s.autoConnectUntrustedWifi)
            .put("disconnectOnTrustedWifi", s.disconnectOnTrustedWifi)
            .put("mobileDataOnly", s.mobileDataOnly)
            .put("trustedSsids", org.json.JSONArray(s.trustedSsids.toList()))
            .put("subscriptions", s.subscriptions)
            .put("scheduleEnabled", s.scheduleEnabled)
            .put("scheduleStart", s.scheduleStart)
            .put("scheduleEnd", s.scheduleEnd)
            .put("scheduleDays", s.scheduleDays)
            .put("geofenceEnabled", s.geofenceEnabled)
            .put("geofenceDisconnectHome", s.geofenceDisconnectHome)
            .put("webDavUrl", s.webDavUrl)
            .put("webDavUser", s.webDavUser)
            .put("webDavAutoBackup", s.webDavAutoBackup)
            .put("updateRepo", s.updateRepo)
            .put("disableIpv6", s.disableIpv6)
            .put("freeAutoRefresh", s.freeAutoRefresh)
            .put("captivePortalHandling", s.captivePortalHandling)
            .put("rotateEnabled", s.rotateEnabled)
            .put("rotateMinutes", s.rotateMinutes)
            .put("driveAutoBackup", s.driveAutoBackup)
            .toString(2)
    }

    private fun applySettingsProfile(text: String): Boolean {
        return try {
            val o = org.json.JSONObject(text)
            if (o.optString("format") != "myvpn-settings-profile") return false
            fun apps(key: String): Set<String> {
                val arr = o.optJSONArray(key) ?: org.json.JSONArray()
                return (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.toSet()
            }
            val mode = try {
                SplitMode.valueOf(o.optString("splitMode", settings.splitMode.name))
            } catch (e: Exception) {
                settings.splitMode
            }
            persistSettings(
                settings.copy(
                    themeMode = o.optString("themeMode", settings.themeMode),
                    accent = o.optString("accent", settings.accent),
                    dynamicColor = o.optBoolean("dynamicColor", settings.dynamicColor),
                    textSizeMode = o.optString("textSizeMode", settings.textSizeMode),
                    hapticsEnabled = o.optBoolean("hapticsEnabled", settings.hapticsEnabled),
                    appIcon = o.optString("appIcon", settings.appIcon),
                    autoConnect = o.optBoolean("autoConnect", settings.autoConnect),
                    connectOnBoot = o.optBoolean("connectOnBoot", settings.connectOnBoot),
                    confirmDisconnect = o.optBoolean("confirmDisconnect", settings.confirmDisconnect),
                    // Sensitive keys are NEVER imported from a profile/link: an
                    // attacker-supplied profile must not be able to disable the
                    // app lock or repoint subscriptions/WebDAV/update checks.
                    appLockEnabled = settings.appLockEnabled,
                    autoSwitch = o.optBoolean("autoSwitch", settings.autoSwitch),
                    openWifiWarning = o.optBoolean("openWifiWarning", settings.openWifiWarning),
                    dnsOverride = o.optString("dnsOverride", settings.dnsOverride),
                    mtu = o.optInt("mtu", settings.mtu),
                    endpointPortOverride = o.optInt("endpointPortOverride", settings.endpointPortOverride),
                    splitMode = mode,
                    splitApps = if (o.has("splitApps")) apps("splitApps") else settings.splitApps,
                    autoConnectUntrustedWifi = o.optBoolean("autoConnectUntrustedWifi", settings.autoConnectUntrustedWifi),
                    disconnectOnTrustedWifi = o.optBoolean("disconnectOnTrustedWifi", settings.disconnectOnTrustedWifi),
                    mobileDataOnly = o.optBoolean("mobileDataOnly", settings.mobileDataOnly),
                    trustedSsids = if (o.has("trustedSsids")) apps("trustedSsids") else settings.trustedSsids,
                    subscriptions = settings.subscriptions, // never imported (see appLockEnabled note)
                    scheduleEnabled = o.optBoolean("scheduleEnabled", settings.scheduleEnabled),
                    scheduleStart = o.optString("scheduleStart", settings.scheduleStart),
                    scheduleEnd = o.optString("scheduleEnd", settings.scheduleEnd),
                    scheduleDays = o.optString("scheduleDays", settings.scheduleDays),
                    geofenceEnabled = o.optBoolean("geofenceEnabled", settings.geofenceEnabled),
                    geofenceDisconnectHome = o.optBoolean("geofenceDisconnectHome", settings.geofenceDisconnectHome),
                    webDavUrl = settings.webDavUrl, // never imported
                    webDavUser = settings.webDavUser, // never imported
                    webDavAutoBackup = o.optBoolean("webDavAutoBackup", settings.webDavAutoBackup),
                    updateRepo = settings.updateRepo, // never imported
                    disableIpv6 = o.optBoolean("disableIpv6", settings.disableIpv6),
                    freeAutoRefresh = o.optBoolean("freeAutoRefresh", settings.freeAutoRefresh),
                    captivePortalHandling = o.optBoolean("captivePortalHandling", settings.captivePortalHandling),
                    rotateEnabled = o.optBoolean("rotateEnabled", settings.rotateEnabled),
                    rotateMinutes = o.optInt("rotateMinutes", settings.rotateMinutes),
                    driveAutoBackup = o.optBoolean("driveAutoBackup", settings.driveAutoBackup)
                )
            )
            setAppIcon(settings.appIcon)
            SubscriptionRefresher.enqueuePeriodic(this)
            PeriodicJobs.enqueueAll(this)
            true
        } catch (e: Exception) {
            AppLog.add("Profile", "import failed: ${e.localizedMessage}")
            false
        }
    }

    private fun sampleConfigText(): String = """
        [Interface]
        PrivateKey = AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=
        Address = 10.99.0.2/32
        DNS = 1.1.1.1

        [Peer]
        PublicKey = ICEiIyQlJicoKSorLC0uLzAxMjM0NTY3ODk6Ozw9Pj8=
        AllowedIPs = 10.99.0.0/24
        Endpoint = 127.0.0.1:51820
        PersistentKeepalive = 25
    """.trimIndent()

    private fun finishOnboarding() {
        persistSettings(settings.copy(onboardingDone = true, lastSeenVersion = BuildConfig.VERSION_NAME))
        showWhatsNew = false
        AppLog.add("Onboarding", "completed")
    }

    // ---------- panic / data cap / profiles / sharing ----------

    private fun panicWipe() {
        VpnManager.disconnect(this)
        servers = emptyList()
        persistServers()
        selectedId = ""
        ProfileStore.save(this, emptyList())
        ServerScoreStore.clear(this)
        scores = emptyMap()
        // Clear EVERYTHING sensitive, not just configs: subscription URLs,
        // home coordinates, trusted SSIDs, WebDAV target, IP timeline,
        // privacy/speed histories, cached diagnostics and leftover pref files.
        SecurePrefs.clearAll(this)
        SpeedHistory.clear(this)
        applicationContext.deleteSharedPreferences("servers_plain")
        applicationContext.deleteSharedPreferences("secure_settings_plain")
        applicationContext.deleteSharedPreferences("servers_secure")
        try {
            java.io.File(cacheDir, "logs").deleteRecursively()
            java.io.File(cacheDir, "share").deleteRecursively()
        } catch (_: Exception) {
        }
        AppLog.clear()
        val wiped = AppSettingsData(
            themeMode = settings.themeMode,
            accent = settings.accent,
            dynamicColor = settings.dynamicColor,
            textSizeMode = settings.textSizeMode,
            hapticsEnabled = settings.hapticsEnabled,
            appIcon = settings.appIcon,
            homeSectionsOrder = settings.homeSectionsOrder,
            themePack = settings.themePack,
            glassAlphaPct = settings.glassAlphaPct,
            fontFamilySetting = settings.fontFamilySetting,
            onboardingDone = settings.onboardingDone,
            lastSeenVersion = settings.lastSeenVersion
        )
        settings = wiped
        persistSettings(wiped)
        history = emptyList()
        trafficSamples = emptyList()
        ratePromptServerId = null
        AppLog.add("Panic", "ALL stored configs, settings and histories wiped")
        toast("Panic wipe complete — all configs deleted")
    }

    private fun checkDataCap() {
        val capMb = settings.dataCapMb
        if (capMb <= 0) return
        val weekAgo = System.currentTimeMillis() - 7L * 24 * 3600_000
        val total = history.filter { it.ts >= weekAgo }.sumOf { it.rx + it.tx }
        if (total <= capMb * 1_000_000L) return
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
        if (SecurePrefs.get(this, "last_cap_notice") == today) return
        SecurePrefs.put(this, "last_cap_notice", today)
        notifyUser(
            this, 4302, "Data cap exceeded",
            "You've used ${formatBytes(total)} in the last 7 days (cap ${capMb} MB)."
        )
        AppLog.add("DataCap", "week usage ${formatBytes(total)} exceeds ${capMb} MB")
    }

    private fun applyProfile(prof: ConnectionProfile) {
        if (prof.serverId.isNotBlank()) selectedId = prof.serverId
        saveSettingsAndReconnect(
            settings.copy(
                lastServerId = prof.serverId.ifBlank { settings.lastServerId },
                lastServerName = servers.firstOrNull { it.id == prof.serverId }?.name ?: settings.lastServerName,
                dnsOverride = prof.dnsOverride,
                mtu = prof.mtu,
                endpointPortOverride = prof.endpointPortOverride,
                splitMode = prof.splitMode,
                splitApps = prof.splitApps,
                scheduleEnabled = prof.scheduleEnabled,
                scheduleStart = prof.scheduleStart,
                scheduleEnd = prof.scheduleEnd,
                scheduleDays = prof.scheduleDays
            )
        )
        AppLog.add("Profile", "applied '${prof.name}'")
    }

    private fun createProtectedCardBitmap(): android.graphics.Bitmap? {
        return try {
            val w = 1080
            val h = 640
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val bg = android.graphics.Paint().apply {
                shader = android.graphics.LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(0xFF0D1B3E.toInt(), 0xFF070D1F.toInt(), 0xFF123B2A.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    android.graphics.Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
            val accentPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF3DDC97.toInt()
            }
            // Shield circle
            canvas.drawCircle(150f, 190f, 92f, android.graphics.Paint().apply { color = 0x333DDC97 })
            val emojiPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 110f
                textAlign = android.graphics.Paint.Align.CENTER
            }
            canvas.drawText("🛡️", 150f, 230f, emojiPaint)
            val titlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = 74f
                isFakeBoldText = true
            }
            val status = VpnManager.status.value
            val connected = status.state == VpnManager.State.CONNECTED
            canvas.drawText(if (connected) "Protected" else "Not connected", 280f, 175f, titlePaint)
            val subPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFB8C2D9.toInt()
                textSize = 40f
            }
            val info = ipInfo
            val y0 = 245f
            if (info != null) {
                canvas.drawText(info.ip, 280f, y0, subPaint)
                canvas.drawText(info.locationText.ifBlank { info.country }, 280f, y0 + 58f, subPaint)
            }
            if (connected) {
                val dur = formatDuration((System.currentTimeMillis() - status.since) / 1000)
                canvas.drawText("Server: ${status.serverName}", 280f, y0 + 130f, subPaint)
                canvas.drawText("Connected for $dur  •  ↓${formatBytes(status.rx)} ↑${formatBytes(status.tx)}", 280f, y0 + 188f, subPaint)
            }
            val brandPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = accentPaint.color
                textSize = 44f
                isFakeBoldText = true
            }
            canvas.drawText("MyVPN", 72f, h - 56f, brandPaint)
            val verPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF8C97B2.toInt()
                textSize = 34f
                textAlign = android.graphics.Paint.Align.RIGHT
            }
            canvas.drawText("v${BuildConfig.VERSION_NAME}", w - 72f, h - 56f, verPaint)
            bmp
        } catch (e: Exception) {
            AppLog.add("ShareCard", "render failed: ${e.localizedMessage}")
            null
        }
    }

    private fun shareProtectedCard() {
        lifecycleScope.launch(Dispatchers.IO) {
            val bmp = createProtectedCardBitmap() ?: return@launch
            try {
                val dir = java.io.File(cacheDir, "share").apply { mkdirs() }
                val file = java.io.File(dir, "myvpn-protected.png")
                file.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    this@MainActivity, packageName + ".fileprovider", file
                )
                withContext(Dispatchers.Main) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_TEXT, "Protected with MyVPN (${ipInfo?.country ?: ""})")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(intent, "Share protected card"))
                }
                AppLog.add("ShareCard", "shared protected card image")
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast("Couldn't create share card: ${e.localizedMessage}") }
            }
        }
    }

    private fun createSetupLink(passphrase: String): String? {
        return try {
            val payload = org.json.JSONObject()
                .put("serversJson", WebDavSync.backupJson(servers))
                .put("settingsJson", settingsProfileJson())
            val envelope = EncryptedBackup.encrypt(payload.toString(), passphrase)
            val encoded = java.net.URLEncoder.encode(envelope, "UTF-8")
            "myvpn://import?data=$encoded"
        } catch (e: Exception) {
            AppLog.add("ShareSetup", "link creation failed: ${e.localizedMessage}")
            null
        }
    }

    private fun importSetupLink(encoded: String, passphrase: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val envelope = java.net.URLDecoder.decode(encoded, "UTF-8")
                val plain = EncryptedBackup.decrypt(envelope, passphrase)
                val payload = org.json.JSONObject(plain)
                val imported = WebDavSync.mergeBackupJson(this@MainActivity, payload.getString("serversJson"))
                val settingsOk = applySettingsProfile(payload.getString("settingsJson"))
                withContext(Dispatchers.Main) {
                    servers = store.load()
                    settings = appSettingsStore.load()
                    toast("Setup imported: $imported server(s)" + if (settingsOk) " + settings" else "")
                    AppLog.add("ShareSetup", "imported $imported server(s), settings=$settingsOk")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    toast("Setup import failed: ${e.localizedMessage} (wrong passphrase?)")
                }
            }
        }
    }

    private fun moveHomeSection(key: String, dir: Int) {
        val order = settings.homeSectionsOrder.split(",").map { it.trim() }
            .filter { it.isNotBlank() }.toMutableList()
        val idx = order.indexOf(key)
        val target = idx + dir
        if (idx < 0 || target !in order.indices) return
        val tmp = order[idx]
        order[idx] = order[target]
        order[target] = tmp
        persistSettings(settings.copy(homeSectionsOrder = order.joinToString(",")))
    }

    // ---------- UI root ----------

    @Composable
    private fun Screen() {
        val status by VpnManager.status.collectAsStateWithLifecycle()
        val systemStatus by VpnManager.systemStatus.collectAsStateWithLifecycle()
        // Back from any non-HOME tab returns HOME instead of exiting the app.
        BackHandler(enabled = tab != Tab.HOME && settings.onboardingDone) { tab = Tab.HOME }
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        var prevStatus by remember { mutableStateOf(VpnManager.status.value) }

        LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

        // History recording + IP refresh on connect-state transitions.
        LaunchedEffect(status) {
            val prev = prevStatus
            if (prev.state == VpnManager.State.CONNECTED &&
                status.state != VpnManager.State.CONNECTED && prev.since > 0
            ) {
                val entry = HistoryEntry(
                    ts = System.currentTimeMillis(),
                    serverName = prev.serverName,
                    durationSec = (System.currentTimeMillis() - prev.since) / 1000,
                    rx = prev.rx, tx = prev.tx
                )
                history = appSettingsStore.appendHistory(entry)
                AppLog.add("History", "session ${prev.serverName}: ${entry.durationSec}s ↓${formatBytes(entry.rx)} ↑${formatBytes(entry.tx)}")
                checkDataCap()
                if (prev.handshakeEpochMillis == 0L && entry.durationSec > 12) {
                    ServerScoreStore.recordFailure(this@MainActivity, prev.serverId)
                    scores = ServerScoreStore.loadAll(this@MainActivity)
                }
            }
            if (status.state == VpnManager.State.CONNECTED && status.handshakeEpochMillis > 0L &&
                scoredSuccessSince != status.since && status.serverId.isNotBlank()
            ) {
                scoredSuccessSince = status.since
                ServerScoreStore.recordSuccess(this@MainActivity, status.serverId)
                scores = ServerScoreStore.loadAll(this@MainActivity)
            }
            if (prev.state != status.state &&
                (status.state == VpnManager.State.CONNECTED || status.state == VpnManager.State.DISCONNECTED)
            ) {
                refreshIp()
            }
            // Tunnel-up is not tunnel-verified: re-check the public IP once the
            // first handshake lands, otherwise the card can show the stale
            // pre-connect (home) IP fetched in the CONNECTED transition above.
            if (status.state == VpnManager.State.CONNECTED &&
                prev.handshakeEpochMillis == 0L && status.handshakeEpochMillis > 0L
            ) {
                refreshIp()
            }
            if (prev.state != VpnManager.State.CONNECTED && status.state == VpnManager.State.CONNECTED &&
                SecurePrefs.get(this@MainActivity, "celebrated_first_conn").isBlank()
            ) {
                SecurePrefs.put(this@MainActivity, "celebrated_first_conn", "1")
                showConfetti = true
            }
            // Rolling traffic-rate samples for the live graph (stats tick ~1s).
            if (status.state == VpnManager.State.CONNECTED && prev.state == VpnManager.State.CONNECTED) {
                val downRate = (status.rx - prev.rx).coerceAtLeast(0)
                val upRate = (status.tx - prev.tx).coerceAtLeast(0)
                trafficSamples = (trafficSamples + (downRate to upRate)).takeLast(40)
            }
            if (prev.state == VpnManager.State.CONNECTED && status.state == VpnManager.State.DISCONNECTED &&
                prev.since > 0 && (System.currentTimeMillis() - prev.since) > 5_000 && prev.serverId.isNotBlank()
            ) {
                ratePromptServerId = prev.serverId
                ratePromptServerName = prev.serverName
            }
            prevStatus = status
        }

        // Auto-switch: handshake never completed ~12s after connect -> try next best server.
        // Keyed on (since, serverId) ONLY: keying on the whole status restarted this
        // effect on every 250ms stats tick and cancelled the candidate ping
        // mid-flight (switchedForSince was already set, so it never retried).
        LaunchedEffect(status.since, status.serverId) {
            while (isActive) {
                delay(1000)
                val cur = VpnManager.status.value
                if (cur.since != status.since || cur.serverId != status.serverId) break
                val current = servers.firstOrNull { it.id == cur.serverId } ?: continue
                val noHandshake = cur.handshakeEpochMillis == 0L && cur.rx + cur.tx == 0L
                val slowTunnel = cur.handshakeEpochMillis > 0L && trafficSamples.size >= 30 &&
                    trafficSamples.takeLast(30).all { it.first + it.second < 1024 }
                val triggerAfterMs = if (noHandshake) 12_000L else 30_000L
                val shouldSwitch = settings.autoSwitch &&
                    cur.state == VpnManager.State.CONNECTED &&
                    (noHandshake || (settings.slowdownSwitchEnabled && slowTunnel)) &&
                    System.currentTimeMillis() - cur.since > triggerAfterMs &&
                    autoSwitchAttempts < 2 &&
                    switchedForSince != cur.since &&
                    servers.size > 1
                if (!shouldSwitch) continue
                switchedForSince = cur.since
                if (noHandshake) {
                    ServerScoreStore.recordFailure(this@MainActivity, current.id)
                    scores = ServerScoreStore.loadAll(this@MainActivity)
                }
                val candidates = servers.filter { it.id != cur.serverId }
                val results = pingAllMs(candidates)
                val sameCountry = candidates.filter { it.country == current.country }
                val pool = sameCountry.ifEmpty { candidates }
                // WireGuard servers often ignore ICMP, so ping can fail for a
                // perfectly good server. If nothing answers ping, still try the
                // best-scored candidate — the handshake check will verify it.
                val pick = pool
                    .mapNotNull { s -> results[s.id]?.let { s to it } }
                    .minByOrNull { (s, ms) -> ServerScoreStore.score(scores[s.id], ms) }?.first
                    ?: pool.minByOrNull { ServerScoreStore.score(scores[it.id], null) }
                autoSwitchAttempts++
                if (pick != null) {
                    val reason = if (noHandshake) "no handshake" else "throughput near zero"
                    AppLog.add("AutoSwitch", "$reason from ${current.name}; switching to ${pick.name} (attempt $autoSwitchAttempts)")
                    selectedId = pick.id
                    toast("${if (noHandshake) "No handshake" else "Connection too slow"} from ${current.name} — switching to ${pick.name}")
                    startConnect(pick, requestNotification = false, isAutoSwitch = true)
                } else {
                    AppLog.add("AutoSwitch", "no handshake from ${current.name}; no reachable alternative")
                    toast("Server unreachable — no alternative responded to ping")
                }
                break
            }
        }

        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (clipboardOffer != null) {
                    OfferBanner(
                        title = "📋 WireGuard config found in clipboard",
                        actionLabel = "Import",
                        onAction = {
                            val t = clipboardOffer!!
                            clipboardOffer = null
                            addImportedServer("Clipboard config", "ZZ", t)
                        },
                        onDismiss = { clipboardOffer = null }
                    )
                }
                if (folderOffer.isNotEmpty()) {
                    OfferBanner(
                        title = "📁 ${folderOffer.size} new file(s): ${folderOffer.joinToString(", ") { it.first }}",
                        actionLabel = "Import",
                        onAction = {
                            val uris = folderOffer.map { it.second }
                            markFolderSeen(folderOffer.map { it.first })
                            folderOffer = emptyList()
                            importUris(uris)
                        },
                        onDismiss = {
                            markFolderSeen(folderOffer.map { it.first })
                            folderOffer = emptyList()
                        }
                    )
                }
                updateInfo?.let { info ->
                    OfferBanner(
                        title = "🎉 Update v${info.version} available",
                        actionLabel = "View",
                        onAction = { openExternal(info.url) },
                        onDismiss = { updateInfo = null }
                    )
                }
                if (networkPromptSsid != null) {
                    val ssid = networkPromptSsid!!
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp)).background(Card.copy(alpha = 0.97f))
                            .border(1.dp, Warn.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📶 New network: $ssid", color = OnBg, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = {
                            persistSettings(
                                settings.copy(
                                    trustedSsids = settings.trustedSsids + ssid,
                                    knownNetworks = settings.knownNetworks + ssid
                                )
                            )
                            networkPromptSsid = null
                            evaluateNetworkRules(force = true)
                        }) { Text("Trust", color = Accent, fontSize = 12.sp) }
                        TextButton(onClick = {
                            persistSettings(
                                settings.copy(
                                    alwaysVpnSsids = settings.alwaysVpnSsids + ssid,
                                    knownNetworks = settings.knownNetworks + ssid
                                )
                            )
                            networkPromptSsid = null
                            evaluateNetworkRules(force = true)
                        }) { Text("Always VPN", color = Accent, fontSize = 12.sp) }
                        TextButton(onClick = {
                            persistSettings(settings.copy(knownNetworks = settings.knownNetworks + ssid))
                            networkPromptSsid = null
                        }) { Text("Not now", color = Dim, fontSize = 12.sp) }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        val wide = maxWidth >= 840.dp && tab == Tab.SERVERS
                        if (wide) {
                            Row(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f)) { ServersTab(status) }
                                Spacer(Modifier.width(14.dp))
                                Card(
                                    Modifier.width(372.dp).fillMaxSize().padding(end = 16.dp, top = 14.dp, bottom = 14.dp),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = Card.copy(alpha = 0.95f))
                                ) {
                                    val detail = servers.firstOrNull { it.id == selectedId } ?: servers.firstOrNull()
                                    Column(Modifier.padding(16.dp)) {
                                        if (detail != null) {
                                            ServerDetailsContent(detail, status, onClose = {})
                                        } else {
                                            Text("Select a server to see details.", color = Dim, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        } else {
                            when (tab) {
                                Tab.HOME -> HomeTab(status, now)
                                Tab.SERVERS -> ServersTab(status)
                                Tab.TOOLS -> ToolsTab(status, systemStatus)
                                Tab.SETTINGS -> SettingsTab(status, systemStatus)
                            }
                        }
                    }
                }
                NavigationBar(containerColor = Card.copy(alpha = 0.96f), tonalElevation = 0.dp) {
                    val navColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Accent,
                        selectedTextColor = Accent,
                        unselectedIconColor = Dim,
                        unselectedTextColor = Dim,
                        indicatorColor = Accent.copy(alpha = 0.16f)
                    )
                    NavigationBarItem(
                        selected = tab == Tab.HOME, onClick = { tab = Tab.HOME },
                        icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                        label = { Text(stringResource(R.string.nav_home), fontSize = 11.sp) }, colors = navColors
                    )
                    NavigationBarItem(
                        selected = tab == Tab.SERVERS, onClick = { tab = Tab.SERVERS },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Servers") },
                        label = { Text(stringResource(R.string.nav_servers), fontSize = 11.sp) }, colors = navColors
                    )
                    NavigationBarItem(
                        selected = tab == Tab.TOOLS, onClick = { tab = Tab.TOOLS },
                        icon = { Icon(Icons.Filled.Build, contentDescription = "Tools") },
                        label = { Text(stringResource(R.string.nav_tools), fontSize = 11.sp) }, colors = navColors
                    )
                    NavigationBarItem(
                        selected = tab == Tab.SETTINGS, onClick = { tab = Tab.SETTINGS },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                        label = { Text(stringResource(R.string.nav_settings), fontSize = 11.sp) }, colors = navColors
                    )
                }
            }

            // Onboarding first, lock screen LAST (on top): previously onboarding
            // rendered above the lock, making its import buttons reachable
            // while the app was locked.
            if (!settings.onboardingDone) OnboardingScreen()

            if (showConfetti) ConfettiOverlay()

            if (!unlocked) LockScreen()

            // Back inside onboarding goes to the previous page, not out of the app.
            BackHandler(enabled = !settings.onboardingDone && onboardingPage > 0) { onboardingPage-- }

            if (showWhatsNew && settings.onboardingDone) {
                AlertDialog(
                    onDismissRequest = {
                        showWhatsNew = false
                        persistSettings(settings.copy(lastSeenVersion = BuildConfig.VERSION_NAME))
                    },
                    title = { Text("What's new in v${BuildConfig.VERSION_NAME}") },
                    text = {
                        Text(
                            "• Premium home with live route map and IP protection card\n" +
                                "• Quick Connect now learns from handshake success + latency history\n" +
                                "• Schedules, geofence rules, clipboard & folder-watch import\n" +
                                "• Streaming + IPv6 leak checks, per-server overrides, raw config editor\n" +
                                "• Mullvad relays v2 with multi-hop and port picker\n" +
                                "• Share-sheet / deep-link import, update checker, Hindi support"
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showWhatsNew = false
                            persistSettings(settings.copy(lastSeenVersion = BuildConfig.VERSION_NAME))
                        }) { Text("Great") }
                    }
                )
            }

            if (showPaste) PasteDialog(onDismiss = { showPaste = false })
            if (showUrl) UrlDialog(
                onDismiss = { showUrl = false },
                onFetch = { url, done -> importFromUrl(url, done) }
            )
            if (showPassphrase) {
                val (title, confirm, needConfirm) = when (passPurpose) {
                    "exportEnc" -> Triple("Encrypted backup", "Export", true)
                    "importEnc" -> Triple("Decrypt backup", "Import", false)
                    "shareSetup" -> Triple("Share setup link", "Create link", true)
                    "importSetup" -> Triple("Import shared setup", "Import", false)
                    "webdavUp" -> Triple("Upload encrypted backup", "Upload", true)
                    else -> Triple("Download encrypted backup", "Download", false)
                }
                PassphraseDialog(
                    title = title,
                    confirmLabel = confirm,
                    requireConfirm = needConfirm,
                    onDismiss = {
                        showPassphrase = false
                        passPurpose = ""
                        pendingEncImportUri = null
                    },
                    onConfirm = { onPassphraseConfirmed(it) }
                )
            }
            serverToDelete?.let { s ->
                DeleteDialog(
                    server = s,
                    isConnected = status.state == VpnManager.State.CONNECTED && status.serverId == s.id,
                    onDismiss = { serverToDelete = null },
                    onConfirm = {
                        if (status.state == VpnManager.State.CONNECTED && status.serverId == s.id) {
                            VpnManager.disconnect(this@MainActivity)
                        }
                        removeServer(s)
                        serverToDelete = null
                    }
                )
            }
            serverToEdit?.let { s ->
                EditDialog(
                    server = s,
                    onDismiss = { serverToEdit = null },
                    onSave = { name, cc ->
                        servers = servers.map {
                            if (it.id == s.id) it.copy(
                                name = name.ifBlank { it.name },
                                country = cc.uppercase(Locale.ROOT).take(2).ifBlank { "ZZ" }
                            ) else it
                        }
                        persistServers()
                        serverToEdit = null
                    },
                    onShare = { serverToEdit = null; serverToShare = s },
                    onQr = { serverToEdit = null; serverForQr = s }
                )
            }
            serverToShare?.let { s ->
                ShareDialog(
                    server = s,
                    onDismiss = { serverToShare = null },
                    onConfirm = { serverToShare = null; shareServer(s) }
                )
            }
            serverForQr?.let { s -> QrDialog(server = s, onDismiss = { serverForQr = null }) }
            serverToDetails?.let { s ->
                ServerDetailsDialog(
                    server = servers.firstOrNull { it.id == s.id } ?: s,
                    status = status,
                    onDismiss = { serverToDetails = null }
                )
            }
            serverToOverride?.let { s ->
                PerServerOverridesDialog(
                    server = servers.firstOrNull { it.id == s.id } ?: s,
                    onDismiss = { serverToOverride = null },
                    onSave = { dns, mtu, port ->
                        servers = servers.map {
                            if (it.id == s.id) it.copy(ovDns = dns, ovMtu = mtu, ovPort = port) else it
                        }
                        persistServers()
                        serverToOverride = null
                        toast("Per-server overrides saved")
                    }
                )
            }
            serverToRawEdit?.let { s ->
                RawConfigDialog(
                    server = servers.firstOrNull { it.id == s.id } ?: s,
                    onDismiss = { serverToRawEdit = null },
                    onSave = { text ->
                        servers = servers.map {
                            if (it.id == s.id) it.copy(config = text.trim()) else it
                        }
                        persistServers()
                        serverToRawEdit = null
                        toast("Config updated" + if (status.serverId == s.id) " — reconnect to apply" else "")
                        AppLog.add("Server", "raw config edited: ${s.name}")
                    }
                )
            }
            if (showPanicDialog) {
                AlertDialog(
                    onDismissRequest = { showPanicDialog = false },
                    title = { Text("🚨 Panic wipe?") },
                    text = {
                        Text(
                            "This instantly disconnects and permanently deletes ALL stored VPN configs, profiles and saved passwords from this device. " +
                                "This cannot be undone. Continue?"
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showPanicDialog = false
                            panicWipe()
                        }) { Text("Wipe everything", color = Bad) }
                    },
                    dismissButton = { TextButton(onClick = { showPanicDialog = false }) { Text("Cancel") } }
                )
            }
            shareSetupText?.let { link ->
                var copied by remember { mutableStateOf(false) }
                AlertDialog(
                    onDismissRequest = { shareSetupText = null },
                    title = { Text("Share setup link") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Encrypted with your passphrase. Anyone with this link + passphrase can import your servers and settings.",
                                color = Dim, fontSize = 12.sp
                            )
                            OutlinedTextField(
                                value = link,
                                onValueChange = {},
                                readOnly = true,
                                minLines = 3, maxLines = 5,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(sensitiveClip("MyVPN setup link", link))
                                    copied = true
                                }) { Text(if (copied) "Copied ✓" else "Copy link") }
                                OutlinedButton(onClick = { shareText("MyVPN setup", link) }) { Text("Share…") }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { shareSetupText = null }) { Text("Done") } }
                )
            }
            if (confirmDisconnect) {
                AlertDialog(
                    onDismissRequest = { confirmDisconnect = false },
                    title = { Text("Disconnect?") },
                    text = { Text("The VPN tunnel will be turned off and traffic will bypass the server.") },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmDisconnect = false
                            VpnManager.disconnect(this@MainActivity)
                        }) { Text("Disconnect") }
                    },
                    dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Cancel") } }
                )
            }
        }
    }

    @Composable
    private fun OfferBanner(title: String, actionLabel: String, onAction: () -> Unit, onDismiss: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(16.dp)).background(Card.copy(alpha = 0.97f))
                .border(1.dp, Accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = OnBg, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = onAction) { Text(actionLabel, color = Accent, fontWeight = FontWeight.Bold) }
            TextButton(onClick = onDismiss) { Text("✕", color = Dim) }
        }
    }

    @Composable
    private fun OnboardingScreen() {
        Box(Modifier.fillMaxSize().background(Bg).padding(28.dp)) {
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    for (i in 0..2) {
                        Box(
                            Modifier.width(if (i == onboardingPage) 26.dp else 9.dp).height(9.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (i == onboardingPage) Accent else Subtle)
                        )
                        if (i < 2) Spacer(Modifier.width(7.dp))
                    }
                }
                Spacer(Modifier.height(28.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    when (onboardingPage) {
                        0 -> {
                            Text("🛡️", fontSize = 64.sp)
                            Spacer(Modifier.height(16.dp))
                            Text("Welcome to\nMyVPN", color = OnBg, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "A fast, private WireGuard client.\n\n" +
                                    "• Bring your own servers (any provider, or your own VPS)\n" +
                                    "• One-tap Quick Connect to the fastest server\n" +
                                    "• No account, no tracking — configs stay encrypted on this device",
                                color = Dim, fontSize = 15.sp
                            )
                        }
                        1 -> {
                            Text("🔐", fontSize = 56.sp)
                            Spacer(Modifier.height(14.dp))
                            Text("Permissions,\nsimplified", color = OnBg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(12.dp))
                            Text("MyVPN only asks for what it uses:", color = Dim, fontSize = 15.sp)
                            Spacer(Modifier.height(16.dp))
                            OutlinedButton(onClick = {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else toast("Notifications are allowed by default on this Android version")
                            }, modifier = Modifier.fillMaxWidth()) { Text("Allow notifications (connection status)") }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = {
                                val perms = if (Build.VERSION.SDK_INT >= 33) {
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES)
                                } else {
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                }
                                netPerm.launch(perms)
                            }, modifier = Modifier.fillMaxWidth()) { Text("Allow location (Wi-Fi network rules, optional)") }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = {
                                try {
                                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                } catch (_: Exception) {
                                    toast("Open Android Settings → Battery → MyVPN → Unrestricted")
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Battery: choose Unrestricted (reliable auto-connect)") }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "The VPN consent prompt appears once, at your first connection — that's an Android system dialog.",
                                color = Dim, fontSize = 13.sp
                            )
                        }
                        else -> {
                            Text("🚀", fontSize = 56.sp)
                            Spacer(Modifier.height(14.dp))
                            Text("Add your\nfirst server", color = OnBg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(12.dp))
                            Text("Import a WireGuard .conf from any provider, paste one, or scan a QR code.", color = Dim, fontSize = 15.sp)
                            Spacer(Modifier.height(18.dp))
                            Button(onClick = { importFiles.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) {
                                Text("Import .conf files")
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showPaste = true }, modifier = Modifier.weight(1f)) { Text("Paste config") }
                                OutlinedButton(
                                    onClick = { qrScan.launch(Intent(this@MainActivity, QrScanActivity::class.java)) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Scan QR") }
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = {
                                if (addImportedServer("Sample — Demo Server", "ZZ", sampleConfigText())) {
                                    toast("Sample server added — it's a dummy endpoint for testing the flow")
                                }
                                finishOnboarding()
                            }, modifier = Modifier.fillMaxWidth()) { Text("Try the sample demo server") }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { finishOnboarding() }) {
                        Text(stringResource(R.string.onboarding_skip), color = Dim)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = {
                        if (onboardingPage < 2) onboardingPage++ else finishOnboarding()
                    }) {
                        Text(if (onboardingPage < 2) stringResource(R.string.onboarding_next) else stringResource(R.string.onboarding_finish))
                    }
                }
            }
        }
    }

    @Composable
    private fun RouteMapCard(status: VpnManager.Status) {
        val server = servers.firstOrNull { it.id == status.serverId }
            ?: servers.firstOrNull { it.id == selectedId }
        LaunchedEffect(server?.id) {
            val s = server
            if (s != null && s.id !in serverGeo) {
                serverGeo[s.id] = ServerGeo.forConfig(s.config)
            }
        }
        val you = ipInfo?.takeIf { it.hasGeo }
        val dest = server?.let { serverGeo[it.id] }
        val transition = rememberInfiniteTransition(label = "routePulse")
        val phase by transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Restart),
            label = "phase"
        )
        val landPoints = remember {
            val pts = mutableListOf<Pair<Double, Double>>()
            var lon = -179.0
            while (lon <= 179.0) {
                var lat = -54.0
                while (lat <= 82.0) {
                    if (LandBoxes.any { lon in it[0]..it[2] && lat in it[1]..it[3] }) pts += lon to lat
                    lat += 4.5
                }
                lon += 4.5
            }
            pts
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Card.copy(alpha = 0.92f))
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Live route", color = OnBg, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(
                        when {
                            you != null && dest != null -> "${haversineKm(you.lat, you.lon, dest.lat, dest.lon).toInt()} km"
                            server == null -> "Select a server"
                            else -> "Locating…"
                        },
                        color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                Canvas(Modifier.fillMaxWidth().height(148.dp)) {
                    fun px(lon: Double) = ((lon + 180.0) / 360.0 * size.width).toFloat()
                    fun py(lat: Double) = ((82.0 - lat) / 136.0 * size.height).toFloat()
                    landPoints.forEach { (lon, lat) ->
                        drawCircle(Dim.copy(alpha = 0.35f), 1.6.dp.toPx(), Offset(px(lon), py(lat)))
                    }
                    val from = you?.let { Offset(px(it.lon), py(it.lat)) }
                    val to = dest?.let { Offset(px(it.lon), py(it.lat)) }
                    if (from != null && to != null) {
                        val mid = Offset((from.x + to.x) / 2f, minOf(from.y, to.y) - size.height * 0.22f)
                        val path = androidx.compose.ui.graphics.Path()
                        path.moveTo(from.x, from.y)
                        path.quadraticTo(mid.x, mid.y, to.x, to.y)
                        drawPath(path, Accent.copy(alpha = 0.75f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                        val t = phase
                        val inv = 1f - t
                        val pulse = Offset(
                            inv * inv * from.x + 2 * inv * t * mid.x + t * t * to.x,
                            inv * inv * from.y + 2 * inv * t * mid.y + t * t * to.y
                        )
                        drawCircle(Accent, 4.5.dp.toPx(), pulse)
                        drawCircle(Accent.copy(alpha = 0.35f), 9.dp.toPx(), pulse)
                        drawCircle(Color.White, 2.dp.toPx(), pulse)
                        drawCircle(Warn, 5.dp.toPx(), to)
                        drawCircle(Color.White, 2.dp.toPx(), to)
                    }
                    if (from != null) {
                        drawCircle(Accent, 5.dp.toPx(), from)
                        drawCircle(Color.White, 2.dp.toPx(), from)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Accent))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "You" + (you?.let { " — ${it.city.ifBlank { it.country }}" } ?: ""),
                        color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Warn))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        server?.let { "${Countries.flag(it.country)} ${dest?.label?.ifBlank { it.name } ?: it.name}" } ?: "Server",
                        color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    @Composable
    private fun LatencySparkline(pings: List<Long>, modifier: Modifier = Modifier, color: Color = Accent) {
        Canvas(modifier) {
            if (pings.size < 2) {
                drawLine(Subtle, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx())
                return@Canvas
            }
            val min = pings.min().toFloat()
            val max = pings.max().toFloat().coerceAtLeast(min + 1f)
            val stepX = size.width / (pings.size - 1)
            val path = androidx.compose.ui.graphics.Path()
            pings.forEachIndexed { i, v ->
                val x = i * stepX
                val y = size.height - ((v - min) / (max - min)) * (size.height - 6.dp.toPx()) - 3.dp.toPx()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            pings.forEachIndexed { i, v ->
                val x = i * stepX
                val y = size.height - ((v - min) / (max - min)) * (size.height - 6.dp.toPx()) - 3.dp.toPx()
                drawCircle(color, 2.dp.toPx(), Offset(x, y))
            }
        }
    }

    @Composable
    private fun ServerDetailsContent(s: Server, status: VpnManager.Status, onClose: () -> Unit) {
        val connectedToThis = status.state == VpnManager.State.CONNECTED && status.serverId == s.id
        var enrichment by remember(s.id) { mutableStateOf<EnrichmentInfo?>(null) }
        var enrichmentLoading by remember(s.id) { mutableStateOf(true) }
        LaunchedEffect(s.id) {
            val info = withContext(Dispatchers.IO) {
                try {
                    val hp = ServerStore.endpointHostPort(s.config)
                    if (hp == null) null else {
                        val ip = java.net.InetAddress.getByName(hp.first.trim('[', ']'))
                        val geo = IpInfoFetcher.fetchInfoForIp(ip.hostAddress ?: hp.first)
                        EnrichmentInfo(
                            ip = ip.hostAddress ?: hp.first,
                            org = geo?.org ?: "",
                            reverseDns = try { ip.canonicalHostName } catch (e: Exception) { "" }
                        )
                    }
                } catch (e: Exception) {
                    null
                }
            }
            enrichment = info
            enrichmentLoading = false
        }
        val stats = scores[s.id]
        val endpointText = remember(s.id, s.config) { ServerStore.endpointOf(s.config) }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Accent.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) { Text(Countries.flag(s.country), fontSize = 26.sp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(Countries.cityOf(s.name, s.country), color = OnBg, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("${Countries.name(s.country)} • ${s.name}", color = Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(endpointText ?: "No endpoint", color = Dim, fontSize = 12.sp)
                }
                if (s.favorite) Text("★ Favorite", color = Accent, fontSize = 13.sp)
            }
            if (s.source.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("Subscription: ${s.source}", color = Dim, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(8.dp))
            if (enrichmentLoading) {
                Text("Loading endpoint details…", color = Dim, fontSize = 12.sp)
            } else if (enrichment != null) {
                Text("Resolved IP: ${enrichment!!.ip}", color = Dim, fontSize = 12.sp)
                if (enrichment!!.org.isNotBlank()) {
                    Text("ISP/ASN: ${enrichment!!.org}", color = Dim, fontSize = 12.sp)
                }
                if (enrichment!!.reverseDns.isNotBlank() && enrichment!!.reverseDns != enrichment!!.ip) {
                    Text("Reverse DNS: ${enrichment!!.reverseDns}", color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Latency history", color = OnBg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            val pings = stats?.pings ?: emptyList()
            if (pings.size >= 2) {
                LatencySparkline(pings, Modifier.fillMaxWidth().height(54.dp))
                Text(
                    "Last ${pings.size} pings • avg ${stats!!.avgPing.toInt()} ms • min ${pings.min()} ms • max ${pings.max()} ms",
                    color = Dim, fontSize = 12.sp
                )
            } else {
                Text("No ping history yet — tap Ping a few times.", color = Dim, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Handshakes: ${stats?.success ?: 0} succeeded • ${stats?.failure ?: 0} failed     " +
                    "Last ping: ${pingResults[s.id] ?: "—"}",
                color = Dim, fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Overrides — DNS: ${s.ovDns.ifBlank { "global (${settings.dnsOverride.ifBlank { "config" }})" }} • " +
                    "MTU: ${if (s.ovMtu > 0) s.ovMtu else "global"} • " +
                    "Port: ${if (s.ovPort > 0) s.ovPort else "global"}",
                color = Dim, fontSize = 12.sp
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onClose()
                        if (connectedToThis) {
                            // Honour "confirm before disconnect" here too (the Home
                            // orb already does); previously this path bypassed it.
                            if (settings.confirmDisconnect) confirmDisconnect = true
                            else VpnManager.disconnect(this@MainActivity)
                        } else { selectedId = s.id; startConnect(s) }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) { Text(if (connectedToThis) "Disconnect" else "Connect") }
                OutlinedButton(onClick = { pingServer(s) }, modifier = Modifier.weight(1f)) { Text("Ping") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onClose(); serverToEdit = s }, modifier = Modifier.weight(1f)) { Text("Edit", fontSize = 13.sp) }
                OutlinedButton(onClick = { onClose(); serverForQr = s }, modifier = Modifier.weight(1f)) { Text("QR", fontSize = 13.sp) }
                OutlinedButton(onClick = { onClose(); serverToShare = s }, modifier = Modifier.weight(1f)) { Text("Share", fontSize = 13.sp) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onClose(); serverToOverride = s }, modifier = Modifier.weight(1f)) { Text("Overrides…", fontSize = 13.sp) }
                OutlinedButton(onClick = { onClose(); serverToRawEdit = s }, modifier = Modifier.weight(1f)) { Text("Raw config…", fontSize = 13.sp) }
                OutlinedButton(onClick = { onClose(); serverToDelete = s }, modifier = Modifier.weight(1f)) { Text("Delete", fontSize = 13.sp, color = Bad) }
            }
        }
    }

    @Composable
    private fun ServerDetailsDialog(server: Server, status: VpnManager.Status, onDismiss: () -> Unit) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Server details") },
            text = {
                Column(Modifier.height(460.dp)) {
                    ServerDetailsContent(server, status, onClose = onDismiss)
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
        )
    }

    @Composable
    private fun PerServerOverridesDialog(
        server: Server,
        onDismiss: () -> Unit,
        onSave: (String, Int, Int) -> Unit
    ) {
        var dns by remember { mutableStateOf(server.ovDns) }
        var mtuText by remember { mutableStateOf(server.ovMtu.takeIf { it > 0 }?.toString() ?: "") }
        var portText by remember { mutableStateOf(server.ovPort.takeIf { it > 0 }?.toString() ?: "") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Per-server overrides") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(server.name, color = Dim, fontSize = 13.sp)
                    OutlinedTextField(
                        dns, { dns = it },
                        label = { Text("DNS (blank = global)") },
                        placeholder = { Text(settings.dnsOverride.ifBlank { "config default" }) },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        mtuText, { mtuText = it.filter { c -> c.isDigit() } },
                        label = { Text("MTU (blank = global)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        portText, { portText = it.filter { c -> c.isDigit() } },
                        label = { Text("Endpoint port (blank = global)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) Text(error!!, color = Bad, fontSize = 13.sp)
                    Text("Overrides apply to this server only, at connect time.", color = Dim, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val mtu = mtuText.toIntOrNull() ?: 0
                    val port = portText.toIntOrNull() ?: 0
                    when {
                        dns.isNotBlank() && dns.any { it.isWhitespace() } -> error = "DNS must be a comma-separated list without spaces."
                        mtu != 0 && mtu !in 576..9000 -> error = "MTU must be blank or 576..9000."
                        port != 0 && port !in 1..65535 -> error = "Port must be blank or 1..65535."
                        else -> onSave(dns.trim(), mtu, port)
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
    }

    @Composable
    private fun RawConfigDialog(server: Server, onDismiss: () -> Unit, onSave: (String) -> Unit) {
        var text by remember { mutableStateOf(server.config) }
        val validationError = remember(text) {
            try {
                ServerStore.validate(text)
                null
            } catch (e: Exception) {
                e.localizedMessage ?: e.toString()
            }
        }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Edit raw config") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        text, { text = it },
                        label = { Text("WireGuard config") },
                        modifier = Modifier.fillMaxWidth().height(300.dp),
                        minLines = 8, maxLines = 14
                    )
                    if (validationError == null) {
                        Text("✓ Valid WireGuard config", color = Accent, fontSize = 13.sp)
                    } else {
                        Text("⚠ $validationError", color = Bad, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = validationError == null, onClick = { onSave(text) }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
    }

    @Composable
    private fun ConfettiOverlay() {
        val colors = listOf(Accent, Color(0xFFA78BFA), Color(0xFFFBBF24), Color(0xFF22D3EE), Color(0xFFFB7185))
        val particles = remember {
            val rnd = kotlin.random.Random(42)
            List(70) { Triple(rnd.nextFloat(), rnd.nextFloat(), rnd.nextInt(colors.size)) }
        }
        val transition = rememberInfiniteTransition(label = "confetti")
        val phase by transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
            label = "confettiPhase"
        )
        LaunchedEffect(Unit) {
            delay(2800)
            showConfetti = false
        }
        Canvas(Modifier.fillMaxSize()) {
            particles.forEach { (xFrac, offset, colorIdx) ->
                val progress = (phase + offset) % 1f
                val y = progress * (size.height + 40f) - 20f
                val x = xFrac * size.width + kotlin.math.sin((y * 0.01f + offset * 10f)) * 14f
                val alpha = if (progress > 0.85f) (1f - progress) / 0.15f else 0.9f
                drawCircle(colors[colorIdx].copy(alpha = alpha.coerceIn(0f, 1f)), 5.dp.toPx(), Offset(x, y))
            }
        }
    }

    @Composable
    private fun LockScreen() {
        val canAuth = biometricStatus() == BiometricManager.BIOMETRIC_SUCCESS
        Box(
            Modifier.fillMaxSize().background(Bg).padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🛡️", fontSize = 56.sp)
                Spacer(Modifier.height(16.dp))
                Text("MyVPN is locked", color = OnBg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Unlock to access your VPN servers and configs.",
                    color = Dim, fontSize = 14.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                if (canAuth) {
                    Button(onClick = { authenticate() }) { Text("Unlock with biometrics") }
                } else {
                    Text(
                        "No fingerprint or device PIN is set up.\nSet a screen lock in Android Settings to use App Lock.",
                        color = Warn, fontSize = 13.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = {
                        try {
                            startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                        } catch (_: Exception) {
                        }
                    }) { Text("Open security settings") }
                    // No "Continue anyway" bypass: without a device credential,
                    // App Lock cannot be silently tapped through. The user must
                    // set a screen lock (the button above) — or the app would
                    // never have been left locked.
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "MyVPN stays locked until a screen lock is set. " +
                            "If you no longer want App Lock, clear the app data from Android Settings (this deletes saved servers).",
                        color = Dim, fontSize = 12.sp, textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    // ---------- Home tab ----------

    @Composable
    private fun HomeTab(status: VpnManager.Status, now: Long) {
        val haptics = LocalHapticFeedback.current
        val ctx = LocalContext.current
        val deviceName = remember {
            try {
                Settings.Global.getString(ctx.contentResolver, Settings.Global.DEVICE_NAME)
                    ?: android.os.Build.MODEL
            } catch (e: Exception) {
                android.os.Build.MODEL
            }
        }
        val connected = status.state == VpnManager.State.CONNECTED
        val busy = status.state == VpnManager.State.CONNECTING
        val selected = servers.firstOrNull { it.id == selectedId }
        val endpoints = remember(servers) { servers.associate { it.id to ServerStore.endpointOf(it.config) } }

        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(WindowInsets.systemBars.asPaddingValues())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val hour = remember(now) {
                    java.util.Calendar.getInstance().apply { timeInMillis = now }
                        .get(java.util.Calendar.HOUR_OF_DAY)
                }
                val greeting = when (hour) {
                    in 5..11 -> "Good morning"
                    in 12..16 -> "Good afternoon"
                    else -> "Good evening"
                }
                val netNow = remember(now / 60_000) { NetworkRules.current(ctx) }
                val tip = when {
                    // Only claim protection after a real handshake.
                    connected && status.handshakeEpochMillis > 0L -> "You're protected ✓"
                    connected || busy -> "Connecting…"
                    netNow.isWifi && netNow.security == "open" -> "⚠ Open Wi-Fi — tap connect to stay protected"
                    selected != null -> "Ready: ${selected.name}"
                    servers.isEmpty() -> "Load free servers from the Servers tab"
                    else -> "Tap Quick Connect for the fastest server"
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (deviceName.isNotBlank()) "$greeting, ${deviceName.take(20)}" else greeting,
                        fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OnBg,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(tip, color = Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("v${BuildConfig.VERSION_NAME}", color = Dim, fontSize = 12.sp)
            }
            Spacer(Modifier.height(14.dp))

            IpProtectionCard(connected, status)

            Spacer(Modifier.height(12.dp))

            // Connect orb with rotating dot globe behind it.
            Box(Modifier.fillMaxWidth().height(272.dp), contentAlignment = Alignment.Center) {
                DotGlobe(
                    Modifier.size(254.dp),
                    color = if (connected) Accent else Dim.copy(alpha = 0.7f),
                    speed = if (busy) 2.4f else 1f
                )
                if (busy) {
                    val transition = rememberInfiniteTransition(label = "pulse")
                    val phase by transition.animateFloat(
                        initialValue = 0f, targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1500, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Restart
                        ), label = "ring"
                    )
                    Box(
                        Modifier.size((138 + phase * 96).dp).clip(CircleShape)
                            .border(2.dp, Warn.copy(alpha = (1f - phase) * 0.55f), CircleShape)
                    )
                    Box(
                        Modifier.size((138 + (1f - phase) * 96).dp).clip(CircleShape)
                            .border(2.dp, Warn.copy(alpha = phase * 0.55f), CircleShape)
                    )
                }
                val checkScale by animateFloatAsState(
                    targetValue = if (connected) 1f else 0.55f,
                    animationSpec = tween(420, easing = FastOutSlowInEasing),
                    label = "checkScale"
                )
                val ringColor = when (status.state) {
                    VpnManager.State.CONNECTED -> Accent
                    VpnManager.State.CONNECTING -> Warn
                    VpnManager.State.ERROR -> Bad
                    else -> Dim
                }
                Box(
                    Modifier.size(132.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Card, Accent.copy(alpha = 0.22f))))
                        .border(1.5.dp, ringColor.copy(alpha = 0.55f), CircleShape)
                        .clickable(enabled = !busy) {
                            if (settings.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (connected) {
                                if (settings.confirmDisconnect) confirmDisconnect = true
                                else VpnManager.disconnect(this@MainActivity)
                            } else if (selected == null) {
                                toast("Pick or import a server first")
                                tab = Tab.SERVERS
                            } else startConnect(selected)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (connected) {
                            Text("✓", color = Accent, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.scale(checkScale))
                            Text("ON", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        } else if (busy) {
                            Text("…", color = Warn, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text("OFF", color = Dim, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when (status.state) {
                        // Tunnel up != handshake verified: don't claim connected
                        // until WireGuard has actually handshaked with the peer.
                        VpnManager.State.CONNECTED ->
                            if (status.handshakeEpochMillis > 0L) "Connected to ${status.serverName}"
                            else "Connecting to ${status.serverName}…"
                        VpnManager.State.CONNECTING -> "Connecting to ${status.serverName}…"
                        VpnManager.State.ERROR -> "Error: ${status.error}"
                        else -> selected?.let { "Ready: ${it.name}" } ?: "Not connected"
                    },
                    color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
                )
                val shownEndpoint = endpoints[status.serverId] ?: endpoints[selectedId]
                if (!shownEndpoint.isNullOrBlank()) Text(shownEndpoint, color = Dim, fontSize = 13.sp)
                if (connected) {
                    Text(
                        "${formatDuration((now - status.since) / 1000)}  •  ↓ ${formatBytes(status.rx)}  ↑ ${formatBytes(status.tx)}",
                        color = Dim, fontSize = 13.sp
                    )
                    when {
                        status.handshakeEpochMillis > 0L -> Text(
                            "Handshake ${formatDuration((now - status.handshakeEpochMillis) / 1000)} ago",
                            color = Dim, fontSize = 13.sp
                        )
                        now - status.since > 12_000 -> Text(
                            "No handshake yet — the server may be unreachable.\nCheck the endpoint/port in its config.",
                            color = Warn, fontSize = 13.sp, textAlign = TextAlign.Center
                        )
                        else -> Text("Waiting for handshake…", color = Dim, fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (settings.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    quickConnect()
                },
                enabled = !quickConnecting && servers.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    if (quickConnecting) "Finding fastest server…" else "⚡  Quick Connect — fastest server",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
            }
            if (servers.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Import a WireGuard server below, then Quick Connect will pick the fastest one.",
                    color = Dim, fontSize = 12.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (ratePromptServerId != null) {
                Spacer(Modifier.height(14.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Card.copy(alpha = 0.92f))
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Rate $ratePromptServerName",
                            color = OnBg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        TextButton(onClick = {
                            val id = ratePromptServerId!!
                            ServerScoreStore.recordRating(this@MainActivity, id, positive = true)
                            scores = ServerScoreStore.loadAll(this@MainActivity)
                            ratePromptServerId = null
                            toast("Thanks — Quick Connect will remember this")
                        }) { Text("👍", fontSize = 20.sp) }
                        TextButton(onClick = {
                            val id = ratePromptServerId!!
                            ServerScoreStore.recordRating(this@MainActivity, id, positive = false)
                            scores = ServerScoreStore.loadAll(this@MainActivity)
                            ratePromptServerId = null
                            toast("Noted — we'll avoid this server more often")
                        }) { Text("👎", fontSize = 20.sp) }
                        TextButton(onClick = { ratePromptServerId = null }) { Text("✕", color = Dim) }
                    }
                }
            }

            // --- Reorderable home sections ---
            val sectionOrder = settings.homeSectionsOrder.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val orderedKeys = (sectionOrder + listOf("route", "traffic", "favorites", "add")).distinct()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Home sections", color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { homeEditMode = !homeEditMode }) {
                    Text(if (homeEditMode) "Done" else "Rearrange", color = Accent, fontSize = 12.sp)
                }
            }
            orderedKeys.forEachIndexed { idx, key ->
                Column(Modifier.fillMaxWidth()) {
                    if (homeEditMode) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                key.replaceFirstChar { it.uppercase(Locale.ROOT) },
                                color = OnBg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "↑", color = if (idx > 0) Accent else Dim, fontSize = 18.sp,
                                modifier = Modifier.clickable(enabled = idx > 0) { moveHomeSection(key, -1) }.padding(8.dp)
                            )
                            Text(
                                "↓", color = if (idx < orderedKeys.lastIndex) Accent else Dim, fontSize = 18.sp,
                                modifier = Modifier.clickable(enabled = idx < orderedKeys.lastIndex) { moveHomeSection(key, 1) }.padding(8.dp)
                            )
                        }
                    }
                    when (key) {
                        "route" -> {
            RouteMapCard(status)

            Spacer(Modifier.height(10.dp))

            CountryQuickPicks(status)

            Spacer(Modifier.height(8.dp))
                        }
                        "traffic" -> {
                            Column {
                if (busy || connected) {
                    ConnectionStages(status)
                }
                if (connected && trafficSamples.size >= 2) {
                    Spacer(Modifier.height(12.dp))
                    TrafficGraph(trafficSamples)
                }
                            }
                        }
                        "favorites" -> {
            RecentFavoritesRow(status)
                        }
                        "add" -> {
            Text("Add servers", color = OnBg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { importFiles.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                    Text("Import .conf", fontSize = 13.sp)
                }
                OutlinedButton(onClick = { showPaste = true }, modifier = Modifier.weight(1f)) {
                    Text("Paste config", fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { qrScan.launch(Intent(this@MainActivity, QrScanActivity::class.java)) },
                    modifier = Modifier.weight(1f)
                ) { Text("Scan QR", fontSize = 13.sp) }
                OutlinedButton(onClick = { importQrImage.launch(arrayOf("image/*")) }, modifier = Modifier.weight(1f)) {
                    Text("QR from image", fontSize = 13.sp)
                }
                OutlinedButton(onClick = { showUrl = true }, modifier = Modifier.weight(1f)) {
                    Text("From URL", fontSize = 13.sp)
                }
            }
                        }
                        else -> {}
                    }
                }
            }


            Spacer(Modifier.height(18.dp))
            Spacer(Modifier.height(28.dp))
        }
    }

    @Composable
    private fun IpProtectionCard(connected: Boolean, status: VpnManager.Status) {
        val info = ipInfo
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Card.copy(alpha = 0.92f))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(46.dp).clip(CircleShape)
                        .background((if (connected) Accent else Bad).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🛡️", fontSize = 21.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            // Only claim protection after a real handshake; a
                            // tunnel that is merely up can still leak/be dead.
                            connected && status.handshakeEpochMillis > 0L -> "Protected"
                            connected -> "Connecting — not protected yet"
                            ipLoading -> "Checking your IP…"
                            info == null -> "IP status unknown"
                            else -> "Unprotected"
                        },
                        color = when {
                            connected && status.handshakeEpochMillis > 0L -> Accent
                            connected -> Warn
                            info == null && !ipLoading -> Dim
                            else -> Bad
                        },
                        fontSize = 16.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        info?.let {
                            val loc = it.locationText.ifBlank { it.country }
                            if (loc.isBlank()) it.ip else "${it.ip}  •  $loc"
                        } ?: "Tap ↻ to detect your public IP",
                        color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (!info?.org.isNullOrBlank()) {
                        Text(info!!.org, color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        when {
                            connected && status.handshakeEpochMillis > 0L -> "Exit: ${status.serverName}"
                            connected -> "Waiting for handshake…"
                            else -> "Not routed through MyVPN"
                        },
                        color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (!info?.countryCode.isNullOrBlank()) {
                    Text(Countries.flag(info!!.countryCode), fontSize = 22.sp)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    "↗", color = Accent, fontSize = 20.sp,
                    modifier = Modifier.semantics { contentDescription = "Share protected card" }
                        .clickable { shareProtectedCard() }.padding(12.dp)
                )
                Text(
                    "↻", color = Accent, fontSize = 22.sp,
                    modifier = Modifier.semantics { contentDescription = "Refresh public IP" }
                        .clickable { refreshIp() }.padding(12.dp)
                )
            }
        }
    }

    @Composable
    private fun CountryQuickPicks(status: VpnManager.Status) {
        val byCountry = servers.groupBy { it.country }
            .entries.sortedByDescending { it.value.size }.take(8)
        if (byCountry.isEmpty()) return
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(byCountry, key = { it.key }) { (cc, list) ->
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Card.copy(alpha = 0.92f))
                        .border(1.dp, Subtle.copy(alpha = 0.6f), RoundedCornerShape(50))
                        .clickable(enabled = !quickConnecting) {
                            quickConnecting = true
                            lifecycleScope.launch {
                                try {
                                    val results = pingAllMs(list)
                                    val best = results.entries.filter { it.value != null }
                                        .minByOrNull { (id, ms) -> ServerScoreStore.score(scores[id], ms) }
                                        ?.let { (id, _) -> list.firstOrNull { it.id == id } }
                                        ?: list.first()
                                    selectedId = best.id
                                    toast("Fastest in ${Countries.name(cc)}: ${best.name}")
                                    startConnect(best)
                                } finally {
                                    quickConnecting = false
                                }
                            }
                        }
                        .padding(horizontal = 13.dp, vertical = 8.dp)
                ) {
                    Text(
                        "${Countries.flag(cc)} ${Countries.name(cc)} (${list.size})",
                        color = OnBg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    @Composable
    private fun ConnectionStages(status: VpnManager.Status) {
        val labels = listOf("Resolving", "Handshaking", "Securing tunnel", "Protected")
        val active = when (status.state) {
            VpnManager.State.CONNECTING -> if (status.handshakeEpochMillis > 0) 2 else 1
            VpnManager.State.CONNECTED -> when {
                status.handshakeEpochMillis == 0L -> 1
                status.rx + status.tx == 0L -> 2
                else -> 3
            }
            else -> -1
        }
        if (active < 0) return
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            labels.forEachIndexed { idx, label ->
                val done = idx < active || (idx == 3 && active == 3)
                val isActive = idx == active && active != 3
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(27.dp).clip(CircleShape)
                            .background(when { done -> Accent; isActive -> Warn.copy(alpha = 0.3f); else -> Card })
                            .border(1.5.dp, when { done -> Accent; isActive -> Warn; else -> Subtle }, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (done) "✓" else "${idx + 1}",
                            color = when { done -> Color(0xFF052E1B); isActive -> Warn; else -> Dim },
                            fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        label,
                        color = when { done || isActive -> OnBg; else -> Dim },
                        fontSize = 10.sp, maxLines = 1
                    )
                }
                if (idx < labels.lastIndex) {
                    Box(
                        Modifier.weight(1f).height(2.dp).padding(top = 0.dp)
                            .align(Alignment.CenterVertically)
                            .clip(RoundedCornerShape(50))
                            .background(if (idx < active) Accent else Subtle.copy(alpha = 0.5f))
                    )
                }
            }
        }
    }

    @Composable
    private fun TrafficGraph(samples: List<Pair<Long, Long>>) {
        val lastDown = samples.lastOrNull()?.first ?: 0L
        val lastUp = samples.lastOrNull()?.second ?: 0L
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Card.copy(alpha = 0.92f))
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Live traffic", color = OnBg, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("↓ ${formatBytes(lastDown)}/s", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(12.dp))
                    Text("↑ ${formatBytes(lastUp)}/s", color = Color(0xFFA78BFA), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                Canvas(Modifier.fillMaxWidth().height(84.dp)) {
                    val maxV = (samples.maxOfOrNull { maxOf(it.first, it.second) } ?: 1L).coerceAtLeast(1L).toFloat()
                    fun pathFor(idx: Int): androidx.compose.ui.graphics.Path {
                        val p = androidx.compose.ui.graphics.Path()
                        samples.forEachIndexed { i, pair ->
                            val v = if (idx == 0) pair.first else pair.second
                            val x = if (samples.size == 1) 0f else i * size.width / (samples.size - 1)
                            val y = size.height - (v / maxV) * (size.height - 8.dp.toPx()) - 4.dp.toPx()
                            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                        }
                        return p
                    }
                    // Down area fill
                    val downPath = pathFor(0)
                    val fillPath = androidx.compose.ui.graphics.Path()
                    fillPath.addPath(downPath)
                    fillPath.lineTo(size.width, size.height)
                    fillPath.lineTo(0f, size.height)
                    fillPath.close()
                    drawPath(fillPath, Accent.copy(alpha = 0.16f))
                    drawPath(downPath, Accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(pathFor(1), Color(0xFFA78BFA), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
    }

    @Composable
    private fun RecentFavoritesRow(status: VpnManager.Status) {
        val favs = servers.filter { it.favorite }
        val favIds = favs.map { it.id }.toSet()
        val recents = settings.recentServerIds.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            .mapNotNull { id -> servers.firstOrNull { it.id == id && id !in favIds } }
        val rowItems = (favs + recents).distinctBy { it.id }.take(8)
        if (rowItems.isEmpty()) return
        val connected = status.state == VpnManager.State.CONNECTED
        Spacer(Modifier.height(20.dp))
        Text("Favorites & Recent", color = OnBg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(rowItems, key = { it.id }) { s ->
                Card(
                    modifier = Modifier.width(158.dp).clickable {
                        selectedId = s.id
                        if (!(connected && status.serverId == s.id)) startConnect(s)
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Card.copy(alpha = 0.92f))
                ) {
                    val favEndpoint = remember(s.id, s.config) { ServerStore.endpointOf(s.config) }
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                                    .background(Accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) { Text(Countries.flag(s.country), fontSize = 17.sp) }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                Countries.cityOf(s.name, s.country), color = OnBg,
                                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                            )
                            if (s.favorite) Text("★", color = Accent, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            Countries.name(s.country), color = Dim, fontSize = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            favEndpoint ?: s.name, color = Dim, fontSize = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    /** Rotating dotted sphere drawn on Canvas — a lightweight animated globe. */
    @Composable
    private fun DotGlobe(modifier: Modifier, color: Color, speed: Float = 1f) {
        var angle by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            while (true) {
                angle += 0.55f * speed
                delay(33)
            }
        }
        Canvas(modifier) {
            val r = size.minDimension / 2f
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawCircle(color.copy(alpha = 0.07f), r, Offset(cx, cy))
            drawCircle(color.copy(alpha = 0.25f), r, Offset(cx, cy), style = Stroke(1.2f))
            var lat = -72f
            while (lat <= 72f) {
                val phi = lat * PI.toFloat() / 180f
                var lon = 0f
                while (lon < 360f) {
                    val theta = (lon + angle) * PI.toFloat() / 180f
                    val x3 = cos(phi) * sin(theta)
                    val z3 = cos(phi) * cos(theta)
                    if (z3 > 0.02f) {
                        val y3 = sin(phi)
                        val px = cx + x3 * r * 0.97f
                        val py = cy - y3 * r * 0.97f
                        val alpha = (0.12f + 0.6f * z3).coerceIn(0.08f, 0.75f)
                        val dotR = (1.1f + 2.2f * z3) * density
                        drawCircle(color.copy(alpha = alpha), dotR, Offset(px, py))
                    }
                    lon += 11f
                }
                lat += 13f
            }
            // Orbit ring accent
            drawArc(
                color = color.copy(alpha = 0.35f), startAngle = -20f - angle * 0.3f, sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(cx - r * 1.08f, cy - r * 0.42f),
                size = Size(r * 2.16f, r * 0.84f),
                style = Stroke(2f, cap = StrokeCap.Round)
            )
        }
    }

    // ---------- Servers tab ----------

    @Composable
    private fun ServersTab(status: VpnManager.Status) {
        val connected = status.state == VpnManager.State.CONNECTED
        val endpoints = remember(servers) { servers.associate { it.id to ServerStore.endpointOf(it.config) } }
        // Memoized so the 1s clock tick recomposing Screen doesn't rebuild
        // filter/group structures for an unchanged list+query.
        val filtered = remember(servers, query, endpoints) {
            if (query.isBlank()) servers else servers.filter { s ->
                s.name.contains(query, ignoreCase = true) ||
                    Countries.name(s.country).contains(query, ignoreCase = true) ||
                    Countries.flag(s.country).contains(query) ||
                    (endpoints[s.id]?.contains(query, ignoreCase = true) == true)
            }
        }
        val sections = remember(filtered) {
            buildList<Pair<String, List<Server>>> {
                val favs = filtered.filter { it.favorite }
                if (favs.isNotEmpty()) add("★ Favorites" to favs)
                val rest = filtered.filter { !it.favorite }
                rest.groupBy { it.country }
                    .toSortedMap(compareBy<String> { Countries.name(it) })
                    .forEach { (cc, list) -> add("${Countries.flag(cc)}  ${Countries.name(cc)} (${list.size})" to list) }
            }
        }
        // Nearby: geolocate endpoints on demand (cached in serverGeo), bounded-parallel
        // so a long list doesn't probe sequentially for minutes.
        LaunchedEffect(sortMode, servers.map { it.id }) {
            if (sortMode == "nearby") {
                val todo = servers.filter { it.id !in serverGeo }
                if (todo.isNotEmpty()) {
                    coroutineScope {
                        val sem = Semaphore(6)
                        todo.map { s ->
                            async {
                                sem.withPermit {
                                    serverGeo[s.id] = ServerGeo.forConfig(s.config)
                                }
                            }
                        }.awaitAll()
                    }
                }
            }
        }
        val distById = remember(servers, ipInfo, serverGeo.toMap()) {
            val you = ipInfo
            if (you != null && you.hasGeo) {
                servers.associate { s ->
                    val g = serverGeo[s.id]
                    s.id to g?.let { haversineKm(you.lat, you.lon, it.lat, it.lon) }
                }
            } else emptyMap()
        }
        val flatSorted = when (sortMode) {
            "fastest" -> filtered.sortedBy { pingMsResults[it.id] ?: Long.MAX_VALUE }
            "nearby" -> filtered.sortedBy { distById[it.id] ?: Double.MAX_VALUE }
            "name" -> filtered.sortedBy { it.name.lowercase(Locale.ROOT) }
            else -> filtered
        }

        Column(
            Modifier.fillMaxSize()
                .padding(WindowInsets.systemBars.asPaddingValues())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Servers", color = OnBg, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${servers.size} saved", color = Dim, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { importFiles.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                    Text("Import", fontSize = 13.sp)
                }
                OutlinedButton(onClick = { showPaste = true }, modifier = Modifier.weight(1f)) {
                    Text("Paste", fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { qrScan.launch(Intent(this@MainActivity, QrScanActivity::class.java)) },
                    modifier = Modifier.weight(1f)
                ) { Text("Scan QR", fontSize = 13.sp) }
            }
            Spacer(Modifier.height(10.dp))
            if (servers.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search name, country, endpoint…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { pingAllServers(servers) },
                        enabled = !pingAllLoading
                    ) { Text(if (pingAllLoading) "Pinging…" else "Ping all", fontSize = 13.sp) }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SortChip("By country", sortMode == "country") { sortMode = "country" }
                    SortChip("Fastest", sortMode == "fastest") { sortMode = "fastest" }
                    SortChip("Nearby", sortMode == "nearby") { sortMode = "nearby" }
                    SortChip("A–Z", sortMode == "name") { sortMode = "name" }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (servers.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = { loadFreeServers(manual = true) },
                    enabled = !freeLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (freeLoading) "Loading free servers…" else "⬇  Load / refresh free servers", fontSize = 13.sp)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-refresh daily", color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.freeAutoRefresh,
                        onCheckedChange = { on ->
                            persistSettings(settings.copy(freeAutoRefresh = on))
                            PeriodicJobs.enqueueAll(this@MainActivity)
                        }
                    )
                }
            }

            if (servers.isEmpty()) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text(
                            "No servers yet.\n\nLoad free built-in servers, import WireGuard .conf files " +
                                "(or a .zip of them) from any provider or your own server, paste a config, scan a QR code, " +
                                "generate one, or fetch one from an https URL. " +
                                "Name files like us-nyc-01.conf or de-berlin.conf and they are grouped by country.",
                            color = Dim, textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = { loadFreeServers(manual = true) },
                            enabled = !freeLoading,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                if (freeLoading) "Loading free servers…" else "⚡ Load free servers",
                                fontSize = 16.sp, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text("No servers match “$query”.", color = Dim, textAlign = TextAlign.Center)
                }
            } else if (sortMode == "country") {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sections.forEach { (title, list) ->
                        item(key = "h_$title") {
                            CountryBanner(title)
                        }
                        items(list, key = { it.id }) { s -> ServerCard(s, status) }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(flatSorted, key = { it.id }) { s -> ServerCard(s, status, distById[s.id]) }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    @Composable
    private fun SortChip(label: String, selected: Boolean, onClick: () -> Unit) {
        Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(if (selected) Accent.copy(alpha = 0.22f) else Card.copy(alpha = 0.9f))
                .clickable { onClick() }
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(label, color = if (selected) Accent else Dim, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        }
    }

    @Composable
    private fun CountryBanner(title: String) {
        val isFav = title.contains("Favorites")
        val hue = if (isFav) 160f else (kotlin.math.abs(title.hashCode()) % 360).toFloat()
        val c1 = Color.hsv(hue, 0.55f, 0.42f)
        val c2 = Color.hsv((hue + 45f) % 360f, 0.65f, 0.62f)
        Box(
            Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.horizontalGradient(listOf(c1, c2)))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }

    @Composable
    private fun ServerCard(s: Server, status: VpnManager.Status, distKm: Double? = null) {
        val connected = status.state == VpnManager.State.CONNECTED
        val isSel = s.id == selectedId
        val isLive = connected && status.serverId == s.id
        // endpointOf is a full WireGuard parse; cache it (this card recomposes
        // on every 1s stats tick while connected).
        val endpointText = remember(s.id, s.config) { ServerStore.endpointOf(s.config) }
        val ms = pingMsResults[s.id]
        val pingText = pingResults[s.id]
        val pingColor = when {
            ms == null -> Dim
            ms < 50 -> Accent
            ms < 150 -> Warn
            else -> Bad
        }
        val quality = when {
            ms == null -> 0f
            ms < 30 -> 0.92f
            ms < 80 -> 0.72f
            ms < 150 -> 0.48f
            else -> 0.26f
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(if (isSel) Accent.copy(alpha = 0.16f) else Card.copy(alpha = 0.94f))
                .border(1.dp, if (isSel) Accent.copy(alpha = 0.45f) else Subtle.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                .clickable {
                    selectedId = s.id
                    if (connected && status.serverId != s.id) startConnect(s)
                }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(13.dp))
                    .background(Accent.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) { Text(Countries.flag(s.country), fontSize = 22.sp) }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    (if (isLive) "● " else "") + Countries.cityOf(s.name, s.country),
                    color = if (isLive) Accent else OnBg,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    (listOf(Countries.name(s.country), endpointText ?: s.name) +
                        listOfNotNull(distKm?.let { "${it.toInt()} km away" }))
                        .joinToString(" • "),
                    color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (pingText != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Box(
                        Modifier.clip(RoundedCornerShape(50))
                            .background(pingColor.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(pingText, color = pingColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier.width(54.dp).height(6.dp).clip(RoundedCornerShape(50))
                            .background(Subtle.copy(alpha = 0.6f))
                    ) {
                        if (quality > 0f) {
                            Box(
                                Modifier.fillMaxWidth(quality).height(6.dp).clip(RoundedCornerShape(50))
                                    .background(pingColor)
                            )
                        }
                    }
                    val histPings = scores[s.id]?.pings ?: emptyList()
                    if (histPings.size >= 2) {
                        Spacer(Modifier.height(5.dp))
                        LatencySparkline(histPings, Modifier.width(54.dp).height(18.dp), pingColor)
                    }
                }
                Spacer(Modifier.width(4.dp))
            }
            Text(
                "ⓘ", color = Dim, fontSize = 16.sp,
                modifier = Modifier.semantics { contentDescription = "Server details" }
                    .clickable { serverToDetails = s }.padding(10.dp)
            )
            Text(
                if (s.favorite) "★" else "☆",
                color = if (s.favorite) Accent else Dim, fontSize = 18.sp,
                modifier = Modifier.semantics {
                    contentDescription = if (s.favorite) "Remove from favorites" else "Add to favorites"
                }.clickable {
                    servers = servers.map { if (it.id == s.id) it.copy(favorite = !it.favorite) else it }
                    persistServers()
                }.padding(10.dp)
            )
            Text(
                "Ping", color = Dim, fontSize = 12.sp,
                modifier = Modifier.semantics { contentDescription = "Ping server" }
                    .clickable { pingServer(s) }.padding(10.dp)
            )
            Text(
                "✎", color = Dim, fontSize = 16.sp,
                modifier = Modifier.semantics { contentDescription = "Edit server" }
                    .clickable { serverToEdit = s }.padding(10.dp)
            )
            Text(
                "✕", color = Dim, fontSize = 16.sp,
                modifier = Modifier.semantics { contentDescription = "Delete server" }
                    .clickable { serverToDelete = s }.padding(10.dp)
            )
        }
    }

    // ---------- dialogs (shared) ----------

    @Composable
    private fun PasteDialog(onDismiss: () -> Unit) {
        val ctx = LocalContext.current
        var name by remember { mutableStateOf("") }
        var cc by remember { mutableStateOf("") }
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Add server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(cc, { cc = it.take(2) }, label = { Text("Country code (e.g. US)") }, singleLine = true)
                    OutlinedTextField(text, { text = it }, label = { Text("WireGuard config") }, minLines = 5, maxLines = 8)
                    OutlinedButton(onClick = {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.coerceToText(ctx)?.toString()
                        if (!clip.isNullOrBlank()) text = clip
                        else Toast.makeText(ctx, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                    }) { Text("Paste from clipboard") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (addImportedServer(name, cc.ifBlank { "ZZ" }, text)) onDismiss()
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
    }

    @Composable
    private fun UrlDialog(onDismiss: () -> Unit, onFetch: (String, (String?) -> Unit) -> Unit) {
        var url by remember { mutableStateOf("https://") }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!busy) onDismiss() },
            title = { Text("Import from URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        url, { url = it }, label = { Text("Config URL (https)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    if (error != null) Text(error!!, color = Bad, fontSize = 13.sp)
                    Text("Only https URLs are supported. The response must be a WireGuard .conf file.", color = Dim, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        error = null
                        onFetch(url) { err ->
                            busy = false
                            if (err == null) onDismiss() else error = err
                        }
                    }
                ) { Text(if (busy) "Fetching…" else "Fetch & add") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
        )
    }

    @Composable
    private fun EditDialog(
        server: Server,
        onDismiss: () -> Unit,
        onSave: (String, String) -> Unit,
        onShare: () -> Unit,
        onQr: () -> Unit
    ) {
        var name by remember { mutableStateOf(server.name) }
        var cc by remember { mutableStateOf(server.country) }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Edit server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(cc, { cc = it.take(2) }, label = { Text("Country code (e.g. US)") }, singleLine = true)
                    val ep = ServerStore.endpointOf(server.config)
                    if (!ep.isNullOrBlank()) Text("Endpoint: $ep", color = Dim, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onShare) { Text("Share…") }
                        OutlinedButton(onClick = onQr) { Text("Show QR…") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onSave(name, cc) }) { Text("Save") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
    }

    @Composable
    private fun DeleteDialog(server: Server, isConnected: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Delete server?") },
            text = {
                Text(
                    "“${server.name}” and its stored config will be removed." +
                        if (isConnected) "\n\nIt is currently connected — deleting will disconnect the tunnel." else ""
                )
            },
            confirmButton = { TextButton(onClick = onConfirm) { Text("Delete", color = Bad) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
    }

    @Composable
    private fun ShareDialog(server: Server, onDismiss: () -> Unit, onConfirm: () -> Unit) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Share config?") },
            text = {
                Text(
                    "A WireGuard config contains a PRIVATE KEY. Anyone you share it with " +
                        "can use (and be identified as) this tunnel endpoint.\n\nShare “${server.name}” anyway?"
                )
            },
            confirmButton = { TextButton(onClick = onConfirm) { Text("Share") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
    }

    @Composable
    private fun QrDialog(server: Server, onDismiss: () -> Unit) {
        // Render off the main thread (640x640 pixel fill is ~400k writes).
        var bmp by remember(server.id) { mutableStateOf<Bitmap?>(null) }
        var renderError by remember(server.id) { mutableStateOf<String?>(null) }
        LaunchedEffect(server.id) {
            try {
                bmp = withContext(Dispatchers.IO) { qrBitmap(server.config) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                renderError = e.localizedMessage ?: e.toString()
            }
        }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("QR — ${server.name}") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val bitmap = bmp
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "WireGuard config QR code",
                            modifier = Modifier.size(240.dp).background(Color.White)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Scan with the WireGuard app on another device. Contains a private key — keep it private.",
                            color = Dim, fontSize = 13.sp, textAlign = TextAlign.Center
                        )
                    } else if (renderError != null) {
                        Text("Could not render QR: $renderError", color = Bad)
                    } else {
                        Text("Rendering QR…", color = Dim, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
        )
    }

    private fun qrBitmap(text: String, size: Int = 640): Bitmap {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        // Batch pixel write (setPixels) instead of 409,600 setPixel calls.
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val row = y * size
            for (x in 0 until size) {
                pixels[row + x] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    @Composable
    private fun PassphraseDialog(
        title: String,
        confirmLabel: String,
        requireConfirm: Boolean,
        onDismiss: () -> Unit,
        onConfirm: (String) -> Unit
    ) {
        var pass by remember { mutableStateOf("") }
        var pass2 by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Backups are encrypted with this passphrase (AES-256). " +
                            "If you lose it, the backup cannot be recovered.",
                        color = Dim, fontSize = 13.sp
                    )
                    OutlinedTextField(
                        pass, { pass = it }, label = { Text("Passphrase") }, singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (requireConfirm) {
                        OutlinedTextField(
                            pass2, { pass2 = it }, label = { Text("Repeat passphrase") }, singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (error != null) Text(error!!, color = Bad, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        // Creating a new encrypted backup/link/upload: enforce the
                        // strong minimum. Decrypting (requireConfirm=false) accepts
                        // any length so legacy 6+ char passphrases still work.
                        requireConfirm && pass.length < EncryptedBackup.MIN_PASSPHRASE_LENGTH ->
                            error = "Use at least ${EncryptedBackup.MIN_PASSPHRASE_LENGTH} characters."
                        !requireConfirm && pass.isEmpty() -> error = "Enter the passphrase."
                        requireConfirm && pass != pass2 -> error = "Passphrases do not match."
                        else -> onConfirm(pass)
                    }
                }) { Text(confirmLabel) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
    }

    @Composable
    private fun SplitModeRow(label: String, selected: Boolean, onSelect: () -> Unit) {
        Row(
            Modifier.fillMaxWidth().clickable { onSelect() }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onSelect)
            Text(label)
        }
    }

    @Composable
    private fun AppsPickerDialog(
        initial: Set<String>,
        onDismiss: () -> Unit,
        onDone: (Set<String>) -> Unit
    ) {
        val ctx = LocalContext.current
        var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var selected by remember { mutableStateOf(initial) }
        var appQuery by remember { mutableStateOf("") }

        LaunchedEffect(Unit) {
            val list = withContext(Dispatchers.IO) {
                try {
                    val pm = ctx.packageManager
                    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    pm.queryIntentActivities(intent, 0)
                        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                        .distinctBy { it.first }
                        .sortedBy { it.second.lowercase(Locale.ROOT) }
                } catch (e: Exception) {
                    emptyList()
                }
            }
            apps = list
            loaded = true
        }

        val shown = if (appQuery.isBlank()) apps else apps.filter {
            it.second.contains(appQuery, ignoreCase = true) || it.first.contains(appQuery, ignoreCase = true)
        }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Choose apps") },
            text = {
                Column(Modifier.height(440.dp)) {
                    OutlinedTextField(
                        appQuery, { appQuery = it },
                        placeholder = { Text("Search apps…") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    if (!loaded) {
                        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                    } else if (shown.isEmpty()) {
                        Text("No apps found.", color = Dim)
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(shown, key = { it.first }) { (pkg, label) ->
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable { selected = if (pkg in selected) selected - pkg else selected + pkg }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = pkg in selected,
                                        onCheckedChange = { on ->
                                            selected = if (on) selected + pkg else selected - pkg
                                        }
                                    )
                                    Column {
                                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(pkg, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onDone(selected) }) { Text("Done (${selected.size})") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
    }

    // ---------- Tools tab ----------

    private data class LeakReport(
        val ip: IpInfo?,
        val dnsServers: List<String>,
        val connected: Boolean,
        val ipChanged: Boolean?,
        val ipv6: String? = null
    )

    private data class DoctorRow(
        val label: String,
        val result: String,
        val level: Int, // 0 ok, 1 warn, 2 fail
        val fixTag: String? = null
    )

    private data class EnrichmentInfo(val ip: String, val org: String, val reverseDns: String)

    private suspend fun checkEndpointPort(s: Server): String = withContext(Dispatchers.IO) {
        val hp = ServerStore.endpointHostPort(s.config)
            ?: return@withContext "No endpoint configured for ${s.name}"
        val (host, port) = hp
        val ip = try {
            java.net.InetAddress.getByName(host.trim('[', ']'))
        } catch (e: Exception) {
            return@withContext "Cannot resolve $host: ${e.localizedMessage}"
        }
        val t0 = System.nanoTime()
        val tcpOpen = try {
            java.net.Socket().use { sock ->
                sock.connect(java.net.InetSocketAddress(ip, port), 3000)
                true
            }
        } catch (e: Exception) {
            false
        }
        val tcpMs = (System.nanoTime() - t0) / 1_000_000
        val geo = IpInfoFetcher.fetchInfoForIp(ip.hostAddress ?: host)
        val reverse = try {
            ip.canonicalHostName
        } catch (e: Exception) {
            ""
        }
        buildString {
            appendLine("Server: ${s.name}")
            appendLine("Endpoint: $host:$port")
            appendLine("Resolved IP: ${ip.hostAddress}")
            appendLine("TCP port: ${if (tcpOpen) "Open (${tcpMs} ms)" else "Closed/filtered (WireGuard uses UDP — TCP may be closed while UDP works)"}")
            if (geo != null) {
                appendLine("Location: ${geo.locationText.ifBlank { geo.country }}")
                if (geo.org.isNotBlank()) appendLine("ISP/ASN: ${geo.org}")
            }
            if (reverse.isNotBlank() && reverse != ip.hostAddress) appendLine("Reverse DNS: $reverse")
        }.trim()
    }

    private suspend fun benchmarkDns(): List<Triple<String, String, Long?>> = withContext(Dispatchers.IO) {
        val providers = listOf(
            Triple("Cloudflare", "https://cloudflare-dns.com/dns-query?name=example.com&type=A", "1.1.1.1"),
            Triple("Google", "https://dns.google/resolve?name=example.com&type=A", "8.8.8.8"),
            Triple("Quad9", "https://dns.quad9.net/dns-query?name=example.com&type=A", "9.9.9.9"),
            Triple("AdGuard", "https://dns.adguard-dns.com/dns-query?name=example.com&type=A", "94.140.14.14"),
            Triple("Mullvad", "https://dns.mullvad.net/dns-query?name=example.com&type=A", "10.64.0.1")
        )
        val semaphore = Semaphore(5)
        coroutineScope {
            providers.map { (name, url, configDns) ->
                async {
                    semaphore.withPermit {
                        var best: Long? = null
                        repeat(2) {
                            try {
                                val t0 = System.nanoTime()
                                val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                                    connectTimeout = 6_000
                                    readTimeout = 6_000
                                    setRequestProperty("Accept", "application/dns-json")
                                    setRequestProperty("User-Agent", "MyVPN/2.4")
                                }
                                try {
                                    conn.inputStream.use { it.readBytes() }
                                    val ms = (System.nanoTime() - t0) / 1_000_000
                                    if (best == null || ms < best!!) best = ms
                                } finally {
                                    conn.disconnect()
                                }
                            } catch (_: Exception) {
                            }
                        }
                        Triple(name, configDns, best)
                    }
                }
            }.awaitAll()
        }.sortedBy { it.third ?: Long.MAX_VALUE }
    }

    private suspend fun runDoctorChecks(ctx: Context): List<DoctorRow> = withContext(Dispatchers.IO) {
        val rows = mutableListOf<DoctorRow>()
        val ip = IpInfoFetcher.fetch()
        rows += DoctorRow(
            "Internet",
            ip?.let { "✓ Online — ${it.ip}" } ?: "✗ No internet response",
            if (ip != null) 0 else 2
        )
        val dnsStart = System.nanoTime()
        val dnsOk = try {
            java.net.InetAddress.getByName("example.com")
            true
        } catch (e: Exception) {
            false
        }
        rows += DoctorRow(
            "DNS resolution",
            if (dnsOk) "✓ example.com resolved in ${(System.nanoTime() - dnsStart) / 1_000_000} ms" else "✗ DNS lookup failed",
            if (dnsOk) 0 else 2
        )
        val st = VpnManager.status.value
        rows += when {
            st.state == VpnManager.State.CONNECTED && st.handshakeEpochMillis > 0 ->
                DoctorRow("VPN handshake", "✓ Completed ${formatDuration((System.currentTimeMillis() - st.handshakeEpochMillis) / 1000)} ago", 0)
            st.state == VpnManager.State.CONNECTED ->
                DoctorRow("VPN handshake", "… Waiting — server may be unreachable", 1)
            st.state == VpnManager.State.ERROR ->
                DoctorRow("VPN handshake", "✗ Error: ${st.error}", 2, fixTag = "connect")
            else ->
                DoctorRow("VPN handshake", "Not connected", 1, fixTag = "connect")
        }
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val ignoringBattery = pm.isIgnoringBatteryOptimizations(ctx.packageName)
        rows += DoctorRow(
            "Battery optimization",
            if (ignoringBattery) "✓ Unrestricted — auto-connect is reliable" else "⚠ Restricted — auto-connect/boot may be delayed",
            if (ignoringBattery) 0 else 1,
            fixTag = if (ignoringBattery) null else "battery"
        )
        val clockSkewSec = try {
            val conn = (java.net.URL("https://www.cloudflare.com/cdn-cgi/trace").openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
            }
            try {
                conn.inputStream.use { it.readBytes() }
                val dateHeader = conn.getHeaderField("Date")
                val fmt = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
                fmt.timeZone = java.util.TimeZone.getTimeZone("GMT")
                val serverTime = fmt.parse(dateHeader)?.time
                if (serverTime == null) null else kotlin.math.abs(System.currentTimeMillis() - serverTime) / 1000
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
        rows += DoctorRow(
            "Device clock sync",
            when {
                clockSkewSec == null -> "Couldn't verify against server time"
                clockSkewSec < 120 -> "✓ In sync (skew ${clockSkewSec}s)"
                else -> "⚠ Clock skew ${clockSkewSec}s — TLS/VPN may fail; enable automatic time"
            },
            if (clockSkewSec != null && clockSkewSec < 120) 0 else 1
        )
        rows
    }

    private fun hasUsageAccess(ctx: Context): Boolean {
        return try {
            val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
            if (Build.VERSION.SDK_INT >= 29) {
                appOps.unsafeCheckOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), ctx.packageName
                ) == android.app.AppOpsManager.MODE_ALLOWED
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), ctx.packageName
                ) == android.app.AppOpsManager.MODE_ALLOWED
            }
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun loadPerAppStats(ctx: Context): List<Triple<String, String, Long>> =
        withContext(Dispatchers.IO) {
            try {
                // NetworkStatsManager is a hidden system API; TrafficStats per-UID
                // counters are public (totals since boot, needs Usage Access for other apps).
                val pm = ctx.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val launchables = pm.queryIntentActivities(intent, 0)
                    .mapNotNull { resolve ->
                        try {
                            val pkg = resolve.activityInfo.packageName
                            val uid = resolve.activityInfo.applicationInfo.uid
                            val label = resolve.loadLabel(pm).toString()
                            Triple(label, pkg, uid)
                        } catch (e: Exception) {
                            null
                        }
                    }
                    .distinctBy { it.second }
                launchables.map { (label, pkg, uid) ->
                    val rx = TrafficStats.getUidRxBytes(uid)
                    val tx = TrafficStats.getUidTxBytes(uid)
                    val total = (if (rx < 0) 0 else rx) + (if (tx < 0) 0 else tx)
                    Triple(label, pkg, total)
                }
                    .filter { it.third > 0 }
                    .sortedByDescending { it.third }
                    .take(10)
            } catch (e: Exception) {
                AppLog.add("PerAppStats", "failed: ${e.localizedMessage}")
                emptyList()
            }
        }

    private fun bestSpeedConnect() {
        if (bestSpeedRunning || servers.isEmpty()) return
        bestSpeedRunning = true
        lifecycleScope.launch {
            try {
                val pinged = pingAllMs(servers)
                val top = pinged.entries.filter { it.value != null }
                    .sortedBy { (id, ms) -> ServerScoreStore.score(scores[id], ms) }
                    .take(3)
                    .mapNotNull { (id, _) -> servers.firstOrNull { it.id == id } }
                if (top.isEmpty()) {
                    toast("No reachable servers to benchmark")
                    return@launch
                }
                toast("Benchmarking ${top.size} fastest server(s) by real download speed…")
                var best: Server? = null
                var bestDown = 0.0
                for (cand in top) {
                    selectedId = cand.id
                    startConnect(cand, requestNotification = false)
                    var waited = 0L
                    var connected = false
                    while (waited < 15_000) {
                        delay(500)
                        waited += 500
                        val st = VpnManager.status.value
                        if (st.state == VpnManager.State.CONNECTED && st.handshakeEpochMillis > 0) {
                            connected = true
                            break
                        }
                        if (st.state == VpnManager.State.ERROR) break
                    }
                    if (connected) {
                        val d = SpeedTester.measureDownloadOnly()
                        AppLog.add("BestSpeed", "${cand.name} down=$d Mbps")
                        if (d != null && d > bestDown) {
                            bestDown = d
                            best = cand
                        }
                    }
                    VpnManager.disconnect(this@MainActivity)
                    delay(1200)
                }
                val winner = best
                if (winner != null) {
                    selectedId = winner.id
                    toast("Fastest: ${winner.name} (${String.format(Locale.US, "%.1f", bestDown)} Mbps)")
                    startConnect(winner, requestNotification = false)
                } else {
                    toast("No server completed a benchmark download")
                }
            } finally {
                bestSpeedRunning = false
            }
        }
    }

    private suspend fun runStreamingChecks(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val services = listOf(
            Triple(
                "Netflix", "https://www.netflix.com/title/80018499",
                listOf("not available in your country", "isn't available in your country", "not available on netflix")
            ),
            Triple(
                "BBC iPlayer", "https://www.bbc.co.uk/iplayer",
                listOf("only available in the uk", "not available in your country")
            ),
            Triple(
                "Hulu", "https://www.hulu.com",
                listOf("not available in your region", "only available in the united states")
            ),
            Triple(
                "Disney+", "https://www.disneyplus.com",
                listOf("not available in your country", "isn't available in your country")
            )
        )
        services.map { (name, urlStr, phrases) ->
            try {
                val conn = (java.net.URL(urlStr).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 12_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android) MyVPN/2.3")
                }
                try {
                    val code = conn.responseCode
                    val stream = if (code >= 400) conn.errorStream ?: conn.inputStream else conn.inputStream
                    val body = stream?.use { input ->
                        val buf = java.io.ByteArrayOutputStream()
                        val tmp = ByteArray(8192)
                        var total = 0
                        while (total < 200_000) {
                            val n = input.read(tmp)
                            if (n < 0) break
                            buf.write(tmp, 0, n)
                            total += n
                        }
                        buf.toByteArray().decodeToString().lowercase(Locale.ROOT)
                    } ?: ""
                    val blocked = code == 404 || phrases.any { it in body }
                    name to when {
                        blocked -> "Blocked in this region"
                        code in 200..399 -> "Available ✓"
                        else -> "HTTP $code"
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                name to "Check failed"
            }
        }
    }

    @Composable
    private fun ToolsTab(status: VpnManager.Status, systemStatus: VpnManager.SystemVpnStatus) {
        val ctx = LocalContext.current
        var speedRunning by remember { mutableStateOf(false) }
        var speedPhase by remember { mutableStateOf("") }
        var speedResult by remember { mutableStateOf<SpeedResult?>(null) }
        var leakRunning by remember { mutableStateOf(false) }
        var leakResult by remember { mutableStateOf<LeakReport?>(null) }
        var dnsBenchRunning by remember { mutableStateOf(false) }
        var privacyHistory by remember { mutableStateOf(PrivacyHistory.load(ctx)) }
        var portCheckRunning by remember { mutableStateOf(false) }
        var portCheckResult by remember { mutableStateOf<String?>(null) }
        var hubPriv by remember { mutableStateOf("") }
        var hubPub by remember { mutableStateOf("") }
        var hubAddr by remember { mutableStateOf("10.0.0.1/24") }
        var hubPort by remember { mutableStateOf("51820") }
        var hubIface by remember { mutableStateOf("eth0") }
        var hubOutput by remember { mutableStateOf("") }
        val hubPeers = remember {
            androidx.compose.runtime.mutableStateListOf(
                Triple("laptop", "", "10.0.0.2/32"),
                Triple("phone", "", "10.0.0.3/32")
            )
        }
        var dnsBenchResults by remember { mutableStateOf<List<Triple<String, String, Long?>>>(emptyList()) }
        var doctorRunning by remember { mutableStateOf(false) }
        var doctorRows by remember { mutableStateOf<List<DoctorRow>>(emptyList()) }
        var perAppRunning by remember { mutableStateOf(false) }
        var perAppRows by remember { mutableStateOf<List<Triple<String, String, Long>>>(emptyList()) }
        var speedHistory by remember { mutableStateOf(SpeedHistory.load(ctx)) }
        var streamRunning by remember { mutableStateOf(false) }
        var streamResults by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var logTick by remember { mutableStateOf(0) }
        var showMullvad by remember { mutableStateOf(false) }

        // Config generator state
        var genName by remember { mutableStateOf("My server") }
        var genCc by remember { mutableStateOf("") }
        var genServerPub by remember { mutableStateOf("") }
        var genEndpoint by remember { mutableStateOf("") }
        var genAddress by remember { mutableStateOf("10.0.0.2/32") }
        var genAllowedPreset by remember { mutableStateOf("full") }
        var genAllowedCustom by remember { mutableStateOf("0.0.0.0/0, ::/0") }
        var genDns by remember { mutableStateOf("") }
        var genMtu by remember { mutableStateOf("") }
        var genPrivKey by remember { mutableStateOf("") }
        var genPubKey by remember { mutableStateOf("") }
        var genPsk by remember { mutableStateOf("") }
        var genError by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(Unit) { while (true) { delay(4000); logTick++ } }
        val logsSnapshot = remember(logTick, tab) { AppLog.snapshot() }

        LazyColumn(
            Modifier.fillMaxSize()
                .padding(WindowInsets.systemBars.asPaddingValues())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Spacer(Modifier.height(18.dp))
                Text("Tools", color = OnBg, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("Diagnostics, testing and utilities", color = Dim, fontSize = 13.sp)
            }

            // --- Privacy score ---
            item {
                val connectedNow = status.state == VpnManager.State.CONNECTED
                val scoreParts = listOf(
                    "VPN tunnel" to if (connectedNow) 30 else 0,
                    "Always-On VPN" to when (systemStatus.alwaysOn) { true -> 15; null -> 5; false -> 0 },
                    "Lockdown (kill switch)" to when (systemStatus.lockdown) { true -> 15; null -> 5; false -> 0 },
                    "App lock" to if (settings.appLockEnabled) 10 else 0,
                    "Custom DNS" to if (settings.dnsOverride.isNotBlank()) 10 else 4,
                    "Leak test" to when {
                        leakResult?.ipChanged == true -> 10
                        leakResult != null && leakResult!!.connected -> 0
                        else -> 5
                    }
                )
                val rawScore = scoreParts.sumOf { it.second }
                val privacyScore = (rawScore * 100 / 90).coerceIn(0, 100)
                ToolCard {
                    Text("🛡️  Privacy score", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize()) {
                                val stroke = 10.dp.toPx()
                                drawArc(
                                    color = Subtle.copy(alpha = 0.5f), startAngle = 135f, sweepAngle = 270f,
                                    useCenter = false,
                                    topLeft = Offset(stroke / 2, stroke / 2),
                                    size = Size(size.width - stroke, size.height - stroke),
                                    style = Stroke(stroke, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = when {
                                        privacyScore >= 80 -> Accent
                                        privacyScore >= 50 -> Warn
                                        else -> Bad
                                    },
                                    startAngle = 135f, sweepAngle = 270f * privacyScore / 100f,
                                    useCenter = false,
                                    topLeft = Offset(stroke / 2, stroke / 2),
                                    size = Size(size.width - stroke, size.height - stroke),
                                    style = Stroke(stroke, cap = StrokeCap.Round)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$privacyScore", color = OnBg, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                Text("/ 100", color = Dim, fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    scoreParts.forEach { (label, pts) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(label, color = Dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text("+$pts", color = if (pts > 0) Accent else Dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        when {
                            privacyScore >= 80 -> "Excellent — your setup is well protected."
                            privacyScore >= 50 -> "Good baseline — connect the VPN and enable Always-On to level up."
                            else -> "Connect the VPN, then run the leak test below for the full picture."
                        },
                        color = Dim, fontSize = 12.sp
                    )
                    LaunchedEffect(privacyScore) {
                        privacyHistory = PrivacyHistory.record(ctx, privacyScore)
                    }
                    if (privacyHistory.size >= 2) {
                        Spacer(Modifier.height(10.dp))
                        Text("Score history (last ${privacyHistory.size} days)", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                            val w = size.width / privacyHistory.size.coerceAtLeast(1)
                            val bw = (w * 0.62f).coerceAtMost(30.dp.toPx())
                            privacyHistory.forEachIndexed { i, (_, sc) ->
                                val h = (sc / 100f) * (size.height - 6.dp.toPx())
                                val left = i * w + (w - bw) / 2f
                                drawRoundRect(
                                    color = Accent.copy(alpha = if (i == privacyHistory.lastIndex) 1f else 0.55f),
                                    topLeft = Offset(left, size.height - h),
                                    size = Size(bw, h.coerceAtLeast(3f)),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(5f, 5f)
                                )
                            }
                        }
                    }
                }
            }

            // --- Speed test ---
            item {
                ToolCard {
                    Text("🚀  Speed test", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    val down = speedResult?.downloadMbps ?: 0.0
                    val frac by animateFloatAsState(
                        targetValue = (down / 100.0).toFloat().coerceIn(0f, 1f),
                        animationSpec = tween(700), label = "gauge"
                    )
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize()) {
                                val stroke = 11.dp.toPx()
                                drawArc(
                                    color = Subtle.copy(alpha = 0.5f), startAngle = 135f, sweepAngle = 270f,
                                    useCenter = false,
                                    topLeft = Offset(stroke / 2, stroke / 2),
                                    size = Size(size.width - stroke, size.height - stroke),
                                    style = Stroke(stroke, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = Accent, startAngle = 135f, sweepAngle = 270f * frac,
                                    useCenter = false,
                                    topLeft = Offset(stroke / 2, stroke / 2),
                                    size = Size(size.width - stroke, size.height - stroke),
                                    style = Stroke(stroke, cap = StrokeCap.Round)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    speedResult?.downloadMbps?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                                    color = OnBg, fontSize = 26.sp, fontWeight = FontWeight.Bold
                                )
                                Text("Mbps download", color = Dim, fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        SpeedStat("Ping", speedResult?.pingMs?.let { "$it ms" } ?: "—")
                        SpeedStat("Upload", speedResult?.uploadMbps?.let { String.format(Locale.US, "%.1f Mbps", it) } ?: "—")
                        SpeedStat("Phase", if (speedRunning) speedPhase.ifBlank { "Running…" } else "Idle")
                    }
                    if (speedHistory.isEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("No speed tests yet — tap Run to measure Ping/Download/Upload.", color = Dim, fontSize = 12.sp)
                    }
                    if (speedHistory.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Download history (last ${speedHistory.size} runs)", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        val recentHist = speedHistory.take(12).reversed()
                        val maxDown = (recentHist.maxOfOrNull { it.downloadMbps ?: 0.0 } ?: 1.0).coerceAtLeast(0.1)
                        Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                            val barW = size.width / recentHist.size.coerceAtLeast(1)
                            val bw = (barW * 0.62f).coerceAtMost(30.dp.toPx())
                            recentHist.forEachIndexed { i, r ->
                                val h = ((r.downloadMbps ?: 0.0) / maxDown * (size.height - 6.dp.toPx())).toFloat()
                                val left = i * barW + (barW - bw) / 2f
                                drawRoundRect(
                                    color = Accent.copy(alpha = if (i == recentHist.lastIndex) 1f else 0.55f),
                                    topLeft = Offset(left, size.height - h),
                                    size = Size(bw, h.coerceAtLeast(3f)),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(5f, 5f)
                                )
                            }
                        }
                    }
                    if (speedResult?.error != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(speedResult!!.error!!, color = Bad, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (speedRunning) return@Button
                            speedRunning = true
                            speedResult = null
                            speedPhase = "Starting…"
                            lifecycleScope.launch {
                                val r = SpeedTester.run { phase -> speedPhase = phase }
                                speedResult = r
                                speedHistory = SpeedHistory.add(ctx, r)
                                speedRunning = false
                                speedPhase = ""
                                AppLog.add("SpeedTest", "ping=${r.pingMs} down=${r.downloadMbps} up=${r.uploadMbps} err=${r.error}")
                            }
                        },
                        enabled = !speedRunning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (speedRunning) "Testing…" else "Run speed test") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { bestSpeedConnect() },
                        enabled = !bestSpeedRunning && !speedRunning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (bestSpeedRunning) "Benchmarking servers…" else "⚡ Best-speed connect (tests top 3)") }
                }
            }

            // --- Leak test ---
            item {
                ToolCard {
                    Text("🛡️  Leak test", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Checks your public IP/location, the DNS servers actually in use, and whether your IP changed after connecting.",
                        color = Dim, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    val leak = leakResult
                    if (leak == null && !leakRunning) {
                        Text("Not run yet — tap Run leak test below. For an IP-change comparison, note your IP, connect the VPN, then run again.", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(8.dp))
                    }
                    if (leak != null) {
                        LeakRow("Public IP", leak.ip?.let { "${it.ip} — ${it.locationText}" } ?: "lookup failed",
                            ok = leak.ip != null)
                        when {
                            leak.connected && leak.ipChanged == true ->
                                LeakRow("IP change", "✓ IP changed after connecting — traffic is routed via VPN", ok = true)
                            leak.connected && leak.ipChanged == false ->
                                LeakRow("IP change", "⚠ IP did not change — possible leak, check AllowedIPs", ok = false)
                            leak.connected ->
                                LeakRow("IP change", "No pre-connect IP recorded — run again after reconnecting", ok = null)
                            else ->
                                LeakRow("IP change", "Connect the VPN, then run again to compare (before: ${ipBeforeConnect ?: "unknown"})", ok = null)
                        }
                        LeakRow(
                            "DNS servers in use",
                            leak.dnsServers.joinToString(", ").ifBlank { "unknown" },
                            ok = leak.dnsServers.isNotEmpty()
                        )
                        LeakRow(
                            "Tunnel",
                            if (leak.connected) "✓ Connected (${status.serverName})" else "Not connected",
                            ok = leak.connected
                        )
                        val v6Route = servers.firstOrNull { it.id == status.serverId }?.config?.contains("::/0") == true
                        LeakRow(
                            "IPv6",
                            when {
                                leak.ipv6 == null -> "Not reachable (no IPv6 leak)"
                                leak.connected && !v6Route -> "⚠ IPv6 reachable but server has no ::/0 route: ${leak.ipv6}"
                                leak.connected -> "IPv6 routed via tunnel: ${leak.ipv6}"
                                else -> "IPv6: ${leak.ipv6}"
                            },
                            ok = when {
                                leak.ipv6 == null -> true
                                leak.connected && !v6Route -> false
                                else -> true
                            }
                        )
                        Text(
                            "WebRTC in browsers uses the system network route, so it follows the VPN like other traffic.",
                            color = Dim, fontSize = 11.sp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (leakRunning) return@Button
                            leakRunning = true
                            lifecycleScope.launch(Dispatchers.IO) {
                                val info = IpInfoFetcher.fetch()
                                val connNow = VpnManager.status.value.state == VpnManager.State.CONNECTED
                                val dns = try {
                                    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                                    cm.getLinkProperties(cm.activeNetwork)?.dnsServers
                                        ?.mapNotNull { it.hostAddress } ?: emptyList()
                                } catch (e: Exception) {
                                    emptyList()
                                }
                                val changed = if (info != null && ipBeforeConnect != null) info.ip != ipBeforeConnect else null
                                val ipv6 = IpInfoFetcher.fetchIpv6()
                                withContext(Dispatchers.Main) {
                                    leakResult = LeakReport(info, dns, connNow, changed, ipv6)
                                    leakRunning = false
                                }
                                AppLog.add("LeakTest", "ip=${info?.ip} dns=${dns.joinToString(",")} changed=$changed")
                            }
                        },
                        enabled = !leakRunning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (leakRunning) "Checking…" else "Run leak test") }
                }
            }

            // --- DNS benchmark ---
            item {
                ToolCard {
                    Text("🌐  DNS benchmark", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Measures each resolver's response time from this phone. Tap Use on the fastest to apply it at connect time.",
                        color = Dim, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    dnsBenchResults.forEach { (name, configDns, ms) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(name, color = OnBg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(configDns, color = Dim, fontSize = 11.sp)
                            }
                            Text(
                                ms?.let { "$it ms" } ?: "timeout",
                                color = if (ms == null) Bad else Accent, fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                enabled = ms != null,
                                onClick = {
                                    saveSettingsAndReconnect(settings.copy(dnsOverride = configDns))
                                }
                            ) { Text("Use", fontSize = 12.sp) }
                        }
                    }
                    if (dnsBenchResults.isEmpty()) {
                        Text("No results yet.", color = Dim, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (dnsBenchRunning) return@Button
                            dnsBenchRunning = true
                            lifecycleScope.launch {
                                dnsBenchResults = benchmarkDns()
                                dnsBenchRunning = false
                                AppLog.add("DnsBench", dnsBenchResults.joinToString { "${it.first}=${it.third}ms" })
                            }
                        },
                        enabled = !dnsBenchRunning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (dnsBenchRunning) "Benchmarking…" else "Benchmark DNS resolvers") }
                }
            }

            // --- Streaming unlock test ---
            item {
                ToolCard {
                    Text("🎬  Streaming unlock test", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Probes each service from your current exit IP" +
                            (ipInfo?.let { " (${it.country.ifBlank { it.countryCode }})" } ?: "") +
                            ". Indicative only — providers change their checks often.",
                        color = Dim, fontSize = 12.sp
                    )
                    if (streamResults.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        streamResults.forEach { (name, result) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text(name, color = OnBg, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                Text(
                                    result,
                                    color = when (result) {
                                        "Available ✓" -> Accent
                                        "Blocked in this region" -> Bad
                                        else -> Dim
                                    },
                                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (streamRunning) return@Button
                            streamRunning = true
                            lifecycleScope.launch {
                                streamResults = runStreamingChecks()
                                streamRunning = false
                                AppLog.add("Streaming", streamResults.joinToString { "${it.first}=${it.second}" })
                            }
                        },
                        enabled = !streamRunning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (streamRunning) "Checking services…" else "Run streaming test") }
                }
            }

            // --- Usage stats + history ---
            item {
                ToolCard {
                    Text("📊  Usage & history", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    val totalBytes = history.sumOf { it.rx + it.tx }
                    val totalSecs = history.sumOf { it.durationSec }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        SpeedStat("Sessions", "${history.size}")
                        SpeedStat("Connected", formatDuration(totalSecs))
                        SpeedStat("Data used", formatBytes(totalBytes))
                    }
                    Spacer(Modifier.height(12.dp))
                    if (history.isEmpty()) {
                        Text("No completed sessions yet. Connect and disconnect to build history.", color = Dim, fontSize = 12.sp)
                    } else {
                        val recent = history.take(14)
                        val maxBytes = (recent.maxOfOrNull { it.rx + it.tx } ?: 1L).coerceAtLeast(1L)
                        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                            val barW = size.width / recent.size.coerceAtLeast(1)
                            val bw = (barW * 0.62f).coerceAtMost(34.dp.toPx())
                            recent.forEachIndexed { i, e ->
                                val h = ((e.rx + e.tx).toFloat() / maxBytes) * (size.height - 18f)
                                val left = i * barW + (barW - bw) / 2f
                                drawRoundRect(
                                    color = Accent.copy(alpha = if (i == 0) 1f else 0.55f),
                                    topLeft = Offset(left, size.height - h),
                                    size = Size(bw, h.coerceAtLeast(3f)),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                                )
                            }
                        }
                        Text("Last ${recent.size} sessions (newest on the left)", color = Dim, fontSize = 11.sp)
                        Spacer(Modifier.height(8.dp))
                        val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
                        history.take(10).forEach { e ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(e.serverName, color = OnBg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(fmt.format(Date(e.ts)), color = Dim, fontSize = 11.sp)
                                }
                                Text(
                                    "${formatDuration(e.durationSec)} • ↓${formatBytes(e.rx)} ↑${formatBytes(e.tx)}",
                                    color = Dim, fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // --- Per-app traffic ---
            item {
                ToolCard {
                    Text("📱  Per-app traffic (since boot)", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    if (!hasUsageAccess(ctx)) {
                        Text(
                            "Android requires Usage Access permission to show other apps' traffic totals.",
                            color = Dim, fontSize = 12.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            try {
                                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            } catch (_: Exception) {
                                toast("Open Android Settings → Apps → Special access → Usage access")
                            }
                        }) { Text("Grant usage access") }
                    } else {
                        if (perAppRows.isEmpty()) {
                            Text("Tap load to measure per-app totals since boot.", color = Dim, fontSize = 12.sp)
                        }
                        perAppRows.forEach { (label, pkg, bytes) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(label, color = OnBg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(pkg, color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(formatBytes(bytes), color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (perAppRunning) return@Button
                                perAppRunning = true
                                lifecycleScope.launch {
                                    perAppRows = loadPerAppStats(ctx)
                                    perAppRunning = false
                                }
                            },
                            enabled = !perAppRunning,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text(if (perAppRunning) "Loading…" else "Load per-app traffic") }
                    }
                }
            }

            // --- Logs ---
            item {
                ToolCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("📋  Diagnostics log", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { shareText("MyVPN diagnostics", AppLog.exportText()) }) { Text("Share") }
                        TextButton(onClick = { AppLog.clear(); logTick++ }) { Text("Clear", color = Bad) }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (logsSnapshot.isEmpty()) {
                        Text("No log entries this session yet.", color = Dim, fontSize = 12.sp)
                    } else {
                        val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
                        logsSnapshot.takeLast(14).forEach { e ->
                            Text(
                                "${fmt.format(Date(e.time))} [${e.tag}] ${e.message}",
                                color = Dim, fontSize = 11.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // --- Config audit ---
            item {
                val audits = remember(servers) { ConfigAudit.auditAll(servers) }
                val sorted = servers.sortedBy { audits[it.id]?.score ?: 100 }
                ToolCard {
                    Text("🔍  Config audit", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Grades every stored config A–F: IPv6 leaks, missing DNS, MTU, keepalive, duplicate endpoints.",
                        color = Dim, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    if (sorted.isEmpty()) {
                        Text("No servers to audit yet.", color = Dim, fontSize = 12.sp)
                    } else {
                        val weak = sorted.count { (audits[it.id]?.grade ?: "A") in listOf("C", "D", "F") }
                        Text("${sorted.size} audited • $weak need attention", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        sorted.take(12).forEach { srv ->
                            val a = audits[srv.id] ?: return@forEach
                            val gradeColor = when (a.grade) {
                                "A" -> Accent
                                "B" -> Color(0xFF22D3EE)
                                "C" -> Warn
                                "D" -> Color(0xFFFB923C)
                                else -> Bad
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable { serverToDetails = srv }.padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                                        .background(gradeColor.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(a.grade, color = gradeColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(srv.name, color = OnBg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (a.issues.isEmpty()) "No issues found (${a.score}/100)"
                                        else a.issues.joinToString(" • "),
                                        color = Dim, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text("${a.score}", color = gradeColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // --- Port checker ---
            item {
                val target = servers.firstOrNull { it.id == selectedId }
                    ?: servers.firstOrNull { it.id == settings.lastServerId }
                    ?: servers.firstOrNull()
                ToolCard {
                    Text("🔎  Port checker", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Tests the selected server's endpoint port (TCP probe + resolved IP + ISP). " +
                            "WireGuard speaks UDP, so a closed TCP port doesn't mean the server is down.",
                        color = Dim, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Server: ${target?.name ?: "none selected — pick one in Servers"}",
                        color = OnBg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                    )
                    if (portCheckResult != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(portCheckResult!!, color = Dim, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val srv = target ?: return@Button
                            portCheckRunning = true
                            lifecycleScope.launch {
                                portCheckResult = checkEndpointPort(srv)
                                portCheckRunning = false
                            }
                        },
                        enabled = target != null && !portCheckRunning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (portCheckRunning) "Checking…" else "Check endpoint port") }
                }
            }

            // --- Connection Doctor ---
            item {
                ToolCard {
                    Text("🩺  Connection Doctor", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("One-tap checklist: internet, DNS, handshake, battery and clock sync.", color = Dim, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    doctorRows.forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when (row.level) { 0 -> "✓"; 1 -> "⚠"; else -> "✗" },
                                color = when (row.level) { 0 -> Accent; 1 -> Warn; else -> Bad },
                                fontSize = 15.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(row.label, color = OnBg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(row.result, color = Dim, fontSize = 12.sp)
                            }
                            if (row.fixTag == "battery") {
                                OutlinedButton(onClick = {
                                    try {
                                        startActivity(
                                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                                .setData(Uri.parse("package:$packageName"))
                                        )
                                    } catch (_: Exception) {
                                        toast("Open Android Settings → Battery → MyVPN → Unrestricted")
                                    }
                                }) { Text("Fix", fontSize = 12.sp) }
                            } else if (row.fixTag == "connect") {
                                OutlinedButton(onClick = {
                                    // Actually connect (previously this only switched tabs).
                                    val target = servers.firstOrNull { it.id == selectedId }
                                        ?: servers.firstOrNull { it.id == settings.lastServerId }
                                        ?: servers.firstOrNull()
                                    if (target != null) {
                                        tab = Tab.HOME
                                        startConnect(target)
                                    } else tab = Tab.HOME
                                }) { Text("Connect", fontSize = 12.sp) }
                            }
                        }
                    }
                    if (doctorRows.isEmpty()) {
                        Text("Not run yet this session.", color = Dim, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (doctorRunning) return@Button
                            doctorRunning = true
                            lifecycleScope.launch {
                                doctorRows = runDoctorChecks(ctx)
                                doctorRunning = false
                            }
                        },
                        enabled = !doctorRunning,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (doctorRunning) "Diagnosing…" else "Run Connection Doctor") }
                }
            }

            // --- Config generator ---
            item {
                ToolCard {
                    Text("🔑  Create a WireGuard config", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Generate a client config for your own server/router. Give the server only your PUBLIC key.",
                        color = Dim, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(genName, { genName = it }, label = { Text("Server name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            genCc, { genCc = it.take(2) }, label = { Text("Country (US)") },
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            genAddress, { genAddress = it }, label = { Text("Tunnel IP") },
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        genServerPub, { genServerPub = it }, label = { Text("Server public key") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        genEndpoint, { genEndpoint = it }, label = { Text("Endpoint (host:port)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Route through tunnel:", color = Dim, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SortChip("All traffic", genAllowedPreset == "full") { genAllowedPreset = "full" }
                        SortChip("LAN only", genAllowedPreset == "lan") { genAllowedPreset = "lan" }
                        SortChip("Custom", genAllowedPreset == "custom") { genAllowedPreset = "custom" }
                    }
                    if (genAllowedPreset == "custom") {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            genAllowedCustom, { genAllowedCustom = it },
                            label = { Text("AllowedIPs") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("DNS:", color = Dim, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SortChip("Config default", genDns == "") { genDns = "" }
                        SortChip("Cloudflare", genDns == "1.1.1.1") { genDns = "1.1.1.1" }
                        SortChip("Quad9", genDns == "9.9.9.9") { genDns = "9.9.9.9" }
                        SortChip("AdGuard", genDns == "94.140.14.14") { genDns = "94.140.14.14" }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        genMtu, { genMtu = it.filter { c -> c.isDigit() } },
                        label = { Text("MTU (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            genPsk, { genPsk = it },
                            label = { Text("PresharedKey (optional)") },
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = {
                            genPsk = com.wireguard.crypto.KeyPair().privateKey.toBase64()
                        }) { Text("Generate", fontSize = 12.sp) }
                    }
                    Text(
                        "If set, your server's peer must use the same preshared key.",
                        color = Dim, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val kp = com.wireguard.crypto.KeyPair()
                            genPrivKey = kp.privateKey.toBase64()
                            genPubKey = kp.publicKey.toBase64()
                            genError = null
                        }, modifier = Modifier.weight(1f)) { Text("Generate keypair", fontSize = 13.sp) }
                        Button(
                            onClick = {
                                if (genServerPub.isBlank() || genEndpoint.isBlank()) {
                                    genError = "Server public key and endpoint are required."
                                    return@Button
                                }
                                if (genPrivKey.isBlank()) {
                                    val kp = com.wireguard.crypto.KeyPair()
                                    genPrivKey = kp.privateKey.toBase64()
                                    genPubKey = kp.publicKey.toBase64()
                                }
                                val allowed = when (genAllowedPreset) {
                                    "lan" -> "10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16"
                                    "custom" -> genAllowedCustom.ifBlank { "0.0.0.0/0, ::/0" }
                                    else -> "0.0.0.0/0, ::/0"
                                }
                                val cfg = buildString {
                                    appendLine("[Interface]")
                                    appendLine("PrivateKey = $genPrivKey")
                                    appendLine("Address = ${genAddress.ifBlank { "10.0.0.2/32" }}")
                                    if (genDns.isNotBlank()) appendLine("DNS = $genDns")
                                    genMtu.toIntOrNull()?.let { appendLine("MTU = $it") }
                                    appendLine()
                                    appendLine("[Peer]")
                                    appendLine("PublicKey = ${genServerPub.trim()}")
                                    appendLine("AllowedIPs = $allowed")
                                    if (genPsk.isNotBlank()) appendLine("PresharedKey = ${genPsk.trim()}")
                                    appendLine("Endpoint = ${genEndpoint.trim()}")
                                    appendLine("PersistentKeepalive = 25")
                                }
                                try {
                                    ServerStore.validate(cfg)
                                } catch (e: Exception) {
                                    genError = "Invalid config: ${e.localizedMessage}"
                                    return@Button
                                }
                                genError = null
                                if (addImportedServer(genName.ifBlank { "Generated" }, genCc.ifBlank { "ZZ" }, cfg)) {
                                    val created = servers.firstOrNull { it.config.trim() == cfg.trim() }
                                    if (created != null) serverForQr = created
                                    AppLog.add("Generator", "created config for ${genName}")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Create & show QR", fontSize = 13.sp) }
                    }
                    if (genPubKey.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Your public key (give this to the server):", color = Dim, fontSize = 12.sp)
                        Text(
                            genPubKey, color = Accent, fontSize = 12.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        )
                    }
                    if (genError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(genError!!, color = Bad, fontSize = 12.sp)
                    }
                }
            }

            // --- Server-side (hub) config builder ---
            item {
                ToolCard {
                    Text("🖥️  Server-side config builder", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Generates a hub `wg0.conf` for your own VPS/router with iptables forwarding, one peer per client.",
                        color = Dim, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            hubAddr, { hubAddr = it }, label = { Text("Hub address") },
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            hubPort, { hubPort = it.filter { c -> c.isDigit() } },
                            label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            hubIface, { hubIface = it }, label = { Text("WAN iface") },
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = {
                            val kp = com.wireguard.crypto.KeyPair()
                            hubPriv = kp.privateKey.toBase64()
                            hubPub = kp.publicKey.toBase64()
                        }) { Text("Generate server keypair", fontSize = 13.sp) }
                        if (hubPub.isNotBlank()) {
                            Spacer(Modifier.width(10.dp))
                            Text("Hub public key saved in config below", color = Accent, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Peers:", color = Dim, fontSize = 12.sp)
                    hubPeers.forEachIndexed { idx, (pName, pPub, pAllowed) ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                pName, { hubPeers[idx] = Triple(it, pPub, pAllowed) },
                                label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                pPub, { hubPeers[idx] = Triple(pName, it, pAllowed) },
                                label = { Text("Public key") }, singleLine = true, modifier = Modifier.weight(1.6f)
                            )
                            OutlinedTextField(
                                pAllowed, { hubPeers[idx] = Triple(pName, pPub, it) },
                                label = { Text("AllowedIPs") }, singleLine = true, modifier = Modifier.weight(1f)
                            )
                            Text(
                                "✕", color = Bad, fontSize = 16.sp,
                                modifier = Modifier.clickable { hubPeers.removeAt(idx) }.padding(6.dp)
                            )
                        }
                    }
                    OutlinedButton(onClick = {
                        hubPeers += Triple("peer${hubPeers.size + 1}", "", "10.0.0.${hubPeers.size + 2}/32")
                    }) { Text("＋ Add peer") }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (hubPriv.isBlank()) {
                                val kp = com.wireguard.crypto.KeyPair()
                                hubPriv = kp.privateKey.toBase64()
                                hubPub = kp.publicKey.toBase64()
                            }
                            val iface = hubIface.ifBlank { "eth0" }
                            hubOutput = buildString {
                                appendLine("# MyVPN hub wg0.conf — install as /etc/wireguard/wg0.conf, then: wg-quick up wg0")
                                appendLine("[Interface]")
                                appendLine("PrivateKey = $hubPriv")
                                appendLine("Address = ${hubAddr.ifBlank { "10.0.0.1/24" }}")
                                appendLine("ListenPort = ${hubPort.toIntOrNull() ?: 51820}")
                                appendLine("SaveConfig = false")
                                appendLine("PostUp = iptables -A FORWARD -i %i -o $iface -j ACCEPT; iptables -A FORWARD -i $iface -o %i -j ACCEPT; iptables -t nat -A POSTROUTING -o $iface -j MASQUERADE")
                                appendLine("PostDown = iptables -D FORWARD -i %i -o $iface -j ACCEPT; iptables -D FORWARD -i $iface -o %i -j ACCEPT; iptables -t nat -D POSTROUTING -o $iface -j MASQUERADE")
                                hubPeers.forEach { (pName, pPub, pAllowed) ->
                                    if (pPub.isNotBlank()) {
                                        appendLine()
                                        appendLine("[Peer]")
                                        appendLine("# $pName")
                                        appendLine("PublicKey = ${pPub.trim()}")
                                        appendLine("AllowedIPs = ${pAllowed.trim()}")
                                    }
                                }
                                appendLine()
                                appendLine("# Client hint: PrivateKey=<client key>, PublicKey=${hubPub.ifBlank { "<hub public key>" }},")
                                appendLine("# Endpoint=<this server public IP>:${hubPort.toIntOrNull() ?: 51820}, AllowedIPs=0.0.0.0/0, ::/0, DNS=1.1.1.1")
                            }.trim()
                            AppLog.add("HubBuilder", "generated hub config with ${hubPeers.count { it.second.isNotBlank() }} peer(s)")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Generate server wg0.conf") }
                    if (hubOutput.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            hubOutput, {},
                            readOnly = true,
                            modifier = Modifier.fillMaxWidth().height(240.dp),
                            minLines = 8, maxLines = 12
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(sensitiveClip("wg0.conf (server)", hubOutput))
                                toast("Server config copied")
                            }, modifier = Modifier.weight(1f)) { Text("Copy config") }
                            OutlinedButton(onClick = { shareText("wg0.conf (MyVPN hub)", hubOutput) }, modifier = Modifier.weight(1f)) {
                                Text("Share…")
                            }
                        }
                    }
                }
            }

            // --- Provider import ---
            item {
                ToolCard {
                    Text("🌐  Provider one-click import", color = OnBg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { showMullvad = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Mullvad — generate config from account") }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { openExternal("https://account.protonvpn.com/downloads") },
                            modifier = Modifier.weight(1f)
                        ) { Text("Proton configs ↗", fontSize = 13.sp) }
                        OutlinedButton(
                            onClick = { openExternal("https://www.ivpn.net/account/wireguard/") },
                            modifier = Modifier.weight(1f)
                        ) { Text("IVPN configs ↗", fontSize = 13.sp) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Proton/IVPN don't offer a simple key-registration API for third-party apps, so download a .conf there and use Import. Mullvad is fully integrated.",
                        color = Dim, fontSize = 11.sp
                    )
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }

        if (showMullvad) {
            MullvadDialog(onDismiss = { showMullvad = false })
        }
    }

    @Composable
    private fun ToolCard(content: @Composable () -> Unit) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Card.copy(alpha = 0.94f))
        ) {
            Column(Modifier.padding(16.dp), content = { content() })
        }
    }

    @Composable
    private fun SpeedStat(label: String, value: String) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = OnBg, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, color = Dim, fontSize = 11.sp)
        }
    }

    @Composable
    private fun LeakRow(label: String, value: String, ok: Boolean?) {
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Text(
                when (ok) { true -> "✓ "; false -> "⚠ "; null -> "• " },
                color = when (ok) { true -> Accent; false -> Bad; else -> Dim },
                fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
            Column {
                Text(label, color = Dim, fontSize = 11.sp)
                Text(value, color = OnBg, fontSize = 13.sp)
            }
        }
    }

    @Composable
    private fun MullvadDialog(onDismiss: () -> Unit) {
        val scope = rememberCoroutineScope()
        var account by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        var privKey by remember { mutableStateOf("") }
        var ipv4 by remember { mutableStateOf("") }
        var ipv6 by remember { mutableStateOf("") }
        var catalog by remember { mutableStateOf<MullvadCatalog?>(null) }
        var relayQuery by remember { mutableStateOf("") }
        var onlineOnly by remember { mutableStateOf(true) }
        var ownedOnly by remember { mutableStateOf(false) }
        var multiHop by remember { mutableStateOf(false) }
        var pickEntry by remember { mutableStateOf(false) }
        var selectedExit by remember { mutableStateOf<MullvadRelay?>(null) }
        var selectedEntry by remember { mutableStateOf<MullvadRelay?>(null) }
        var portText by remember { mutableStateOf("51820") }
        var mullvadPsk by remember { mutableStateOf("") }
        val relays = catalog?.relays ?: emptyList()
        val shownRelays = relays.filter { r ->
            (!onlineOnly || r.active) && (!ownedOnly || r.owned) &&
                (relayQuery.isBlank() ||
                    r.hostname.contains(relayQuery, true) || r.cityName.contains(relayQuery, true) ||
                    r.countryName.contains(relayQuery, true))
        }

        AlertDialog(
            onDismissRequest = { if (!busy) onDismiss() },
            title = { Text("Mullvad import") },
            text = {
                Column(Modifier.height(560.dp)) {
                    Text(
                        "Enter your 16-digit Mullvad account number. MyVPN generates a fresh WireGuard key, registers it as a Mullvad device, then you pick a relay (optionally via an entry relay for multi-hop).",
                        color = Dim, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        account, { account = it.filter { c -> c.isDigit() } },
                        label = { Text("Account number") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = !busy && privKey.isBlank(),
                            onClick = {
                                if (account.length != 16) {
                                    error = "Mullvad account numbers are 16 digits."
                                    return@OutlinedButton
                                }
                                busy = true
                                error = null
                                val kp = com.wireguard.crypto.KeyPair()
                                val priv = kp.privateKey.toBase64()
                                val pub = kp.publicKey.toBase64()
                                scope.launch {
                                    try {
                                        val (v4, v6) = Mullvad.registerDevice(account, pub)
                                        privKey = priv
                                        ipv4 = v4
                                        ipv6 = v6
                                    } catch (e: Exception) {
                                        error = e.localizedMessage
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(if (privKey.isBlank()) "Register device key" else "Device registered ✓", fontSize = 13.sp) }
                        OutlinedButton(
                            enabled = !busy && privKey.isNotBlank() && catalog == null,
                            onClick = {
                                busy = true
                                error = null
                                scope.launch {
                                    try {
                                        catalog = Mullvad.fetchCatalog()
                                    } catch (e: Exception) {
                                        error = e.localizedMessage
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Load servers", fontSize = 13.sp) }
                    }
                    if (busy) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Working…", color = Dim, fontSize = 13.sp)
                        }
                    }
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(error!!, color = Bad, fontSize = 12.sp)
                    }
                    if (ipv4.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Tunnel IP: $ipv4", color = Accent, fontSize = 12.sp)
                    }
                    if (catalog != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SortChip("Online only", onlineOnly) { onlineOnly = !onlineOnly }
                            SortChip("Owned only", ownedOnly) { ownedOnly = !ownedOnly }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Multi-hop (entry → exit)", color = OnBg, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Switch(checked = multiHop, onCheckedChange = { multiHop = it })
                        }
                        if (multiHop) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { pickEntry = true }, modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Entry: ${selectedEntry?.hostname ?: "pick"}",
                                        fontSize = 12.sp, color = if (pickEntry) Accent else Dim
                                    )
                                }
                                OutlinedButton(onClick = { pickEntry = false }, modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Exit: ${selectedExit?.hostname ?: "pick"}",
                                        fontSize = 12.sp, color = if (!pickEntry) Accent else Dim
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Port:", color = Dim, fontSize = 13.sp)
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(
                                portText, { portText = it.filter { c -> c.isDigit() } },
                                singleLine = true,
                                modifier = Modifier.width(96.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                catalog!!.starterPorts().take(6).forEach { p ->
                                    SortChip(p.toString(), portText == p.toString()) { portText = p.toString() }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            mullvadPsk, { mullvadPsk = it },
                            label = { Text("PresharedKey (optional)") },
                            placeholder = { Text("Only if your Mullvad device uses a PSK") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            relayQuery, { relayQuery = it },
                            placeholder = { Text("Search city or country…") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(shownRelays.take(150), key = { it.hostname }) { relay ->
                                val isSelected = if (pickEntry) selectedEntry?.hostname == relay.hostname
                                else selectedExit?.hostname == relay.hostname
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable {
                                            if (pickEntry) selectedEntry = relay else selectedExit = relay
                                        }
                                        .padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = {
                                            if (pickEntry) selectedEntry = relay else selectedExit = relay
                                        }
                                    )
                                    Column {
                                        Text(relay.hostname, color = OnBg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${Countries.flag(relay.countryCode)} ${relay.cityName}, ${relay.countryName} • ${relay.ipv4}",
                                            color = Dim, fontSize = 11.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                if (relay.active) "● Online" else "● Offline",
                                                color = if (relay.active) Accent else Bad, fontSize = 10.sp
                                            )
                                            if (relay.owned) Text("Owned", color = Color(0xFF22D3EE), fontSize = 10.sp)
                                            if (relay.daita) Text("DAITA", color = Color(0xFFA78BFA), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = ipv4.isNotBlank() && selectedExit != null && (!multiHop || selectedEntry != null),
                    onClick = {
                        val exit = selectedExit!!
                        val port = portText.toIntOrNull() ?: 51820
                        val cat = catalog
                        if (cat != null && !cat.portAllowed(port)) {
                            error = "Port $port is not in Mullvad's official port ranges."
                            return@TextButton
                        }
                        try {
                            val cfg = if (multiHop) {
                                Mullvad.buildMultiHopConfig(
                                    privKey, ipv4, ipv6, selectedEntry!!, exit,
                                    entryPort = port, dnsGateway = cat?.ipv4Gateway ?: "10.64.0.1",
                                    presharedKeyB64 = mullvadPsk.trim()
                                )
                            } else {
                                Mullvad.buildConfig(
                                    privKey, ipv4, ipv6, exit,
                                    port = port, dnsGateway = cat?.ipv4Gateway ?: "10.64.0.1",
                                    presharedKeyB64 = mullvadPsk.trim()
                                )
                            }
                            val name = if (multiHop) {
                                "Mullvad ${exit.cityName} via ${selectedEntry!!.cityName} (multi-hop)"
                            } else {
                                "Mullvad ${exit.cityName} ${exit.hostname}"
                            }
                            if (addImportedServer(name, exit.countryCode, cfg)) onDismiss()
                        } catch (e: Exception) {
                            error = e.localizedMessage
                        }
                    }
                ) { Text("Import server") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
        )
    }

    // ---------- Settings tab ----------

    @Composable
    private fun SettingsTab(status: VpnManager.Status, systemStatus: VpnManager.SystemVpnStatus) {
        val ctx = LocalContext.current
        // Staged-edit fields (themeMode, accent, dns, ...) are activity-scoped
        // properties (see syncSettingsStagedState) so unsaved edits survive tab
        // switches. Only ephemeral UI state remains local to this tab:
        var showApps by remember { mutableStateOf(false) }
        var currentNetText by remember { mutableStateOf("Checking network…") }
        var error by remember { mutableStateOf<String?>(null) }
        var checkingUpdate by remember { mutableStateOf(false) }
        var showLicenses by remember { mutableStateOf(false) }
        var showPrivacy by remember { mutableStateOf(false) }
        var showProfileName by remember { mutableStateOf(false) }
        var profiles by remember { mutableStateOf(ProfileStore.load(ctx)) }

        LaunchedEffect(Unit) {
            val n = NetworkRules.current(ctx)
            val secSuffix = if (n.isWifi) " • ${n.security}" else ""
            currentNetText = when {
                n.isWifi && n.ssid != null -> "Wi-Fi: ${n.ssid}$secSuffix" + if (n.ssid in settings.trustedSsids) " (trusted)" else " (untrusted)"
                n.isWifi -> "Wi-Fi (SSID hidden — grant location/Wi-Fi permission)"
                n.isMobile -> "Mobile data"
                else -> "No network info"
            }
        }
        LaunchedEffect(settings.homeLat, settings.homeLon) {
            if (settings.homeLat.isNotBlank()) {
                homeLatTxt = settings.homeLat
                homeLonTxt = settings.homeLon
            }
        }
        val currentNet = remember { NetworkRules.current(ctx) }

        Column(
            Modifier.fillMaxSize()
                .padding(WindowInsets.systemBars.asPaddingValues())
        ) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Spacer(Modifier.height(18.dp))
                    Text("Settings", color = OnBg, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }

                item {
                    ToolCard {
                        SectionTitle("Appearance")
                        Text("Theme", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SortChip("System", themeMode == "system") { themeMode = "system" }
                            SortChip("Dark", themeMode == "dark") { themeMode = "dark" }
                            SortChip("Light", themeMode == "light") { themeMode = "light" }
                        }
                        SwitchRow("Dynamic color (Android 12+)", dynamicColor, { dynamicColor = it },
                            "Match your wallpaper colors", dynamicColor && Build.VERSION.SDK_INT < 31)
                        Text("Accent color", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AccentChoices.forEach { (key, color) ->
                                Box(
                                    Modifier.size(36.dp).clip(CircleShape).background(color)
                                        .border(if (accent == key) 3.dp else 0.dp, OnBg, CircleShape)
                                        .clickable { accent = key }
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Text size", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SortChip("Normal", textSizeMode == "normal") { textSizeMode = "normal" }
                            SortChip("Large", textSizeMode == "large") { textSizeMode = "large" }
                            SortChip("Extra large", textSizeMode == "xlarge") { textSizeMode = "xlarge" }
                        }
                        SwitchRow("Haptic feedback", hapticsEnabled, { hapticsEnabled = it },
                            "Vibrate on connect actions", false)
                        Text("App icon", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf("default", "cyan", "violet", "amber", "rose").forEach { key ->
                                val color = AccentChoices[key] ?: Accent
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.25f))
                                            .border(if (appIconKey == key) 2.5.dp else 0.dp, OnBg, RoundedCornerShape(12.dp))
                                            .clickable {
                                                appIconKey = key
                                                setAppIcon(key)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) { Text("🛡️", fontSize = 20.sp) }
                                    Text(key.replaceFirstChar { it.uppercase() }, color = Dim, fontSize = 10.sp)
                                }
                            }
                        }
                        Text("Icon changes apply immediately.", color = Dim, fontSize = 11.sp)
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Connection")
                        SwitchRow("Auto-connect on launch", autoConnect, { autoConnect = it })
                        SwitchRow("Connect on boot", connectOnBoot, { connectOnBoot = it },
                            "Works after VPN consent was granted once", false)
                        SwitchRow("Confirm before disconnect", confirmDisc, { confirmDisc = it })
                        SwitchRow("Auto-switch on handshake failure", autoSwitch, { autoSwitch = it },
                            "Try the next-best server if no handshake completes", false)
                        SwitchRow("Auto-switch on slowdown", slowdownEnabled, { slowdownEnabled = it },
                            "Hop servers when throughput stays near zero for ~30s", false)
                        OutlinedTextField(
                            dataCapText, { dataCapText = it.filter { c -> c.isDigit() } },
                            label = { Text("Weekly data cap (MB, blank = off)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Text("Daily warning notification when 7-day usage exceeds the cap.", color = Dim, fontSize = 11.sp)
                        SwitchRow("App lock (biometrics)", appLock, { on ->
                            if (on && biometricStatus() != BiometricManager.BIOMETRIC_SUCCESS) {
                                // Refuse to enable: without a credential the lock
                                // screen could be bypassed, which is worse than off.
                                appLock = false
                                toast("Set a fingerprint or device PIN in Android Settings first — App Lock not enabled")
                            } else {
                                appLock = on
                            }
                        }, "Require fingerprint/PIN when opening MyVPN", false)
                        SwitchRow("Auto-rotate server", rotateEnabled, { rotateEnabled = it },
                            "Switch to the next-best server periodically", false)
                        if (rotateEnabled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(15, 30, 60, 240).forEach { mins ->
                                    SortChip("$mins min", rotateMinutes == mins) { rotateMinutes = mins }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Network rules")
                        Text(currentNetText, color = Accent, fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        SwitchRow("Auto-connect on untrusted Wi-Fi", untrustedWifi, { untrustedWifi = it })
                        SwitchRow("Disconnect on trusted Wi-Fi", disconnectTrusted, { disconnectTrusted = it })
                        SwitchRow("Mobile data only", mobileOnly, { mobileOnly = it },
                            "Block connecting while on Wi-Fi", false)
                        SwitchRow("Warn on open Wi-Fi", openWifiWarn, { openWifiWarn = it },
                            "Alert when on an unencrypted network", false)
                        SwitchRow("Captive portal handling", captivePortal, { captivePortal = it },
                            "Drop VPN on hotel/café login pages, reconnect after sign-in", false)
                        if (currentNet.isWifi && currentNet.ssid == null) {
                            OutlinedButton(onClick = {
                                val perms = if (Build.VERSION.SDK_INT >= 33) {
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES)
                                } else {
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                }
                                netPerm.launch(perms)
                            }) { Text("Grant Wi-Fi/data permission (for SSID)") }
                            Spacer(Modifier.height(6.dp))
                        }
                        Text("Trusted networks:", color = Dim, fontSize = 12.sp)
                        if (trustedSsids.isEmpty()) {
                            Text("None added", color = Dim, fontSize = 12.sp)
                        }
                        trustedSsids.sorted().forEach { ssid ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("📶 $ssid", color = OnBg, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text("✕", color = Bad, fontSize = 15.sp,
                                    modifier = Modifier.clickable { trustedSsids = trustedSsids - ssid }.padding(6.dp))
                            }
                        }
                        OutlinedButton(
                            enabled = currentNet.ssid != null,
                            onClick = {
                                currentNet.ssid?.let { trustedSsids = trustedSsids + it }
                            }
                        ) { Text("Add current Wi-Fi as trusted") }
                        Spacer(Modifier.height(12.dp))
                        Text("Geofence (home radius)", color = OnBg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (homeLatTxt.isBlank()) "Home location not set"
                            else "Home: $homeLatTxt, $homeLonTxt (radius ${geofenceRadiusTxt} m)",
                            color = Dim, fontSize = 12.sp
                        )
                        SwitchRow("Connect when away from home", geofenceEnabled, { geofenceEnabled = it },
                            "Uses last-known location every 15 min", false)
                        SwitchRow("Disconnect at home", geofenceDiscHome, { geofenceDiscHome = it })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                captureHomeLocation()
                                homeLatTxt = settings.homeLat
                                homeLonTxt = settings.homeLon
                            }, modifier = Modifier.weight(1f)) { Text("Set home = here", fontSize = 13.sp) }
                            OutlinedButton(onClick = {
                                homeLatTxt = ""
                                homeLonTxt = ""
                            }, modifier = Modifier.weight(1f)) { Text("Clear home", fontSize = 13.sp) }
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            geofenceRadiusTxt, { geofenceRadiusTxt = it.filter { c -> c.isDigit() } },
                            label = { Text("Radius in meters") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Kill switch (Always-On + Lockdown)")
                        Text(
                            "Always-On: ${fmtSystem(systemStatus.alwaysOn)}   Lockdown: ${fmtSystem(systemStatus.lockdown)}",
                            color = Dim, fontSize = 13.sp
                        )
                        Text(
                            "Android's lockdown blocks all traffic outside the VPN if the tunnel drops.",
                            color = Dim, fontSize = 12.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { openVpnSettings() }) { Text("Open Android VPN settings") }
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("DNS preset")
                        val presets = listOf(
                            "Config default" to "",
                            "Cloudflare" to "1.1.1.1",
                            "Quad9" to "9.9.9.9",
                            "AdGuard (blocks ads)" to "94.140.14.14",
                            "Google" to "8.8.8.8",
                            "Mullvad" to "10.64.0.1"
                        )
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { (label, value) ->
                                SortChip(label, dns == value) { dns = value }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            dns, { dns = it }, label = { Text("Custom DNS (blank = config)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        SectionTitle("MTU override")
                        OutlinedTextField(
                            mtuText, { mtuText = it.filter { c -> c.isDigit() } },
                            label = { Text("e.g. 1280 (blank = use config)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        SectionTitle("Endpoint port preset")
                        Text("Rewrite peer ports at connect (useful on restrictive networks).", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(4.dp))
                        listOf(0 to "Use config port", 443 to "443 (HTTPS-like)", 51820 to "51820 (WireGuard default)", 53 to "53 (DNS port)")
                            .forEach { (port, label) ->
                                SplitModeRow(label, portOverride == port) { portOverride = port }
                            }
                        SwitchRow("Disable IPv6 routing", disableIpv6, { disableIpv6 = it },
                            "Strip ::/0 from AllowedIPs at connect (IPv6-leak-proof)", false)
                        SwitchRow("IPv6 only", ipv6OnlyState, { ipv6OnlyState = it },
                            "Strip 0.0.0.0/0 at connect (IPv4 traffic leaks outside tunnel)", false)
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Split tunneling")
                        Text("One-tap presets (only installed apps are applied):", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                val banking = listOf(
                                    "com.google.android.apps.nbu.paisa.user", "net.one97.paytm",
                                    "com.phonepe.app", "in.amazon.mpay", "com.csam.icici.bank.imobile",
                                    "com.axisbank.axisbankappl", "com.sbi.lotusint.financials",
                                    "com.BB.bhimaBHIMAAadhaarPay", "com.rblbank.mobank",
                                    "com.hdfcbank.hdfcbank"
                                )
                                val found = banking.filter { pkg ->
                                    try { ctx.packageManager.getPackageInfo(pkg, 0); true } catch (e: Exception) { false }
                                }
                                if (found.isEmpty()) toast("No known banking apps installed")
                                else {
                                    splitMode = SplitMode.EXCLUDE
                                    splitApps = splitApps + found
                                    toast("Banking bypass: ${found.size} app(s) added")
                                }
                            }, modifier = Modifier.weight(1f)) { Text("Banking bypass", fontSize = 12.sp) }
                            OutlinedButton(onClick = {
                                val browsers = listOf(
                                    "com.android.chrome", "org.mozilla.firefox", "com.brave.browser",
                                    "com.microsoft.emmx", "com.sec.android.app.sbrowser", "org.mozilla.firefox_beta"
                                )
                                val found = browsers.filter { pkg ->
                                    try { ctx.packageManager.getPackageInfo(pkg, 0); true } catch (e: Exception) { false }
                                }
                                if (found.isEmpty()) toast("No known browsers installed")
                                else {
                                    splitMode = SplitMode.INCLUDE
                                    splitApps = found.toSet()
                                    toast("Browser only: ${found.size} app(s)")
                                }
                            }, modifier = Modifier.weight(1f)) { Text("Browser only", fontSize = 12.sp) }
                            OutlinedButton(onClick = {
                                val work = listOf(
                                    "com.google.android.gm", "com.microsoft.office.outlook",
                                    "com.slack", "com.microsoft.teams", "us.zoom.videomeetings",
                                    "com.google.android.apps.meetings", "com.google.android.apps.docs"
                                )
                                val found = work.filter { pkg ->
                                    try { ctx.packageManager.getPackageInfo(pkg, 0); true } catch (e: Exception) { false }
                                }
                                if (found.isEmpty()) toast("No known work apps installed")
                                else {
                                    splitMode = SplitMode.INCLUDE
                                    splitApps = found.toSet()
                                    toast("Work only: ${found.size} app(s)")
                                }
                            }, modifier = Modifier.weight(1f)) { Text("Work only", fontSize = 12.sp) }
                        }
                        Spacer(Modifier.height(8.dp))
                        SplitModeRow("Off — all apps use the VPN", splitMode == SplitMode.OFF) { splitMode = SplitMode.OFF }
                        SplitModeRow("Only selected apps use the VPN", splitMode == SplitMode.INCLUDE) { splitMode = SplitMode.INCLUDE }
                        SplitModeRow("Selected apps bypass the VPN", splitMode == SplitMode.EXCLUDE) { splitMode = SplitMode.EXCLUDE }
                        OutlinedButton(onClick = { showApps = true }) {
                            Text("Choose apps (${splitApps.size} selected)…")
                        }
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Schedule")
                        SwitchRow("Scheduled connect/disconnect", scheduleEnabled, { scheduleEnabled = it },
                            "Checked every 15 minutes", false)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                scheduleStart, { scheduleStart = it },
                                label = { Text("Start (HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                scheduleEnd, { scheduleEnd = it },
                                label = { Text("End (HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Active on:", color = Dim, fontSize = 12.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
                                .forEach { (day, label) ->
                                    SortChip(label, day in scheduleDays) {
                                        scheduleDays = if (day in scheduleDays) scheduleDays - day else scheduleDays + day
                                    }
                                }
                        }
                        Text(
                            "Overnight windows (e.g. 22:00–06:00) are supported. Outside the window the tunnel is disconnected while this is on.",
                            color = Dim, fontSize = 11.sp
                        )
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Connection profiles")
                        Text(
                            "Bundles of server + DNS + split apps + schedule. Applying a profile updates Settings (save to persist the rest).",
                            color = Dim, fontSize = 12.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        profiles.forEach { prof ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(prof.name, color = OnBg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    val srvName = servers.firstOrNull { it.id == prof.serverId }?.name ?: "Last server"
                                    Text(
                                        "$srvName • DNS ${prof.dnsOverride.ifBlank { "config" }} • ${prof.splitMode.name}" +
                                            if (prof.scheduleEnabled) " • ${prof.scheduleStart}–${prof.scheduleEnd}" else "",
                                        color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(onClick = {
                                    val newData = settings.copy(
                                        lastServerId = prof.serverId.ifBlank { settings.lastServerId },
                                        lastServerName = servers.firstOrNull { it.id == prof.serverId }?.name
                                            ?: settings.lastServerName,
                                        dnsOverride = prof.dnsOverride,
                                        mtu = prof.mtu,
                                        endpointPortOverride = prof.endpointPortOverride,
                                        splitMode = prof.splitMode,
                                        splitApps = prof.splitApps,
                                        scheduleEnabled = prof.scheduleEnabled,
                                        scheduleStart = prof.scheduleStart,
                                        scheduleEnd = prof.scheduleEnd,
                                        scheduleDays = prof.scheduleDays
                                    )
                                    if (prof.serverId.isNotBlank()) selectedId = prof.serverId
                                    saveSettingsAndReconnect(newData)
                                }) { Text("Apply", fontSize = 12.sp) }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "✕", color = Bad, fontSize = 16.sp,
                                    modifier = Modifier.clickable {
                                        profiles = profiles.filter { it.id != prof.id }
                                        ProfileStore.save(ctx, profiles)
                                    }.padding(6.dp)
                                )
                            }
                        }
                        if (profiles.isEmpty()) {
                            Text("No profiles yet.", color = Dim, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { showProfileName = true }) {
                            Text("Save current settings as profile…")
                        }
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Subscriptions (auto-refresh daily)")
                        Text(
                            "Paste an https URL serving one or more WireGuard configs or a backup JSON. Servers from a URL are replaced on each refresh; manual imports are untouched.",
                            color = Dim, fontSize = 12.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                newSubUrl, { newSubUrl = it }, label = { Text("Subscription URL (https)") },
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(onClick = {
                                val u = newSubUrl.trim()
                                if (u.startsWith("https://", ignoreCase = true)) {
                                    val lines = subsText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
                                    if (u !in lines) lines += u
                                    subsText = lines.joinToString("\n")
                                    newSubUrl = ""
                                } else {
                                    error = "Subscription URL must start with https://"
                                }
                            }) { Text("Add") }
                        }
                        val subLines = subsText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                        if (subLines.isEmpty()) Text("No subscriptions", color = Dim, fontSize = 12.sp)
                        subLines.forEach { u ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(u, color = OnBg, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("✕", color = Bad, fontSize = 15.sp,
                                    modifier = Modifier.clickable {
                                        subsText = subLines.filter { it != u }.joinToString("\n")
                                    }.padding(6.dp))
                            }
                        }
                        if (settings.lastSubscriptionRefresh > 0) {
                            val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                            Text("Last refreshed: ${fmt.format(Date(settings.lastSubscriptionRefresh))}", color = Dim, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            enabled = !refreshingSubs,
                            onClick = {
                                persistSettings(settings.copy(subscriptions = subsText))
                                refreshSubscriptions(manual = true)
                            }
                        ) { Text(if (refreshingSubs) "Refreshing…" else "Refresh subscriptions now") }
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Backup & cloud sync")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { exportBackup.launch("myvpn-backup.json") }, modifier = Modifier.weight(1f)) {
                                Text("Export plain", fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = { importBackup.launch(arrayOf("application/json", "text/*", "*/*")) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Import plain", fontSize = 13.sp) }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { passPurpose = "exportEnc"; showPassphrase = true }, modifier = Modifier.weight(1f)) {
                                Text("Export encrypted", fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = { importEnc.launch(arrayOf("application/json", "text/*", "*/*")) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Import encrypted", fontSize = 13.sp) }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { passPurpose = "shareSetup"; showPassphrase = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Share setup link (encrypted)", fontSize = 13.sp) }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Encrypted backups (AES-256 + passphrase) can also be saved to Google Drive via the file picker. WebDAV fields below are saved automatically when you tap Upload/Download.",
                            color = Dim, fontSize = 11.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        SectionTitle("WebDAV sync (encrypted)")
                        OutlinedTextField(
                            webDavUrl, { webDavUrl = it },
                            label = { Text("WebDAV URL (https://…/folder)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                webDavUser, { webDavUser = it }, label = { Text("Username") },
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                webDavPass, { webDavPass = it }, label = { Text("Password") },
                                singleLine = true,
                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    persistSettings(settings.copy(webDavUrl = webDavUrl.trim(), webDavUser = webDavUser.trim()))
                                    SecurePrefs.put(ctx, "webdav_password", webDavPass)
                                    passPurpose = "webdavUp"; showPassphrase = true
                                },
                                enabled = !webDavBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text(if (webDavBusy) "Working…" else "Upload to WebDAV", fontSize = 13.sp) }
                            OutlinedButton(
                                onClick = {
                                    persistSettings(settings.copy(webDavUrl = webDavUrl.trim(), webDavUser = webDavUser.trim()))
                                    SecurePrefs.put(ctx, "webdav_password", webDavPass)
                                    passPurpose = "webdavDown"; showPassphrase = true
                                },
                                enabled = !webDavBusy,
                                modifier = Modifier.weight(1f)
                            ) { Text("Download", fontSize = 13.sp) }
                        }
                        Text(
                            "Password is stored in encrypted preferences. Uploads are always passphrase-encrypted.",
                            color = Dim, fontSize = 11.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        SwitchRow("Scheduled daily backup", webDavAutoBackup, { webDavAutoBackup = it },
                            "Uploads an encrypted backup every day (needs WebDAV saved settings)", false)
                        SwitchRow("Daily backup to watched folder", driveAutoBackup, { driveAutoBackup = it },
                            "Writes myvpn-auto-backup.enc.json into the watched Drive/Downloads folder", false)
                        OutlinedTextField(
                            backupPass, { backupPass = it },
                            label = { Text("Backup passphrase (for scheduled uploads)") },
                            singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Stored in encrypted preferences on this device. Manual uploads above still ask each time.",
                            color = Dim, fontSize = 11.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        SectionTitle("Downloads folder watch")
                        Text(
                            if (settings.downloadsTreeUri.isBlank()) "No folder selected"
                            else "Watching your selected folder for new .conf/.zip files (imports are offered, never automatic).",
                            color = Dim, fontSize = 12.sp
                        )
                        OutlinedButton(onClick = { treePicker.launch(null) }) { Text("Choose folder to watch…") }
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Emergency")
                        Text(
                            "Panic wipe instantly disconnects and permanently deletes every stored config, profile and saved password on this device.",
                            color = Dim, fontSize = 12.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { showPanicDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Bad)
                        ) { Text("🚨 Panic wipe — delete everything") }
                        Text(
                            "Also available from the “Panic Wipe” Quick Settings tile and via myvpn://panic deep links.",
                            color = Dim, fontSize = 11.sp
                        )
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("About & updates")
                        Text("MyVPN v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = OnBg, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            updateRepoText, { updateRepoText = it },
                            label = { Text("GitHub repo for updates (owner/repo)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !checkingUpdate,
                                onClick = {
                                    checkingUpdate = true
                                    persistSettings(settings.copy(updateRepo = updateRepoText.trim()))
                                    checkForUpdates(manual = true) { checkingUpdate = false }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(if (checkingUpdate) "Checking…" else "Check for updates", fontSize = 13.sp) }
                            OutlinedButton(
                                onClick = {
                                    shareText(
                                        "MyVPN",
                                        "Try MyVPN — a fast, private WireGuard VPN client for Android: https://github.com/${updateRepoText.trim()}"
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Share app", fontSize = 13.sp) }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { openExternal("https://github.com/${updateRepoText.trim()}") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Star on GitHub", fontSize = 13.sp) }
                            OutlinedButton(
                                onClick = {
                                    persistSettings(settings.copy(onboardingDone = false))
                                    onboardingPage = 0
                                    tab = Tab.HOME
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Replay onboarding", fontSize = 13.sp) }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showLicenses = true }, modifier = Modifier.weight(1f)) {
                                Text("Open-source licenses", fontSize = 13.sp)
                            }
                            OutlinedButton(onClick = { showPrivacy = true }, modifier = Modifier.weight(1f)) {
                                Text("Privacy & no-logs", fontSize = 13.sp)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        SectionTitle("Settings profile (no keys)")
                        Text(
                            "Export/import theme, rules, DNS, split apps and subscriptions — never private keys or passwords.",
                            color = Dim, fontSize = 12.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { profileExport.launch("myvpn-settings.json") }, modifier = Modifier.weight(1f)) {
                                Text("Export profile", fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = { profileImport.launch(arrayOf("application/json", "text/*", "*/*")) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Import profile", fontSize = 13.sp) }
                        }
                    }
                }

                item {
                    ToolCard {
                        SectionTitle("Advanced / multi-hop notes")
                        Text(
                            "Android allows one VPN tunnel at a time, so true multi-hop chaining must be configured on the servers themselves " +
                            "(e.g. a WireGuard server whose peer is a second WireGuard server). " +
                            "In this app, use the endpoint-port preset and lower MTU for restrictive networks, and generate chained server configs with wg-easy/Algo on your VPS.",
                            color = Dim, fontSize = 12.sp
                        )
                    }
                }

                if (error != null) {
                    item { Text(error!!, color = Bad, fontSize = 13.sp) }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }

            Button(
                onClick = {
                    val mtuVal = mtuText.toIntOrNull() ?: 0
                    val subLines = subsText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                    when {
                        mtuText.isNotBlank() && mtuVal == 0 ->
                            error = "MTU must be a number between 576 and 9000."
                        mtuVal != 0 && mtuVal !in 576..9000 ->
                            error = "MTU must be blank or between 576 and 9000."
                        dns.isNotBlank() && dns.any { it.isWhitespace() } ->
                            error = "DNS must be a comma-separated list without spaces."
                        webDavUrl.isNotBlank() && !webDavUrl.trim().startsWith("https://", ignoreCase = true) ->
                            error = "WebDAV URL must start with https://"
                        subLines.any { !it.startsWith("https://", ignoreCase = true) } ->
                            error = "All subscription URLs must start with https://"
                        scheduleEnabled && (ScheduleLogic.parseMinutes(scheduleStart) == null ||
                            ScheduleLogic.parseMinutes(scheduleEnd) == null) ->
                            error = "Schedule times must be HH:mm (e.g. 09:00)."
                        scheduleEnabled && scheduleDays.isEmpty() ->
                            error = "Pick at least one schedule day."
                        webDavAutoBackup && backupPass.length < 6 ->
                            error = "Set a backup passphrase (6+ chars) for scheduled uploads."
                        dataCapText.isNotBlank() && dataCapText.toIntOrNull() == null ->
                            error = "Data cap must be a number of MB, or blank for off."
                        else -> {
                            SecurePrefs.put(ctx, "webdav_password", webDavPass)
                            SecurePrefs.put(ctx, "webdav_backup_passphrase", backupPass)
                            saveSettingsAndReconnect(
                                settings.copy(
                                    themeMode = themeMode,
                                    accent = accent,
                                    dynamicColor = dynamicColor,
                                    autoConnect = autoConnect,
                                    connectOnBoot = connectOnBoot,
                                    confirmDisconnect = confirmDisc,
                                    appLockEnabled = appLock,
                                    autoSwitch = autoSwitch,
                                    dnsOverride = dns.trim(),
                                    mtu = mtuVal,
                                    endpointPortOverride = portOverride,
                                    splitMode = splitMode,
                                    splitApps = splitApps,
                                    autoConnectUntrustedWifi = untrustedWifi,
                                    disconnectOnTrustedWifi = disconnectTrusted,
                                    mobileDataOnly = mobileOnly,
                                    trustedSsids = trustedSsids,
                                    subscriptions = subLines.joinToString("\n"),
                                    webDavUrl = webDavUrl.trim(),
                                    webDavUser = webDavUser.trim(),
                                    textSizeMode = textSizeMode,
                                    hapticsEnabled = hapticsEnabled,
                                    appIcon = appIconKey,
                                    scheduleEnabled = scheduleEnabled,
                                    scheduleStart = scheduleStart.trim(),
                                    scheduleEnd = scheduleEnd.trim(),
                                    scheduleDays = scheduleDays.sorted().joinToString(","),
                                    openWifiWarning = openWifiWarn,
                                    geofenceEnabled = geofenceEnabled,
                                    geofenceDisconnectHome = geofenceDiscHome,
                                    homeLat = homeLatTxt.trim(),
                                    homeLon = homeLonTxt.trim(),
                                    geofenceRadiusM = geofenceRadiusTxt.toIntOrNull()?.coerceIn(50, 5000) ?: 250,
                                    webDavAutoBackup = webDavAutoBackup,
                                    updateRepo = updateRepoText.trim().ifBlank { settings.updateRepo },
                                    disableIpv6 = disableIpv6,
                                    captivePortalHandling = captivePortal,
                                    rotateEnabled = rotateEnabled,
                                    rotateMinutes = rotateMinutes,
                                    driveAutoBackup = driveAutoBackup,
                                    slowdownSwitchEnabled = slowdownEnabled,
                                    dataCapMb = dataCapText.toIntOrNull() ?: 0,
                                    ipv6Only = ipv6OnlyState
                                )
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(16.dp).height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) { Text("Save settings", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }

        if (showApps) {
            AppsPickerDialog(
                initial = splitApps,
                onDismiss = { showApps = false },
                onDone = { selected ->
                    splitApps = selected
                    showApps = false
                }
            )
        }

        if (showLicenses) {
            AlertDialog(
                onDismissRequest = { showLicenses = false },
                title = { Text("Open-source licenses") },
                text = {
                    Column(Modifier.height(420.dp).verticalScroll(rememberScrollState())) {
                        Text(
                            "MyVPN is built with open-source software:\n\n" +
                                "• WireGuard® tunnel library (wireguard-android) — GPL-2.0\n" +
                                "• AndroidX / Jetpack Compose / Material 3 — Apache-2.0\n" +
                                "• CameraX & ML Kit Barcode Scanning — Apache-2.0\n" +
                                "• ZXing Core (QR codes) — Apache-2.0\n" +
                                "• WorkManager & Biometric — Apache-2.0\n" +
                                "• EncryptedSharedPreferences (Jetpack Security) — Apache-2.0\n\n" +
                                "External services used only when you trigger them:\n" +
                                "• Free WARP servers operated by Cloudflare (configs from a public, daily-rebuilt list)\n" +
                                "• Mullvad relay/device APIs (only with your Mullvad account number)\n" +
                                "• IP geolocation lookups via ipapi.co / ipwho.is\n" +
                                "• Speed tests via Cloudflare's public endpoints\n\n" +
                                "Trademarks belong to their respective owners. This app is not affiliated with Cloudflare, Mullvad, or the WireGuard project.",
                            color = Dim, fontSize = 13.sp
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("Close") } }
            )
        }

        if (showPrivacy) {
            AlertDialog(
                onDismissRequest = { showPrivacy = false },
                title = { Text("Privacy & no-logs") },
                text = {
                    Column(Modifier.height(420.dp).verticalScroll(rememberScrollState())) {
                        Text(
                            "How MyVPN handles your data:\n\n" +
                                "• No account, no analytics, no ads, no telemetry in this app.\n" +
                                "• Your WireGuard configs (private keys) are stored only on this device, encrypted at rest, and never backed up by Android (allowBackup=false).\n" +
                                "• Diagnostics logs stay on-device unless you explicitly tap Share.\n" +
                                "• Network calls happen only for features you use: IP lookup during leak/route checks, speed tests, subscription refresh, Mullvad registration, WebDAV sync and update checks.\n" +
                                "• Anything sent through a VPN tunnel is visible to that tunnel's operator (e.g. the free server's operator for built-in servers, your provider for imported configs). Free shared servers should never be trusted with sensitive accounts.\n" +
                                "• WebDAV passwords and scheduled-backup passphrases are stored in encrypted preferences on this device.\n\n" +
                                "This statement describes this app's behavior; server operators' own privacy policies apply to traffic through their servers.",
                            color = Dim, fontSize = 13.sp
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("Close") } }
            )
        }

        if (showProfileName) {
            var profName by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showProfileName = false },
                title = { Text("Save profile") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            profName, { profName = it },
                            label = { Text("Profile name (e.g. Office)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Captures current server, DNS, MTU, port, split apps and schedule from Settings (unsaved edits in this screen are not included).",
                            color = Dim, fontSize = 12.sp
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val prof = ProfileStore.capture(
                            profName,
                            settings,
                            selectedId.ifBlank { settings.lastServerId }
                        )
                        profiles = profiles + prof
                        ProfileStore.save(ctx, profiles)
                        showProfileName = false
                        toast("Profile saved: ${prof.name}")
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { showProfileName = false }) { Text("Cancel") } }
            )
        }
    }

    @Composable
    private fun SectionTitle(text: String) {
        Text(text, color = OnBg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
    }

    @Composable
    private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, desc: String? = null, disabled: Boolean = false) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, color = if (disabled) Dim else OnBg, fontSize = 15.sp)
                if (!desc.isNullOrBlank()) Text(desc, color = Dim, fontSize = 11.sp)
            }
            Switch(checked = checked, onCheckedChange = onChange, enabled = !disabled)
        }
    }



    private fun formatBytes(b: Long): String = when {
        b < 1024 -> "$b B"
        b < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", b / 1024.0)
        b < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", b / 1048576.0)
        else -> String.format(Locale.US, "%.2f GB", b / 1073741824.0)
    }

    private fun formatDuration(sec: Long): String {
        val s = sec.coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }

    private fun fmtSystem(v: Boolean?): String = when (v) {
        true -> "ON"
        false -> "OFF"
        null -> "unknown"
    }
}
