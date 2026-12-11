package com.example.myvpn

import android.content.Context

/**
 * Pure-text rewrites of a WireGuard config's [Interface] section, applied at
 * connect time from user settings. Everything not overridden is left untouched,
 * so the stored config remains exactly what the user/provider gave them.
 *
 * Note the Android tunnel library's attribute names: the include-list key is
 * `IncludedApplications` (wg-quick spells it `AllowedApplications`, which this
 * parser rejects), the exclude-list key is `ExcludedApplications`.
 */
object ConfigEditor {

    private val splitKeys = setOf("includedapplications", "allowedapplications", "excludedapplications")

    fun applyOverrides(
        configText: String,
        dnsOverride: String = "",
        mtu: Int = 0,
        splitMode: SplitMode = SplitMode.OFF,
        splitApps: Set<String> = emptySet(),
        endpointPortOverride: Int = 0,
        stripIpv6: Boolean = false,
        stripIpv4: Boolean = false
    ): String {
        val lines = configText.replace("\r\n", "\n").replace('\r', '\n').split("\n").toMutableList()
        val ifaceStart = lines.indexOfFirst { it.trim().equals("[Interface]", ignoreCase = true) }
        if (ifaceStart < 0) return configText

        fun interfaceEnd(): Int {
            for (i in ifaceStart + 1 until lines.size) {
                if (lines[i].trim().startsWith("[")) return i
            }
            return lines.size
        }

        fun keyOf(line: String): String? {
            val t = line.trim()
            if (t.isEmpty() || t.startsWith("#") || t.startsWith("[")) return null
            val eq = t.indexOf('=')
            if (eq < 0) return null
            return t.substring(0, eq).trim().lowercase()
        }

        val inserts = mutableListOf<String>()
        val remove = mutableSetOf<String>()

        val dns = dnsOverride.trim()
        if (dns.isNotBlank()) {
            remove += "dns"
            inserts += "DNS = $dns"
        }
        if (mtu in 1..9000) {
            remove += "mtu"
            inserts += "MTU = $mtu"
        }
        val apps = splitApps.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
        if (splitMode != SplitMode.OFF && apps.isNotEmpty()) {
            remove += splitKeys
            val key = if (splitMode == SplitMode.INCLUDE) "IncludedApplications" else "ExcludedApplications"
            inserts += "$key = ${apps.joinToString(", ")}"
        }

        if (remove.isNotEmpty()) {
            val end = interfaceEnd()
            for (i in end - 1 downTo ifaceStart + 1) {
                val k = keyOf(lines[i])
                if (k != null && k in remove) lines.removeAt(i)
            }
        }

        if (inserts.isNotEmpty()) {
            val end = interfaceEnd()
            // Skip trailing blank lines at the end of the section when inserting.
            var at = end
            while (at > ifaceStart + 1 && lines[at - 1].isBlank()) at--
            lines.addAll(at, inserts)
        }

        if (stripIpv6 || stripIpv4) {
            val toRemove = mutableListOf<Int>()
            for (i in lines.indices) {
                if (keyOf(lines[i]) == "allowedips") {
                    val eq = lines[i].indexOf('=')
                    val head = lines[i].substring(0, eq + 1)
                    val tokens = lines[i].substring(eq + 1).split(",")
                        .map { it.trim() }
                        .filter { tok ->
                            tok.isNotEmpty() &&
                                !(stripIpv6 && tok == "::/0") &&
                                !(stripIpv4 && tok == "0.0.0.0/0")
                        }
                    if (tokens.isEmpty()) toRemove += i else lines[i] = head + " " + tokens.joinToString(", ")
                }
            }
            toRemove.asReversed().forEach { lines.removeAt(it) }
        }

        if (endpointPortOverride in 1..65535) {
            for (i in lines.indices) {
                if (keyOf(lines[i]) == "endpoint") {
                    val eq = lines[i].indexOf('=')
                    val head = lines[i].substring(0, eq + 1)
                    val value = lines[i].substring(eq + 1).trim()
                    lines[i] = head + " " + withPort(value, endpointPortOverride)
                }
            }
        }

        return lines.joinToString("\n").trimEnd().plus("\n")
    }

    /** Rewrites the port of an endpoint value, preserving hosts incl. IPv6 `[::1]:51820`. */
    private fun withPort(endpoint: String, port: Int): String {
        val v = endpoint.trim()
        if (v.startsWith("[")) {
            val close = v.indexOf(']')
            if (close >= 0) return v.substring(0, close + 1) + ":" + port
            return v + ":" + port
        }
        val lastColon = v.lastIndexOf(':')
        return if (lastColon > 0) v.substring(0, lastColon) + ":" + port else "$v:$port"
    }
}

/** Applies the user's current settings to a stored server config (connect-time copy). */
object EffectiveConfig {
    fun apply(context: Context, server: Server): Server {
        val s = AppSettings(context).load()
        return applyWith(server, s)
    }

    fun applyWith(server: Server, s: AppSettingsData): Server = server.copy(
        config = ConfigEditor.applyOverrides(
            server.config,
            dnsOverride = server.ovDns.ifBlank { s.dnsOverride },
            mtu = if (server.ovMtu > 0) server.ovMtu else s.mtu,
            splitMode = s.splitMode,
            splitApps = s.splitApps,
            endpointPortOverride = if (server.ovPort > 0) server.ovPort else s.endpointPortOverride,
            stripIpv6 = s.disableIpv6,
            stripIpv4 = s.ipv6Only
        )
    )
}
