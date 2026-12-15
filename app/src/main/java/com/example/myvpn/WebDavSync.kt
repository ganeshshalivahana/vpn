package com.example.myvpn

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/**
 * Encrypted backup sync over WebDAV (works with any WebDAV server, incl. a
 * Drive-mounted folder or self-hosted Nextcloud). The payload is always the
 * passphrase-encrypted envelope from [EncryptedBackup] — the server only ever
 * sees ciphertext.
 */
object WebDavSync {

    private fun targetUrl(settings: AppSettingsData): String {
        val base = settings.webDavUrl.trim().trimEnd('/')
        require(base.startsWith("https://", ignoreCase = true)) { "WebDAV URL must be https://" }
        return if (base.endsWith("myvpn-backup.enc.json")) base else "$base/myvpn-backup.enc.json"
    }

    private fun authHeader(settings: AppSettingsData, context: Context): String {
        val pass = SecurePrefs.get(context, "webdav_password")
        val creds = "${settings.webDavUser}:$pass"
        return "Basic " + Base64.getEncoder().encodeToString(creds.toByteArray())
    }

    suspend fun upload(context: Context, passphrase: String): String? = withContext(Dispatchers.IO) {
        try {
            val settings = AppSettings(context).load()
            val plain = backupJson(ServerStore(context).load())
            val envelope = EncryptedBackup.encrypt(plain, passphrase)
            val conn = (URL(targetUrl(settings)).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                // Never silently follow redirects with an Authorization header:
                // a 3xx must surface as an error, not leak credentials cross-host.
                instanceFollowRedirects = false
                requestMethod = "PUT"
                doOutput = true
                setRequestProperty("Authorization", authHeader(settings, context))
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                conn.outputStream.use { it.write(envelope.toByteArray()) }
                val code = conn.responseCode
                if (code in 200..299) null else "WebDAV upload failed (HTTP $code)"
            } finally {
                conn.disconnect()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            e.localizedMessage ?: e.toString()
        }
    }

    /** Downloads + decrypts; returns (importedCount, errorOrNull). */
    suspend fun download(context: Context, passphrase: String): Pair<Int, String?> =
        withContext(Dispatchers.IO) {
            try {
                val settings = AppSettings(context).load()
                val conn = (URL(targetUrl(settings)).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    setRequestProperty("Authorization", authHeader(settings, context))
                }
                val envelope = try {
                    if (conn.responseCode != 200) throw IOException("WebDAV HTTP ${conn.responseCode}")
                    // Cap the download at 6 MB (envelopes are a few KB–100s KB);
                    // an unbounded readText() is an OOM vector on a hostile server.
                    val cap = 6 * 1024 * 1024
                    conn.inputStream.use { input ->
                        val buf = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(16 * 1024)
                        var total = 0
                        while (true) {
                            val n = input.read(chunk)
                            if (n < 0) break
                            total += n
                            if (total > cap) throw IOException("WebDAV backup too large")
                            buf.write(chunk, 0, n)
                        }
                        buf.toString("UTF-8")
                    }
                } finally {
                    conn.disconnect()
                }
                val plain = EncryptedBackup.decrypt(envelope, passphrase)
                val imported = mergeBackupJson(context, plain)
                imported to null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                0 to (e.localizedMessage ?: e.toString())
            }
        }

    fun backupJson(servers: List<Server>): String {
        val arr = JSONArray()
        servers.forEach { s ->
            arr.put(
                JSONObject().put("id", s.id).put("name", s.name)
                    .put("country", s.country).put("config", s.config)
                    .put("favorite", s.favorite).put("source", s.source)
                    .put("ovDns", s.ovDns).put("ovMtu", s.ovMtu).put("ovPort", s.ovPort)
            )
        }
        return arr.toString(2)
    }

    /** Merges a plain backup JSON array into the store (dedup by config). Returns imported count. */
    fun mergeBackupJson(context: Context, text: String): Int {
        val store = ServerStore(context)
        // Locked load→merge→save so concurrent importers cannot clobber each other.
        return synchronized(ServerStore.mergeLock) {
            val existing = store.load()
            val seen = existing.map { it.config.trim() }.toMutableSet()
            val merged = existing.toMutableList()
            var imported = 0
            val arr = JSONArray(text)
            for (i in 0 until arr.length()) {
                try {
                    val o = arr.getJSONObject(i)
                    val cfg = o.optString("config")
                    if (cfg.isBlank() || cfg.trim() in seen) continue
                    val created = ServerStore.create(
                        o.optString("name", "Server"), o.optString("country", "ZZ"), cfg,
                        o.optBoolean("favorite", false), o.optString("source", "")
                    )
                    merged += created.copy(
                        ovDns = o.optString("ovDns", ""),
                        ovMtu = o.optInt("ovMtu", 0),
                        ovPort = o.optInt("ovPort", 0)
                    )
                    seen += cfg.trim()
                    imported++
                } catch (e: Exception) {
                    AppLog.add("Backup", "skipped malformed backup entry #$i (${e.localizedMessage})")
                }
            }
            if (imported > 0) store.save(merged)
            imported
        }
    }
}
