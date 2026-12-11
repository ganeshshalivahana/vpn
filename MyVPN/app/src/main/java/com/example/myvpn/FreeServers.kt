package com.example.myvpn

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Built-in free servers: loads a daily-rebuilt, connection-tested public
 * WireGuard list (mostly Cloudflare WARP endpoints) and converts
 * `wireguard://` URIs into configs. Entries that need AmneziaWG junk
 * packets (wnoise/jc/ifp params) are skipped — the stock tunnel engine
 * cannot use them. Loaded servers are tagged [SOURCE_TAG] so a refresh
 * replaces them without touching manually imported servers.
 */
object FreeWireGuardServers {

    const val SOURCE_URL =
        "https://raw.githubusercontent.com/morpheusadam/v2ray-config/main/subs/bundles/wireguard.txt"
    const val SOURCE_TAG = "builtin:warp"
    const val MAX_SERVERS = 40

    data class FreeEntry(val name: String, val country: String, val config: String)

    /** Display name for a geolocated free server, e.g. "Francisco · US · WARP". */
    internal fun freeName(countryCode: String, city: String, endpoint: String): String {
        val cleanCity = city.trim().replace(Regex("\\s+"), " ")
        return if (cleanCity.isNotBlank()) "$cleanCity · $countryCode · WARP" else "WARP · $countryCode · $endpoint"
    }

    suspend fun load(context: Context, maxCount: Int = MAX_SERVERS): Int = withContext(Dispatchers.IO) {
        val text = HttpFetch.getHttps(SOURCE_URL, 3_000_000)
        val parsed = parseEntries(text, maxCount)
        if (parsed.isEmpty()) return@withContext 0
        // Country/city-tag entries whose fragment had no flag/code by geolocating
        // the endpoint IP (concurrent, cached per IP /24 to respect geo API limits).
        val prefixCache = java.util.concurrent.ConcurrentHashMap<String, IpInfo>()
        val semaphore = Semaphore(6)
        val candidates = coroutineScope {
            parsed.map { entry ->
                async {
                    if (entry.country != "ZZ") {
                        entry
                    } else {
                        semaphore.withPermit {
                            val endpoint = entry.name.substringAfterLast("·").trim()
                            val host = endpoint.substringBeforeLast(":")
                            val ip = try {
                                java.net.InetAddress.getByName(host).hostAddress
                            } catch (e: Exception) {
                                null
                            }
                            val prefix = ip?.split(".")?.take(3)?.joinToString(".")
                            val info = when {
                                ip == null -> null
                                prefix != null && prefixCache.containsKey(prefix) -> prefixCache[prefix]
                                else -> IpInfoFetcher.fetchInfoForIp(ip).also {
                                    if (it != null && prefix != null) prefixCache[prefix] = it
                                }
                            }
                            val cc = info?.countryCode?.uppercase(Locale.ROOT)?.takeIf { it.length == 2 && it != "ZZ" }
                            if (cc != null) {
                                val city = info.city.trim()
                                entry.copy(
                                    country = cc,
                                    name = if (city.isNotBlank()) freeName(cc, city, endpoint) else "WARP · $cc · $endpoint"
                                )
                            } else {
                                entry
                            }
                        }
                    }
                }
            }.awaitAll()
        }

        val store = ServerStore(context)
        val kept = store.load().filter { it.source != SOURCE_TAG }.toMutableList()
        val seenConfigs = kept.map { it.config.trim() }.toMutableSet()
        val takenNames = kept.map { it.name }.toMutableSet()
        var added = 0
        for (c in candidates) {
            val trimmed = c.config.trim()
            if (trimmed in seenConfigs) continue
            var name = c.name
            var i = 2
            while (name in takenNames) {
                name = "${c.name} ($i)"
                i++
            }
            takenNames += name
            seenConfigs += trimmed
            kept += ServerStore.create(name, c.country, c.config, source = SOURCE_TAG)
            added++
        }
        if (added > 0) store.save(kept)
        AppLog.add("FreeServers", "loaded $added built-in server(s)")
        added
    }

    /** Percent-decodes %XX sequences only ('+' is preserved — it is valid in base64 keys). */
    internal fun percentDecode(s: String): String {
        if (!s.contains('%')) return s
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val hex = s.substring(i + 1, i + 3)
                val v = hex.toIntOrNull(16)
                if (v != null) {
                    out.write(v)
                    i += 3
                    continue
                }
            }
            out.write(c.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return out.toByteArray().decodeToString()
    }

    private fun countryFromFragment(fragment: String): String {
        // Regional-indicator flag pair -> ISO code.
        val cps = fragment.codePoints().toArray()
        for (idx in 0 until cps.size - 1) {
            val a = cps[idx]
            val b = cps[idx + 1]
            if (a in 0x1F1E6..0x1F1FF && b in 0x1F1E6..0x1F1FF) {
                val cc = String(
                    charArrayOf(
                        ('A' + (a - 0x1F1E6)).toChar(),
                        ('A' + (b - 0x1F1E6)).toChar()
                    )
                )
                if (Countries.name(cc) != "Other") return cc
            }
        }
        // Fallback: a bare two-letter token that is a real country code.
        val m = Regex("\\b([A-Z]{2})\\b").find(fragment.uppercase(Locale.ROOT))
        if (m != null && Countries.name(m.groupValues[1]) != "Other") return m.groupValues[1]
        return "ZZ"
    }

    /**
     * Parses `wireguard://privatekey@endpoint:port?publickey=..&address=..`
     * lines into validated configs. Pure text processing (unit-testable).
     */
    fun parseEntries(text: String, maxCount: Int = MAX_SERVERS): List<FreeEntry> {
        val out = mutableListOf<FreeEntry>()
        val seenEndpoints = mutableSetOf<String>()
        for (rawLine in text.lineSequence()) {
            if (out.size >= maxCount) break
            val line = rawLine.trim()
            if (!line.startsWith("wireguard://")) continue

            val rest = line.removePrefix("wireguard://")
            val fragIdx = rest.indexOf('#')
            val beforeFrag = if (fragIdx >= 0) rest.substring(0, fragIdx) else rest
            val fragment = if (fragIdx >= 0) percentDecode(rest.substring(fragIdx + 1)) else ""
            val qIdx = beforeFrag.indexOf('?')
            val authority = if (qIdx >= 0) beforeFrag.substring(0, qIdx) else beforeFrag
            val query = if (qIdx >= 0) beforeFrag.substring(qIdx + 1) else ""

            val atIdx = authority.lastIndexOf('@')
            if (atIdx < 0) continue
            val privateKey = percentDecode(authority.substring(0, atIdx)).trim()
            val endpoint = authority.substring(atIdx + 1).trim()
            if (privateKey.isBlank() || endpoint.isBlank()) continue
            if (!seenEndpoints.add(endpoint)) continue

            val params = mutableMapOf<String, String>()
            if (query.isNotEmpty()) {
                for (pair in query.split('&')) {
                    val eq = pair.indexOf('=')
                    if (eq > 0) params[pair.substring(0, eq).lowercase(Locale.ROOT)] =
                        percentDecode(pair.substring(eq + 1)).trim()
                }
            }
            // AmneziaWG junk/obfuscation params need a special backend — skip those entries.
            if (params.keys.any { it in JunkKeys }) continue

            val publicKey = params["publickey"] ?: continue
            val address = params["address"] ?: continue
            val mtu = params["mtu"]?.toIntOrNull()
            val keepalive = params["keepalive"]?.toIntOrNull() ?: 25
            val allowedIps = params["allowed_ips"] ?: params["allowedips"] ?: "0.0.0.0/0, ::/0"
            val dns = params["dns"] ?: "1.1.1.1"
            val preshared = params["presharedkey"]

            val cc = countryFromFragment(fragment)
            val name = if (cc != "ZZ") "WARP · $cc · $endpoint" else "WARP · $endpoint"

            val config = buildString {
                appendLine("[Interface]")
                appendLine("PrivateKey = $privateKey")
                appendLine("Address = $address")
                appendLine("DNS = $dns")
                if (mtu != null) appendLine("MTU = $mtu")
                appendLine()
                appendLine("[Peer]")
                appendLine("PublicKey = $publicKey")
                if (!preshared.isNullOrBlank()) appendLine("PresharedKey = $preshared")
                appendLine("AllowedIPs = $allowedIps")
                appendLine("Endpoint = $endpoint")
                appendLine("PersistentKeepalive = $keepalive")
            }
            try {
                ServerStore.validate(config)
            } catch (e: Exception) {
                continue
            }
            out += FreeEntry(name, cc, config.trim())
        }
        return out
    }

    private val JunkKeys = setOf(
        "wnoise", "wnoisecount", "wnoisedelay", "wpayloadsize",
        "jc", "jmin", "jmax", "s1", "s2", "s3", "s4", "h1", "h2", "h3", "h4", "ifp", "ifps"
    )
}
