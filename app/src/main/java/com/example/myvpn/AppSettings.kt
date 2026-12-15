package com.example.myvpn

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

enum class SplitMode { OFF, INCLUDE, EXCLUDE }

data class AppSettingsData(
    val autoConnect: Boolean = false,
    val connectOnBoot: Boolean = false,
    val confirmDisconnect: Boolean = false,
    /** Applied to [Interface] `DNS =` on connect when non-blank, e.g. "1.1.1.1, 1.0.0.1". */
    val dnsOverride: String = "",
    /** Applied to [Interface] `MTU =` on connect when > 0. */
    val mtu: Int = 0,
    val splitMode: SplitMode = SplitMode.OFF,
    /** Package names for split tunneling (see [ConfigEditor]). */
    val splitApps: Set<String> = emptySet(),
    val lastServerId: String = "",
    val lastServerName: String = "",
    // --- Premium additions (all default-safe for existing installs) ---
    /** "system" | "light" | "dark" */
    val themeMode: String = "system",
    /** Accent key: emerald | cyan | violet | amber | rose */
    val accent: String = "emerald",
    val dynamicColor: Boolean = true,
    /** Auto-switch to next-best server when handshake does not complete. */
    val autoSwitch: Boolean = true,
    val autoConnectUntrustedWifi: Boolean = false,
    val disconnectOnTrustedWifi: Boolean = false,
    val trustedSsids: Set<String> = emptySet(),
    /** Block connecting while on Wi-Fi (mobile-data-only mode). */
    val mobileDataOnly: Boolean = false,
    val appLockEnabled: Boolean = false,
    /** Subscription URLs, one per line. */
    val subscriptions: String = "",
    val lastSubscriptionRefresh: Long = 0,
    /** 0 = use config port; otherwise rewrite every peer Endpoint port to this. */
    val endpointPortOverride: Int = 0,
    /** Comma-separated recent server ids, most-recent first. */
    val recentServerIds: String = "",
    /** Connection history as a JSON array string (see [HistoryEntry]). */
    val historyJson: String = "[]",
    // WebDAV (username stored here, password in [SecurePrefs])
    val webDavUrl: String = "",
    val webDavUser: String = "",
    // --- v2.3 premium additions ---
    val onboardingDone: Boolean = false,
    /** "normal" | "large" | "xlarge" */
    val textSizeMode: String = "normal",
    val hapticsEnabled: Boolean = true,
    /** Launcher icon key: default | cyan | violet | amber | rose */
    val appIcon: String = "default",
    val scheduleEnabled: Boolean = false,
    val scheduleStart: String = "09:00",
    val scheduleEnd: String = "17:00",
    /** ISO weekdays Mon=1..Sun=7, comma separated. */
    val scheduleDays: String = "1,2,3,4,5",
    val openWifiWarning: Boolean = true,
    val geofenceEnabled: Boolean = false,
    val geofenceDisconnectHome: Boolean = false,
    val homeLat: String = "",
    val homeLon: String = "",
    val geofenceRadiusM: Int = 250,
    val webDavAutoBackup: Boolean = false,
    val updateRepo: String = "ganeshshalivahana/my-vpn-android",
    val lastSeenVersion: String = "",
    /** Persisted SAF tree URI of a watched folder (Downloads), "" = off. */
    val downloadsTreeUri: String = "",
    // --- v2.4 additions ---
    val disableIpv6: Boolean = false,
    // Off by default for new installs: the built-in list comes from third-party
    // repos, so daily auto-fetch should be an explicit opt-in. Existing installs
    // keep their stored value.
    val freeAutoRefresh: Boolean = false,
    val captivePortalHandling: Boolean = true,
    val rotateEnabled: Boolean = false,
    val rotateMinutes: Int = 60,
    val driveAutoBackup: Boolean = false,
    // --- v2.5 additions ---
    val homeSectionsOrder: String = "route,traffic,favorites,add",
    val themePack: String = "default",
    val glassAlphaPct: Int = 92,
    val fontFamilySetting: String = "default",
    val slowdownSwitchEnabled: Boolean = true,
    val dataCapMb: Int = 0,
    val ipv6Only: Boolean = false,
    val knownNetworks: Set<String> = emptySet(),
    val alwaysVpnSsids: Set<String> = emptySet(),
    val speedTestScheduleEnabled: Boolean = false
)

data class HistoryEntry(
    val ts: Long,
    val serverName: String,
    val durationSec: Long,
    val rx: Long,
    val tx: Long
) {
    fun toJson(): JSONObject = JSONObject()
        .put("ts", ts).put("name", serverName).put("dur", durationSec)
        .put("rx", rx).put("tx", tx)

    companion object {
        fun fromJson(o: JSONObject): HistoryEntry = HistoryEntry(
            ts = o.optLong("ts", 0),
            serverName = o.optString("name", ""),
            durationSec = o.optLong("dur", 0),
            rx = o.optLong("rx", 0),
            tx = o.optLong("tx", 0)
        )
    }
}

/**
 * Non-secret preferences (no keys here): plain app-private storage is fine.
 * Defaults to everything off, so a fresh install behaves exactly like before.
 */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("myvpn_settings", Context.MODE_PRIVATE)

    fun load(): AppSettingsData {
        val mode = try {
            SplitMode.valueOf(prefs.getString("splitMode", SplitMode.OFF.name) ?: SplitMode.OFF.name)
        } catch (e: Exception) {
            SplitMode.OFF
        }
        return AppSettingsData(
            autoConnect = prefs.getBoolean("autoConnect", false),
            connectOnBoot = prefs.getBoolean("connectOnBoot", false),
            confirmDisconnect = prefs.getBoolean("confirmDisconnect", false),
            dnsOverride = prefs.getString("dnsOverride", "") ?: "",
            mtu = prefs.getInt("mtu", 0),
            splitMode = mode,
            splitApps = prefs.getStringSet("splitApps", emptySet()) ?: emptySet(),
            lastServerId = prefs.getString("lastServerId", "") ?: "",
            lastServerName = prefs.getString("lastServerName", "") ?: "",
            themeMode = prefs.getString("themeMode", "system") ?: "system",
            accent = prefs.getString("accent", "emerald") ?: "emerald",
            dynamicColor = prefs.getBoolean("dynamicColor", true),
            autoSwitch = prefs.getBoolean("autoSwitch", true),
            autoConnectUntrustedWifi = prefs.getBoolean("autoConnectUntrustedWifi", false),
            disconnectOnTrustedWifi = prefs.getBoolean("disconnectOnTrustedWifi", false),
            trustedSsids = prefs.getStringSet("trustedSsids", emptySet()) ?: emptySet(),
            mobileDataOnly = prefs.getBoolean("mobileDataOnly", false),
            appLockEnabled = prefs.getBoolean("appLockEnabled", false),
            subscriptions = prefs.getString("subscriptions", "") ?: "",
            lastSubscriptionRefresh = prefs.getLong("lastSubscriptionRefresh", 0),
            endpointPortOverride = prefs.getInt("endpointPortOverride", 0),
            recentServerIds = prefs.getString("recentServerIds", "") ?: "",
            historyJson = prefs.getString("historyJson", "[]") ?: "[]",
            webDavUrl = prefs.getString("webDavUrl", "") ?: "",
            webDavUser = prefs.getString("webDavUser", "") ?: "",
            onboardingDone = prefs.getBoolean("onboardingDone", false),
            textSizeMode = prefs.getString("textSizeMode", "normal") ?: "normal",
            hapticsEnabled = prefs.getBoolean("hapticsEnabled", true),
            appIcon = prefs.getString("appIcon", "default") ?: "default",
            scheduleEnabled = prefs.getBoolean("scheduleEnabled", false),
            scheduleStart = prefs.getString("scheduleStart", "09:00") ?: "09:00",
            scheduleEnd = prefs.getString("scheduleEnd", "17:00") ?: "17:00",
            scheduleDays = prefs.getString("scheduleDays", "1,2,3,4,5") ?: "1,2,3,4,5",
            openWifiWarning = prefs.getBoolean("openWifiWarning", true),
            geofenceEnabled = prefs.getBoolean("geofenceEnabled", false),
            geofenceDisconnectHome = prefs.getBoolean("geofenceDisconnectHome", false),
            homeLat = prefs.getString("homeLat", "") ?: "",
            homeLon = prefs.getString("homeLon", "") ?: "",
            geofenceRadiusM = prefs.getInt("geofenceRadiusM", 250),
            webDavAutoBackup = prefs.getBoolean("webDavAutoBackup", false),
            updateRepo = prefs.getString("updateRepo", "ganeshshalivahana/my-vpn-android")
                ?: "ganeshshalivahana/my-vpn-android",
            lastSeenVersion = prefs.getString("lastSeenVersion", "") ?: "",
            downloadsTreeUri = prefs.getString("downloadsTreeUri", "") ?: "",
            disableIpv6 = prefs.getBoolean("disableIpv6", false),
            freeAutoRefresh = prefs.getBoolean("freeAutoRefresh", false),
            captivePortalHandling = prefs.getBoolean("captivePortalHandling", true),
            rotateEnabled = prefs.getBoolean("rotateEnabled", false),
            rotateMinutes = prefs.getInt("rotateMinutes", 60),
            driveAutoBackup = prefs.getBoolean("driveAutoBackup", false),
            homeSectionsOrder = prefs.getString("homeSectionsOrder", "route,traffic,favorites,add") ?: "route,traffic,favorites,add",
            themePack = prefs.getString("themePack", "default") ?: "default",
            glassAlphaPct = prefs.getInt("glassAlphaPct", 92),
            fontFamilySetting = prefs.getString("fontFamilySetting", "default") ?: "default",
            slowdownSwitchEnabled = prefs.getBoolean("slowdownSwitchEnabled", true),
            dataCapMb = prefs.getInt("dataCapMb", 0),
            ipv6Only = prefs.getBoolean("ipv6Only", false),
            knownNetworks = prefs.getStringSet("knownNetworks", emptySet()) ?: emptySet(),
            alwaysVpnSsids = prefs.getStringSet("alwaysVpnSsids", emptySet()) ?: emptySet(),
            speedTestScheduleEnabled = prefs.getBoolean("speedTestScheduleEnabled", false)
        )
    }

    fun save(d: AppSettingsData) {
        prefs.edit()
            .putBoolean("autoConnect", d.autoConnect)
            .putBoolean("connectOnBoot", d.connectOnBoot)
            .putBoolean("confirmDisconnect", d.confirmDisconnect)
            .putString("dnsOverride", d.dnsOverride)
            .putInt("mtu", d.mtu)
            .putString("splitMode", d.splitMode.name)
            .putStringSet("splitApps", d.splitApps)
            .putString("lastServerId", d.lastServerId)
            .putString("lastServerName", d.lastServerName)
            .putString("themeMode", d.themeMode)
            .putString("accent", d.accent)
            .putBoolean("dynamicColor", d.dynamicColor)
            .putBoolean("autoSwitch", d.autoSwitch)
            .putBoolean("autoConnectUntrustedWifi", d.autoConnectUntrustedWifi)
            .putBoolean("disconnectOnTrustedWifi", d.disconnectOnTrustedWifi)
            .putStringSet("trustedSsids", d.trustedSsids)
            .putBoolean("mobileDataOnly", d.mobileDataOnly)
            .putBoolean("appLockEnabled", d.appLockEnabled)
            .putString("subscriptions", d.subscriptions)
            .putLong("lastSubscriptionRefresh", d.lastSubscriptionRefresh)
            .putInt("endpointPortOverride", d.endpointPortOverride)
            .putString("recentServerIds", d.recentServerIds)
            .putString("historyJson", d.historyJson)
            .putString("webDavUrl", d.webDavUrl)
            .putString("webDavUser", d.webDavUser)
            .putBoolean("onboardingDone", d.onboardingDone)
            .putString("textSizeMode", d.textSizeMode)
            .putBoolean("hapticsEnabled", d.hapticsEnabled)
            .putString("appIcon", d.appIcon)
            .putBoolean("scheduleEnabled", d.scheduleEnabled)
            .putString("scheduleStart", d.scheduleStart)
            .putString("scheduleEnd", d.scheduleEnd)
            .putString("scheduleDays", d.scheduleDays)
            .putBoolean("openWifiWarning", d.openWifiWarning)
            .putBoolean("geofenceEnabled", d.geofenceEnabled)
            .putBoolean("geofenceDisconnectHome", d.geofenceDisconnectHome)
            .putString("homeLat", d.homeLat)
            .putString("homeLon", d.homeLon)
            .putInt("geofenceRadiusM", d.geofenceRadiusM)
            .putBoolean("webDavAutoBackup", d.webDavAutoBackup)
            .putString("updateRepo", d.updateRepo)
            .putString("lastSeenVersion", d.lastSeenVersion)
            .putString("downloadsTreeUri", d.downloadsTreeUri)
            .putBoolean("disableIpv6", d.disableIpv6)
            .putBoolean("freeAutoRefresh", d.freeAutoRefresh)
            .putBoolean("captivePortalHandling", d.captivePortalHandling)
            .putBoolean("rotateEnabled", d.rotateEnabled)
            .putInt("rotateMinutes", d.rotateMinutes)
            .putBoolean("driveAutoBackup", d.driveAutoBackup)
            .putString("homeSectionsOrder", d.homeSectionsOrder)
            .putString("themePack", d.themePack)
            .putInt("glassAlphaPct", d.glassAlphaPct)
            .putString("fontFamilySetting", d.fontFamilySetting)
            .putBoolean("slowdownSwitchEnabled", d.slowdownSwitchEnabled)
            .putInt("dataCapMb", d.dataCapMb)
            .putBoolean("ipv6Only", d.ipv6Only)
            .putStringSet("knownNetworks", d.knownNetworks)
            .putStringSet("alwaysVpnSsids", d.alwaysVpnSsids)
            .putBoolean("speedTestScheduleEnabled", d.speedTestScheduleEnabled)
            .apply()
    }

    fun loadHistory(): List<HistoryEntry> = try {
        val arr = JSONArray(historyJsonOrEmpty())
        (0 until arr.length()).map { HistoryEntry.fromJson(arr.getJSONObject(it)) }
            .sortedByDescending { it.ts }
    } catch (e: Exception) {
        emptyList()
    }

    private fun historyJsonOrEmpty(): String = prefs.getString("historyJson", "[]") ?: "[]"

    /** Appends a session to history (newest first, capped at 100) and returns the list. */
    fun appendHistory(entry: HistoryEntry): List<HistoryEntry> {
        val merged = (listOf(entry) + loadHistory()).take(100)
        val arr = JSONArray()
        merged.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("historyJson", arr.toString()).apply()
        return merged
    }

    fun recentIds(): List<String> =
        (prefs.getString("recentServerIds", "") ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }

    /** Records [serverId] as most-recently used (deduped, capped at 8). */
    fun touchRecent(serverId: String) {
        if (serverId.isBlank()) return
        val next = (listOf(serverId) + recentIds()).distinct().take(8)
        prefs.edit().putString("recentServerIds", next.joinToString(",")).apply()
    }
}

/** Encrypted storage for secrets that are not WireGuard private keys (WebDAV password). */
object SecurePrefs {

    // Cached instance: EncryptedSharedPreferences.create does KeyStore IPC and
    // several call sites run on the main thread; rebuilding per call is wasteful
    // and janky. Safe to cache — it is app-private and only ever built from the
    // application context. clearAll() empties it in place for panic wipe.
    @Volatile
    private var cached: android.content.SharedPreferences? = null

    private fun prefs(context: Context): android.content.SharedPreferences {
        cached?.let { return it }
        return synchronized(this) {
            cached?.let { return@synchronized it }
            val appCtx = context.applicationContext
            fun build(): android.content.SharedPreferences {
                val key = MasterKey.Builder(appCtx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                return EncryptedSharedPreferences.create(
                    appCtx, "secure_settings", key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }
            // Fail closed (no plaintext fallback for secrets): wipe the broken
            // file and retry once with a fresh master key, then throw.
            val built = try {
                build()
            } catch (e: Exception) {
                appCtx.deleteSharedPreferences("secure_settings")
                try {
                    build()
                } catch (e2: Exception) {
                    throw IllegalStateException("Encrypted settings storage unavailable", e2)
                }
            }
            cached = built
            built
        }
    }

    fun put(context: Context, key: String, value: String) {
        prefs(context).edit().putString(key, value).apply()
    }

    /** Removes every secure value (used by panic wipe). */
    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun get(context: Context, key: String): String =
        prefs(context).getString(key, "") ?: ""
}
