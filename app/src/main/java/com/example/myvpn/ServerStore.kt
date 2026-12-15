package com.example.myvpn

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.wireguard.config.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.util.Locale
import java.util.UUID

data class Server(
    val id: String,
    val name: String,
    val country: String, // ISO 3166 two-letter code, or "ZZ" for unknown
    val config: String,
    val favorite: Boolean = false,
    /** Subscription URL this server came from ("" = manually imported). */
    val source: String = "",
    /** Per-server overrides (blank/0 = fall back to global settings). */
    val ovDns: String = "",
    val ovMtu: Int = 0,
    val ovPort: Int = 0
)

object Countries {
    fun name(code: String): String =
        if (code == "ZZ" || code.length != 2) "Other"
        else Locale("", code).getDisplayCountry(Locale.ENGLISH).ifBlank { code }

    fun flag(code: String): String {
        if (code.length != 2 || code == "ZZ") return "🌐"
        val up = code.uppercase(Locale.ROOT)
        return String(Character.toChars(0x1F1E6 + (up[0] - 'A'))) +
            String(Character.toChars(0x1F1E6 + (up[1] - 'A')))
    }

    /** "us-nyc-wg-001.conf", "NL-FREE#12.conf", "de_berlin.conf" -> US / NL / DE. */
    fun fromFileName(fileName: String): String {
        val m = Regex("^([A-Za-z]{2})[-_ .#]").find(fileName)
        return m?.groupValues?.get(1)?.uppercase(Locale.ROOT) ?: "ZZ"
    }

    /**
     * Human city label derived from a server name, e.g. "us-nyc-01" -> "Nyc",
     * "DE Berlin WG 03" -> "Berlin", "My Server" -> "My Server".
     * Falls back to the country name when nothing usable remains.
     */
    fun cityOf(serverName: String, country: String): String {
        var s = serverName.substringBeforeLast('.').trim()
        s = s.replace(Regex("(?i)^[A-Za-z]{2}[-_ .#]"), "")
        s = s.replace(Regex("(?i)[-_ ]?(wg|wireguard)[-_ ]?\\d{1,4}$"), "")
        s = s.replace(Regex("[-_ ]\\d{1,4}$"), "")
        s = s.replace(Regex("[-_]+"), " ").trim()
        if (s.isBlank()) return name(country)
        return s.split(" ").joinToString(" ") { w ->
            if (w.length <= 3 && w.all { it.isLetter() }) w.uppercase(Locale.ROOT)
            else w.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }
}

/** Stores imported WireGuard configs (which contain private keys) in encrypted preferences. */
class ServerStore(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context)

    /**
     * Fail-closed encrypted prefs. Configs contain WireGuard private keys, so
     * there is deliberately NO plaintext fallback (a previous version silently
     * used one, which would write keys unencrypted if the AndroidKeyStore key
     * became unavailable). On failure the broken file is wiped and creation
     * retried once with a fresh master key (stored servers are then lost and
     * must be re-imported, but never exposed in plaintext); a second failure
     * throws instead of degrading security.
     */
    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        val appCtx = context.applicationContext
        fun build(): SharedPreferences {
            val key = MasterKey.Builder(appCtx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            return EncryptedSharedPreferences.create(
                appCtx, "servers_secure", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
        return try {
            build()
        } catch (e: Exception) {
            appCtx.deleteSharedPreferences("servers_secure")
            try {
                build()
            } catch (e2: Exception) {
                throw IllegalStateException(
                    "Encrypted server storage unavailable; configs must be re-imported", e2
                )
            }
        }
    }

    fun load(): List<Server> {
        // Per-entry tolerance: one malformed entry must never discard (and then
        // overwrite) the whole server list. Bad entries are skipped and logged.
        val raw = try {
            prefs.getString("servers", "[]") ?: "[]"
        } catch (e: Exception) {
            AppLog.add("ServerStore", "load failed (${e.localizedMessage}); keeping in-memory/empty list")
            return emptyList()
        }
        val arr = try {
            JSONArray(raw)
        } catch (e: Exception) {
            AppLog.add("ServerStore", "stored servers JSON corrupt (${e.localizedMessage}); treating as empty")
            return emptyList()
        }
        val out = mutableListOf<Server>()
        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                val id = o.optString("id")
                val cfg = o.optString("config")
                if (id.isBlank() || cfg.isBlank()) continue
                out += Server(
                    id = id,
                    name = o.optString("name", "Server"),
                    country = o.optString("country", "ZZ"),
                    config = cfg,
                    favorite = o.optBoolean("favorite", false),
                    source = o.optString("source", ""),
                    ovDns = o.optString("ovDns", ""),
                    ovMtu = o.optInt("ovMtu", 0),
                    ovPort = o.optInt("ovPort", 0)
                )
            } catch (e: Exception) {
                AppLog.add("ServerStore", "skipped malformed server entry #$i (${e.localizedMessage})")
            }
        }
        return out
    }

    fun save(list: List<Server>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().put("id", s.id).put("name", s.name)
                    .put("country", s.country).put("config", s.config)
                    .put("favorite", s.favorite).put("source", s.source)
                    .put("ovDns", s.ovDns).put("ovMtu", s.ovMtu).put("ovPort", s.ovPort)
            )
        }
        prefs.edit().putString("servers", arr.toString()).apply()
    }

    companion object {
        /**
         * Serializes load→merge→save cycles across concurrent importers
         * (backup merge, subscription refresh, free-server load) so a later
         * snapshot cannot silently overwrite servers another merge just added.
         */
        val mergeLock = Any()

        /** Returns the new Server, or throws if the text is not a valid WireGuard config. */
        fun create(
            name: String, country: String, configText: String,
            favorite: Boolean = false, source: String = ""
        ): Server {
            validate(configText)
            return Server(
                UUID.randomUUID().toString(),
                name.ifBlank { "Server" },
                country.uppercase(Locale.ROOT).ifBlank { "ZZ" },
                configText.trim(),
                favorite,
                source
            )
        }

        /** Throws if [configText] does not parse as a WireGuard config. */
        fun validate(configText: String) {
            Config.parse(ByteArrayInputStream(configText.toByteArray()))
        }

        /** First peer's endpoint (`host:port`) parsed from the config, or null. */
        fun endpointOf(configText: String): String? =
            endpointHostPort(configText)?.let { (host, port) -> "$host:$port" }

        fun endpointHostPort(configText: String): Pair<String, Int>? = try {
            val cfg = Config.parse(ByteArrayInputStream(configText.toByteArray()))
            cfg.peers.firstOrNull()?.endpoint?.orElse(null)?.let { it.host to it.port }
        } catch (e: Exception) {
            null
        }

        /**
         * Best-effort reachability check for a server's endpoint host: measures DNS
         * resolution, then an ICMP/TCP reachability probe (2.5s). WireGuard itself
         * speaks UDP, so a failed probe does not prove the server is down — the
         * in-app handshake indicator after connecting is authoritative.
         */
        /** Numeric latency (ms) to the endpoint host, or null when unreachable/unresolvable. */
        suspend fun pingMs(configText: String): Long? = withContext(Dispatchers.IO) {
            val (host, _) = endpointHostPort(configText) ?: return@withContext null
            val t0 = System.nanoTime()
            try {
                val ip = InetAddress.getByName(host.trim('[', ']'))
                if (ip.isReachable(2500)) (System.nanoTime() - t0) / 1_000_000 else null
            } catch (e: Exception) {
                null
            }
        }

    }
}
