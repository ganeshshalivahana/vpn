package com.example.myvpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build

/** Current transport + Wi-Fi SSID snapshot used by the network rules engine. */
object NetworkRules {

    /** [security]: "open" | "secured" | "unknown" */
    data class NetState(
        val isWifi: Boolean,
        val isMobile: Boolean,
        val ssid: String?,
        val security: String = "unknown",
        /** False while a captive portal/login page is still pending on this network. */
        val validated: Boolean = true
    )

    fun current(context: Context): NetState {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetState(false, false, null)
        val network = cm.activeNetwork ?: return NetState(false, false, null)
        val caps = cm.getNetworkCapabilities(network) ?: return NetState(false, false, null)
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val isMobile = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val ssid = if (isWifi) currentSsid(context, caps) else null
        val security = if (isWifi) wifiSecurity(context, caps) else "unknown"
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return NetState(isWifi, isMobile, ssid, security, validated)
    }

    private fun currentSsid(context: Context, caps: NetworkCapabilities): String? {
        // Android 12+ exposes WifiInfo via NetworkCapabilities.transportInfo.
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val info = caps.transportInfo as? WifiInfo
                val ssid = info?.ssid?.trim('"')
                if (!ssid.isNullOrBlank() && ssid != "<unknown ssid>") return ssid
            }
        } catch (e: Exception) {
            // fall through to WifiManager
        }
        try {
            @Suppress("DEPRECATION")
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val ssid = wm?.connectionInfo?.ssid?.trim('"')
            if (!ssid.isNullOrBlank() && ssid != "<unknown ssid>") return ssid
        } catch (e: Exception) {
            // Location permission missing etc. — SSID stays unknown.
        }
        return null
    }

    private fun wifiSecurity(context: Context, caps: NetworkCapabilities): String {
        // WifiInfo.getCapabilities() is a hidden API; getCurrentSecurityType() (API 31+) is public.
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val info = caps.transportInfo as? WifiInfo
                when (info?.currentSecurityType) {
                    0 -> "open" // SECURITY_TYPE_OPEN; OWE (6) is encrypted, counts as secured
                    null -> "unknown"
                    else -> "secured"
                }
            } else {
                "unknown"
            }
        } catch (e: Exception) {
            "unknown"
        }
    }

    fun isTrusted(state: NetState, settings: AppSettingsData): Boolean =
        state.isWifi && state.ssid != null && state.ssid in settings.trustedSsids
}
