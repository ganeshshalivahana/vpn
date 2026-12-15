package com.example.myvpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class AuditResult(
    val grade: String,
    val score: Int,
    val issues: List<String>
)

/** Static checks over a stored WireGuard config: grades config hygiene A–F. */
object ConfigAudit {

    fun audit(
        server: Server,
        all: List<Server>,
        endpointCounts: Map<String, Int>? = null
    ): AuditResult {
        val lines = server.config.replace("\r\n", "\n").split("\n")
        fun valueIn(section: String, key: String): String? {
            var current = ""
            for (line in lines) {
                val t = line.trim()
                if (t.startsWith("[") && t.endsWith("]")) {
                    current = t.trim('[', ']').lowercase(Locale.ROOT)
                    continue
                }
                if (current == section) {
                    val eq = t.indexOf('=')
                    if (eq > 0 && t.substring(0, eq).trim().equals(key, ignoreCase = true)) {
                        return t.substring(eq + 1).trim()
                    }
                }
            }
            return null
        }

        var score = 100
        val issues = mutableListOf<String>()

        val allowed = valueIn("peer", "AllowedIPs") ?: ""
        val allowedTokens = allowed.split(",").map { it.trim() }
        if ("0.0.0.0/0" !in allowedTokens) {
            score -= 15
            issues += "Not full-tunnel (no 0.0.0.0/0 route)"
        }
        if ("::/0" !in allowedTokens) {
            score -= 15
            issues += "IPv6 leak risk (no ::/0 route)"
        }
        if (valueIn("interface", "DNS").isNullOrBlank()) {
            score -= 10
            issues += "No DNS set — queries may leak to local resolver"
        }
        val mtu = valueIn("interface", "MTU")?.toIntOrNull()
        if (mtu == null) {
            score -= 5
            issues += "No MTU set (fragmentation possible)"
        } else if (mtu > 1400) {
            score -= 10
            issues += "MTU $mtu is high — may fragment on mobile networks"
        }
        if (valueIn("peer", "PersistentKeepalive").isNullOrBlank()) {
            score -= 5
            issues += "No PersistentKeepalive (NAT dropouts possible)"
        }
        val endpoint = valueIn("peer", "Endpoint")
        if (endpoint.isNullOrBlank()) {
            score -= 20
            issues += "No endpoint — server unreachable"
        } else if (endpoint.substringAfterLast(":", "") == "51820") {
            score -= 5
            issues += "Default port 51820 (easier for networks to block)"
        }
        if (valueIn("interface", "PrivateKey").isNullOrBlank()) {
            score -= 20
            issues += "Missing private key"
        }
        if (valueIn("peer", "PublicKey").isNullOrBlank()) {
            score -= 20
            issues += "Missing server public key"
        }
        // Endpoint parse is a full WireGuard Config.parse: count endpoints via a
        // precomputed map (O(n) parses) instead of re-parsing per server per audit.
        val counts = endpointCounts ?: all.mapNotNull { ServerStore.endpointOf(it.config) }
            .groupingBy { it }.eachCount()
        val dupCount = ServerStore.endpointOf(server.config)?.let { counts[it] ?: 0 } ?: 0
        if (dupCount > 1) {
            score -= 10
            issues += "Duplicate endpoint shared by $dupCount servers"
        }

        val clamped = score.coerceIn(0, 100)
        val grade = when {
            clamped >= 90 -> "A"
            clamped >= 75 -> "B"
            clamped >= 60 -> "C"
            clamped >= 40 -> "D"
            else -> "F"
        }
        return AuditResult(grade, clamped, issues)
    }

    fun auditAll(servers: List<Server>): Map<String, AuditResult> {
        val counts = servers.mapNotNull { ServerStore.endpointOf(it.config) }
            .groupingBy { it }.eachCount()
        return servers.associate { it.id to audit(it, servers, counts) }
    }
}

/** Daily privacy-score entries (one per day, last 30 kept). */
object PrivacyHistory {

    fun load(context: Context): List<Pair<Long, Int>> = try {
        val arr = JSONArray(SecurePrefs.get(context, "privacy_history") ?: "[]")
        // SecurePrefs.get never returns null in our impl, but be defensive:
        loadFrom(arr)
    } catch (e: Exception) {
        emptyList()
    }

    private fun loadFrom(arr: JSONArray): List<Pair<Long, Int>> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            o.optLong("ts") to o.optInt("score")
        }.sortedBy { it.first }

    fun record(context: Context, score: Int): List<Pair<Long, Int>> {
        val now = Calendar.getInstance()
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = dayFmt.format(now.time)
        val existing = load(context).filter { dayFmt.format(java.util.Date(it.first)) != today }
        val updated = (existing + (now.timeInMillis to score)).sortedBy { it.first }.takeLast(30)
        val arr = JSONArray()
        updated.forEach { (ts, sc) -> arr.put(JSONObject().put("ts", ts).put("score", sc)) }
        SecurePrefs.put(context, "privacy_history", arr.toString())
        return updated
    }
}

data class IpTimelineEntry(
    val ts: Long,
    val ip: String,
    val city: String,
    val country: String,
    val lat: Double,
    val lon: Double
)

/** Exit-IP timeline: appended whenever the observed public IP changes. */
object IpTimeline {

    fun load(context: Context): List<IpTimelineEntry> = try {
        val arr = JSONArray(SecurePrefs.get(context, "ip_timeline") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            IpTimelineEntry(
                ts = o.optLong("ts"),
                ip = o.optString("ip"),
                city = o.optString("city"),
                country = o.optString("country"),
                lat = o.optDouble("lat", 0.0),
                lon = o.optDouble("lon", 0.0)
            )
        }.sortedByDescending { it.ts }
    } catch (e: Exception) {
        emptyList()
    }

    fun record(context: Context, info: IpInfo): List<IpTimelineEntry> {
        val current = load(context)
        if (!info.hasGeo || current.firstOrNull()?.ip == info.ip) return current
        val entry = IpTimelineEntry(
            System.currentTimeMillis(), info.ip, info.city, info.country, info.lat, info.lon
        )
        val merged = (listOf(entry) + current).take(50)
        val arr = JSONArray()
        merged.forEach { e ->
            arr.put(
                JSONObject().put("ts", e.ts).put("ip", e.ip).put("city", e.city)
                    .put("country", e.country).put("lat", e.lat).put("lon", e.lon)
            )
        }
        SecurePrefs.put(context, "ip_timeline", arr.toString())
        return merged
    }
}
