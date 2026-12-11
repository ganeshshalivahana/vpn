package com.example.myvpn

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/** Small HTTPS helper shared by subscriptions, Mullvad and WebDAV. */
object HttpFetch {

    fun getHttps(urlStr: String, maxBytes: Int = 2_000_000): String {
        val url = urlStr.trim()
        require(url.startsWith("https://", ignoreCase = true)) { "Only https:// URLs are supported" }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MyVPN/2.1")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("HTTP ${conn.responseCode}")
            }
            return conn.inputStream.use { input ->
                val buf = ByteArrayOutputStream()
                val tmp = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(tmp)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) throw IOException("Response too large")
                    buf.write(tmp, 0, n)
                }
                buf.toByteArray().decodeToString()
            }
        } finally {
            conn.disconnect()
        }
    }

    /** Returns (httpCode, body). */
    fun postJson(urlStr: String, json: String, headers: Map<String, String> = emptyMap()): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("User-Agent", "MyVPN/2.1")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(json.toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            return code to body
        } finally {
            conn.disconnect()
        }
    }
}

object SubscriptionParser {

    /** Splits a multi-config response into individual config texts (one per [Interface]). */
    fun splitConfigs(text: String): List<String> {
        val out = mutableListOf<String>()
        var current: StringBuilder? = null
        for (line in text.replace("\r\n", "\n").split("\n")) {
            if (line.trim().equals("[Interface]", ignoreCase = true)) {
                current?.let { out += it.toString().trim() }
                current = StringBuilder()
            }
            current?.appendLine(line)
        }
        current?.let { out += it.toString().trim() }
        return out.filter { it.isNotBlank() }
    }
}

/**
 * Refreshes servers coming from one subscription URL: fetched servers replace
 * previously fetched ones from the same URL (favorites are preserved by config).
 * Manually imported servers are never touched.
 */
object SubscriptionRefresher {

    suspend fun refresh(context: Context, urlStr: String): Int = withContext(Dispatchers.IO) {
        val url = urlStr.trim()
        val text = HttpFetch.getHttps(url)
        val store = ServerStore(context)
        val existing = store.load()
        val label = URL(url).path.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Subscription" }

        val candidates = mutableListOf<Server>()
        val trimmed = text.trim()
        if (trimmed.startsWith("[")) {
            // Backup-style JSON array.
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                candidates += ServerStore.create(
                    o.optString("name", label), o.optString("country", "ZZ"),
                    o.getString("config"), o.optBoolean("favorite", false), source = url
                )
            }
        } else {
            val parts = SubscriptionParser.splitConfigs(text)
            if (parts.isEmpty()) throw IOException("No WireGuard configs found at this URL")
            parts.forEachIndexed { idx, cfg ->
                val name = if (parts.size == 1) label else "$label ${idx + 1}"
                candidates += ServerStore.create(name, Countries.fromFileName(name), cfg, source = url)
            }
        }

        val favByConfig = existing.filter { it.source == url && it.favorite }
            .associate { it.config.trim() to true }
        val kept = existing.filter { it.source != url }.toMutableList()
        val seenConfigs = kept.map { it.config.trim() }.toMutableSet()
        val takenNames = kept.map { it.name }.toMutableSet()
        var added = 0
        for (c in candidates) {
            if (c.config.trim() in seenConfigs) continue
            var name = c.name
            var i = 2
            while (name in takenNames) {
                name = "${c.name} ($i)"
                i++
            }
            takenNames += name
            seenConfigs += c.config.trim()
            kept += c.copy(name = name, favorite = c.favorite || favByConfig[c.config.trim()] == true)
            added++
        }
        store.save(kept)
        val settingsStore = AppSettings(context.applicationContext)
        settingsStore.save(settingsStore.load().copy(lastSubscriptionRefresh = System.currentTimeMillis()))
        AppLog.add("Subscription", "Refreshed $url -> $added server(s)")
        added
    }

    fun enqueuePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SubscriptionWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork("myvpn-subscriptions", ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class SubscriptionWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = AppSettings(applicationContext).load()
        val urls = settings.subscriptions.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (urls.isEmpty()) return Result.success()
        var ok = true
        for (url in urls) {
            try {
                SubscriptionRefresher.refresh(applicationContext, url)
            } catch (e: Exception) {
                ok = false
                AppLog.add("Subscription", "worker refresh failed for $url: ${e.localizedMessage}")
            }
        }
        return if (ok) Result.success() else Result.retry()
    }
}
