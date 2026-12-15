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

    private val dnsTokenRe = Regex("^[A-Za-z0-9._:%-]+$")
    private val packageRe = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    /**
     * Sanitizes a DNS override before it is interpolated into the config text.
     * Overrides can arrive via backup/profile import, so anything that is not
     * a plain comma-separated list of IP/host tokens (no newlines, section
     * brackets, '=' or '#') is rejected wholesale — returning "" disables the
     * override instead of ever allowing config-section injection.
     */
    internal fun sanitizeDns(raw: String): String {
        val tokens = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return ""
        if (!tokens.all { dnsTokenRe.matches(it) }) return ""
        return tokens.joinToString(", ")
    }

    /** Filters split-tunnel app entries to well-formed package names only. */
    internal fun sanitizeApps(raw: Set<String>): List<String> =
        raw.map { it.trim() }
            .filter { packageRe.matches(it) }
            .distinct().sorted()

    fun applyOverrides(
        configText: String,
        dnsOverride: String = "",
        mtu: Int = 0,
        splitMode: SplitMode = SplitMode.OFF,
        splitApps: Set<String> = emptySet(),
        endpointPortOverride: Int = 0,
        stripIpv6: Boolean = false,
        stripIpv4: Boolean = false,
        forceFullTunnel: Boolean = false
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

        val dns = sanitizeDns(dnsOverride)
        if (dns.isNotBlank()) {
            remove += "dns"
            inserts += "DNS = $dns"
        }
        if (mtu in 1..9000) {
            remove += "mtu"
            inserts += "MTU = $mtu"
        }
        val apps = sanitizeApps(splitApps)
        if (splitMode != SplitMode.OFF && apps.isNotEmpty()) {
            remove += splitKeys
            val key = if (splitMode == SplitMode.INCLUDE) "IncludedApplications" else "ExcludedApplications"
            inserts += "$key = ${apps.joinToString(", ")}"
        } else {
            // Split tunneling OFF (or no apps selected): strip any split lines the
            // imported config itself carries. Leaving a provider config's
            // IncludedApplications/ExcludedApplications in place silently bypasses
            // the tunnel for every app not listed there (e.g. the browser), so the
            // public IP stays the home IP even though the VPN shows connected.
            remove += splitKeys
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

        if (forceFullTunnel) {
            // Guarantee full-tunnel routing at connect time. A config whose peer
            // AllowedIPs covers only a subnet (or has no AllowedIPs at all) leaves
            // all other traffic on the physical network: the VPN looks connected,
            // internet works, but the public IP remains the home IP. If no peer
            // already provides a full v4/v6 route, add the missing full routes to
            // the first peer (the exit peer in single-peer and multi-hop configs;
            // a narrow entry peer in multi-hop is left untouched because the exit
            // peer already covers the full routes).
            fun sectionEnd(start: Int): Int {
                for (i in start + 1 until lines.size) {
                    if (lines[i].trim().startsWith("[")) return i
                }
                return lines.size
            }
            fun allowedTokensIn(start: Int, end: Int): List<String> =
                (start until end).flatMap { i ->
                    if (keyOf(lines[i]) == "allowedips") {
                        lines[i].substring(lines[i].indexOf('=') + 1).split(",")
                            .map { it.trim() }.filter { it.isNotEmpty() }
                    } else emptyList()
                }
            val peerStarts = lines.indices.filter {
                lines[it].trim().equals("[Peer]", ignoreCase = true)
            }
            if (peerStarts.isNotEmpty()) {
                val allTokens = peerStarts.flatMap { allowedTokensIn(it, sectionEnd(it)) }
                val allLower = allTokens.map { it.lowercase() }.toSet()
                val missing = mutableListOf<String>()
                if (!stripIpv4) {
                    val v4Full = "0.0.0.0/0" in allLower ||
                        ("0.0.0.0/1" in allLower && "128.0.0.0/1" in allLower)
                    if (!v4Full) missing += "0.0.0.0/0"
                }
                if (!stripIpv6) {
                    val v6Full = "::/0" in allLower ||
                        ("::/1" in allLower && "8000::/1" in allLower)
                    if (!v6Full) missing += "::/0"
                }
                val first = peerStarts.first()
                fun insertionPoint(start: Int, end: Int): Int {
                    var at = end
                    while (at > start + 1 && lines[at - 1].isBlank()) at--
                    return at
                }
                if (missing.isNotEmpty()) {
                    val firstEnd = sectionEnd(first)
                    val allowedIdx = (first until firstEnd).firstOrNull {
                        keyOf(lines[it]) == "allowedips"
                    }
                    if (allowedIdx == null) {
                        lines.add(insertionPoint(first, firstEnd), "AllowedIPs = ${missing.joinToString(", ")}")
                    } else {
                        val existing = allowedTokensIn(first, firstEnd)
                        val merged = existing + missing.filter { m ->
                            existing.none { it.equals(m, ignoreCase = true) }
                        }
                        lines[allowedIdx] = "AllowedIPs = ${merged.joinToString(", ")}"
                    }
                }
                // NAT keepalive on the first (exit) peer: without it mobile NATs
                // silently drop the UDP mapping and the tunnel goes dead minutes
                // after connecting.
                val firstEnd2 = sectionEnd(first)
                val hasKeepalive = (first until firstEnd2).any {
                    keyOf(lines[it]) == "persistentkeepalive"
                }
                if (!hasKeepalive) {
                    lines.add(insertionPoint(first, firstEnd2), "PersistentKeepalive = 25")
                }
            }
            // Default DNS when the config carries none: without a DNS entry the
            // resolver can fall back to the local network's DNS (leak).
            if (dns.isBlank()) {
                val end = interfaceEnd()
                val hasDns = (ifaceStart until end).any { keyOf(lines[it]) == "dns" }
                if (!hasDns) {
                    var at = end
                    while (at > ifaceStart + 1 && lines[at - 1].isBlank()) at--
                    lines.add(at, "DNS = 1.1.1.1, 1.0.0.1")
                }
            }
        }

        if (stripIpv6 || stripIpv4) {
            // Match both the plain /0 tokens and the split-half spellings
            // (0.0.0.0/1 + 128.0.0.0/1, ::/1 + 8000::/1 used by some generators);
            // stripping only the /0 token left those routes in place.
            val v4Tokens = setOf("0.0.0.0/0", "0.0.0.0/1", "128.0.0.0/1")
            val v6Tokens = setOf("::/0", "::/1", "8000::/1")
            val toRemove = mutableListOf<Int>()
            for (i in lines.indices) {
                if (keyOf(lines[i]) == "allowedips") {
                    val eq = lines[i].indexOf('=')
                    val head = lines[i].substring(0, eq + 1)
                    val tokens = lines[i].substring(eq + 1).split(",")
                        .map { it.trim() }
                        .filter { tok ->
                            val t = tok.lowercase()
                            tok.isNotEmpty() &&
                                !(stripIpv6 && t in v6Tokens) &&
                                !(stripIpv4 && t in v4Tokens)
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
            stripIpv4 = s.ipv6Only,
            // Always applied at connect time: a narrow/missing AllowedIPs in an
            // imported config must never leave traffic outside the tunnel.
            forceFullTunnel = true
        )
    )
}
