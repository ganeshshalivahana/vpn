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
 * Built-in free servers.
 *
 * Primary source ([REAL_SOURCE_URL], FastNodes): round-trip-verified public
 * WireGuard endpoints in many countries. These are real servers — traffic
 * exits in the server's own country, so the public IP changes country as
 * users expect. Published as Clash YAML; [parseClashYaml] converts entries
 * to configs.
 *
 * Fallback source ([SOURCE_URL]): `wireguard://` URIs that are almost all
 * Cloudflare WARP accounts. WARP always exits near the user (anycast), so
 * its country labels never represent the exit country; it is only used if
 * the primary source is unreachable, and its entries are labelled
 * "(exit near you)".
 *
 * Entries that need AmneziaWG junk packets (wnoise/jc/ifp params, non-zero
 * `reserved` bytes) are skipped — the stock tunnel engine cannot use them.
 * Loaded servers are tagged so a refresh replaces them (including purge of
 * the old WARP-only tag) without touching manually imported servers.
 */
object FreeWireGuardServers {

    const val REAL_SOURCE_URL =
        "https://raw.githubusercontent.com/rtwo2/FastNodes/outputs/sub/protocols/wireguard.txt"
    const val REAL_SOURCE_TAG = "builtin:realwg"
    const val SOURCE_URL =
        "https://raw.githubusercontent.com/morpheusadam/v2ray-config/main/subs/bundles/wireguard.txt"
    const val SOURCE_TAG = "builtin:warp"
    const val MAX_SERVERS = 40

    data class FreeEntry(val name: String, val country: String, val config: String)

    /**
     * Display name for a geolocated free server, e.g. "Francisco · US · WARP (exit near you)".
     * The country/city here describes the endpoint claim, NOT the exit: free
     * Cloudflare WARP always exits near the user, so the name must say so —
     * otherwise a "DE" WARP server showing the home-country IP looks like a leak.
     */
    internal fun freeName(countryCode: String, city: String, endpoint: String): String {
        val cleanCity = city.trim().replace(Regex("\\s+"), " ")
        return if (cleanCity.isNotBlank()) "$cleanCity · $countryCode · WARP (exit near you)"
        else "WARP · $countryCode · $endpoint (exit near you)"
    }

    /** Display name for a real-exit server, e.g. "Berlin · DE · 203.0.113.7:51820". */
    internal fun realName(countryCode: String, city: String, endpoint: String): String {
        val cleanCity = city.trim().replace(Regex("\\s+"), " ")
        return if (cleanCity.isNotBlank()) "$cleanCity · $countryCode · $endpoint"
        else "$countryCode · $endpoint"
    }

    suspend fun load(context: Context, maxCount: Int = MAX_SERVERS): Int = withContext(Dispatchers.IO) {
        // Real-exit servers first; WARP URIs only as a fallback.
        var fromYaml = false
        var parsed = try {
            parseClashYaml(HttpFetch.getHttps(REAL_SOURCE_URL, 3_000_000), maxCount)
                .also { if (it.isNotEmpty()) fromYaml = true }
        } catch (e: Exception) {
            AppLog.add("FreeServers", "real-exit source failed, falling back: ${e.localizedMessage}")
            emptyList()
        }
        if (parsed.isEmpty()) {
            parsed = parseEntries(HttpFetch.getHttps(SOURCE_URL, 3_000_000), maxCount)
        }
        if (parsed.isEmpty()) return@withContext 0
        val sourceTag = if (fromYaml) REAL_SOURCE_TAG else SOURCE_TAG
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
                                    name = if (fromYaml) realName(cc, city, endpoint) else freeName(cc, city, endpoint)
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
        // Locked load→merge→save (shared with backup/subscription merges).
        // Replace every built-in set (both tags) so upgrading installs shed
        // the old WARP-only servers instead of keeping stale country labels.
        val added = synchronized(ServerStore.mergeLock) {
            val kept = store.load().filter { it.source != SOURCE_TAG && it.source != REAL_SOURCE_TAG }.toMutableList()
            val seenConfigs = kept.map { it.config.trim() }.toMutableSet()
            val takenNames = kept.map { it.name }.toMutableSet()
            var count = 0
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
                kept += ServerStore.create(name, c.country, c.config, source = sourceTag)
                count++
            }
            if (count > 0) store.save(kept)
            count
        }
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

    /** Decodes YAML double-quoted escapes (\U0001F1FA, \uXXXX, \n, \", \\). */
    internal fun decodeYamlEscapes(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    'U' -> {
                        val hex = s.substring(i + 2, minOf(i + 10, s.length))
                        val cp = hex.toIntOrNull(16)
                        if (cp != null && hex.length == 8) {
                            out.appendCodePoint(cp); i += 10; continue
                        }
                    }
                    'u' -> {
                        val hex = s.substring(i + 2, minOf(i + 6, s.length))
                        val cp = hex.toIntOrNull(16)
                        if (cp != null && hex.length == 4) {
                            out.appendCodePoint(cp); i += 6; continue
                        }
                    }
                    'n' -> { out.append('\n'); i += 2; continue }
                    't' -> { out.append('\t'); i += 2; continue }
                    '"', '\\', '\'' -> { out.append(s[i + 1]); i += 2; continue }
                }
            }
            out.append(c); i++
        }
        return out.toString()
    }

    private fun yamlScalar(raw: String): String {
        var v = raw.trim()
        val wasDouble = v.length >= 2 && v.first() == '"' && v.last() == '"'
        val wasSingle = v.length >= 2 && v.first() == '\'' && v.last() == '\''
        if (wasDouble || wasSingle) v = v.substring(1, v.length - 1)
        if (wasDouble) v = decodeYamlEscapes(v)
        return v.trim()
    }

    /**
     * Parses Clash YAML WireGuard proxies (FastNodes format) into validated
     * configs. Pure text processing (unit-testable). Entries needing
     * non-zero `reserved` bytes (WARP-style obfuscation the stock engine
     * cannot speak) and entries missing key material are skipped. The
     * result is diversified across countries (max 3 per country first) so
     * the cap cannot be consumed by a single country's endpoints.
     */
    fun parseClashYaml(text: String, maxCount: Int = MAX_SERVERS): List<FreeEntry> {
        val fieldRe = Regex("(?m)^\\s*(server|port|ip|public-key|private-key|allowed-ips|dns|mtu|preshared-key|persistent-keepalive):\\s*(.+)$")
        val reservedRe = Regex("(?m)^\\s*-\\s*(\\d+)\\s*$")
        val segments = text.split("\n- name:")
        val out = mutableListOf<FreeEntry>()
        val seenEndpoints = mutableSetOf<String>()
        for (segment in segments) {
            if (out.size >= maxCount * 3) break // generous pool for diversification below
            val segLines = segment.lines()
            val rawName = segLines.firstOrNull()?.trim()?.trim('"', '\'')
                ?.let { decodeYamlEscapes(it) } ?: continue
            val fields = fieldRe.findAll(segment).associate { it.groupValues[1] to yamlScalar(it.groupValues[2]) }
            val server = fields["server"].orEmpty()
            val port = fields["port"]?.toIntOrNull() ?: continue
            val priv = fields["private-key"].orEmpty()
            val pub = fields["public-key"].orEmpty()
            val address = fields["ip"].orEmpty()
            if (server.isBlank() || priv.isBlank() || pub.isBlank() || address.isBlank()) continue
            val endpoint = "$server:$port"
            if (!seenEndpoints.add(endpoint)) continue
            // Non-zero reserved bytes = WARP/Amnezia-style client-id obfuscation.
            val reservedVals = reservedRe.findAll(segment).map { it.groupValues[1].toIntOrNull() ?: 0 }
            if (reservedVals.any { it != 0 }) continue
            val cc = countryFromFragment(rawName)
            val cleanName = rawName
                .replace(Regex("[\\uD83C][\\uDDE6-\\uDDFF][\\uD83C][\\uDDE6-\\uDDFF]"), "")
                .substringBefore(" |").trim()
            val name = when {
                cc != "ZZ" && cleanName.isNotBlank() -> cleanName
                cc != "ZZ" -> realName(cc, "", endpoint)
                else -> "WG · $endpoint" // geolocated later in load() (name must end with endpoint)
            }
            val allowedIps = fields["allowed-ips"]?.takeIf { it.isNotBlank() } ?: "0.0.0.0/0, ::/0"
            val mtu = fields["mtu"]?.toIntOrNull()
            val dns = fields["dns"]?.takeIf { it.isNotBlank() }
            val preshared = fields["preshared-key"]?.takeIf { it.isNotBlank() }
            val keepalive = fields["persistent-keepalive"]?.toIntOrNull()
            val config = buildString {
                appendLine("[Interface]")
                appendLine("PrivateKey = $priv")
                appendLine("Address = $address")
                if (dns != null) appendLine("DNS = $dns")
                if (mtu != null) appendLine("MTU = $mtu")
                appendLine()
                appendLine("[Peer]")
                appendLine("PublicKey = $pub")
                if (!preshared.isNullOrBlank()) appendLine("PresharedKey = $preshared")
                appendLine("AllowedIPs = $allowedIps")
                appendLine("Endpoint = $endpoint")
                if (keepalive != null) appendLine("PersistentKeepalive = $keepalive")
            }
            try {
                ServerStore.validate(config)
            } catch (e: Exception) {
                continue
            }
            out += FreeEntry(name, cc, config.trim())
        }
        if (out.size <= maxCount) return out
        // Diversify: first pass caps each known country at 3 (ZZ uncapped-ish),
        // second pass fills any remaining slots in source order.
        val picked = mutableListOf<FreeEntry>()
        val perCountry = mutableMapOf<String, Int>()
        for (e in out) {
            if (picked.size >= maxCount) break
            val cap = if (e.country == "ZZ") 12 else 3
            val n = perCountry.getOrDefault(e.country, 0)
            if (n < cap) { picked += e; perCountry[e.country] = n + 1 }
        }
        if (picked.size < maxCount) {
            for (e in out) {
                if (picked.size >= maxCount) break
                if (e !in picked) picked += e
            }
        }
        return picked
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
            val name = if (cc != "ZZ") "WARP · $cc · $endpoint (exit near you)" else "WARP · $endpoint (exit near you)"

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
