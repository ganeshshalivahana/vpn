package com.example.myvpn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class SpeedResult(
    val pingMs: Long? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val error: String? = null
)

/**
 * Lightweight speed test against Cloudflare's public endpoints:
 * ping via cdn-cgi/trace, download 10 MB, upload 5 MB.
 */
/** Persisted speed-test history (last 30 runs) for the Tools chart. */
object SpeedHistory {

    fun load(context: android.content.Context): List<SpeedResult> {
        val arr = try {
            org.json.JSONArray(
                context.applicationContext.getSharedPreferences("speed_history", android.content.Context.MODE_PRIVATE)
                    .getString("history", "[]") ?: "[]"
            )
        } catch (e: Exception) {
            return emptyList()
        }
        val out = mutableListOf<SpeedResult>()
        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                out += SpeedResult(
                    pingMs = if (o.has("ping") && !o.isNull("ping")) o.optLong("ping") else null,
                    downloadMbps = if (o.has("down") && !o.isNull("down")) o.optDouble("down") else null,
                    uploadMbps = if (o.has("up") && !o.isNull("up")) o.optDouble("up") else null
                )
            } catch (e: Exception) {
                // Skip one malformed history entry instead of dropping all.
            }
        }
        return out
    }

    fun clear(context: android.content.Context) {
        context.applicationContext
            .getSharedPreferences("speed_history", android.content.Context.MODE_PRIVATE)
            .edit().clear().apply()
    }

    fun add(context: android.content.Context, result: SpeedResult): List<SpeedResult> {
        val merged = (listOf(result) + load(context)).take(30)
        val arr = org.json.JSONArray()
        merged.forEach { r ->
            val o = org.json.JSONObject()
            if (r.pingMs != null) o.put("ping", r.pingMs)
            if (r.downloadMbps != null) o.put("down", r.downloadMbps)
            if (r.uploadMbps != null) o.put("up", r.uploadMbps)
            arr.put(o)
        }
        context.applicationContext.getSharedPreferences("speed_history", android.content.Context.MODE_PRIVATE)
            .edit().putString("history", arr.toString()).apply()
        return merged
    }
}

object SpeedTester {

    suspend fun measureDownloadOnly(): Double? = try {
        withContext(Dispatchers.IO) { measureDownload() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    suspend fun run(onPhase: (String) -> Unit): SpeedResult = withContext(Dispatchers.IO) {
        var ping: Long? = null
        var down: Double? = null
        var up: Double? = null
        try {
            onPhase("Ping…")
            ping = measurePing()
            onPhase("Download…")
            down = measureDownload()
            onPhase("Upload…")
            up = measureUpload()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.add("SpeedTest", "failed: ${e.localizedMessage}")
            return@withContext SpeedResult(ping, down, up, e.localizedMessage ?: e.toString())
        }
        SpeedResult(ping, down, up)
    }

    private fun measurePing(): Long {
        var best = Long.MAX_VALUE
        repeat(3) {
            val t0 = System.nanoTime()
            val conn = (URL("https://www.cloudflare.com/cdn-cgi/trace").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
            }
            try {
                conn.inputStream.use { it.readBytes() }
                val ms = (System.nanoTime() - t0) / 1_000_000
                if (ms < best) best = ms
            } finally {
                conn.disconnect()
            }
        }
        return if (best == Long.MAX_VALUE) throw IllegalStateException("Ping failed") else best
    }

    private suspend fun measureDownload(): Double {
        val bytes = 10_000_000
        val conn = (URL("https://speed.cloudflare.com/__down?bytes=$bytes").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
        }
        try {
            if (conn.responseCode != 200) throw IllegalStateException("Download HTTP ${conn.responseCode}")
            val t0 = System.nanoTime()
            var total = 0L
            val buf = ByteArray(64 * 1024)
            conn.inputStream.use { input ->
                while (true) {
                    coroutineContext.ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                }
            }
            val secs = (System.nanoTime() - t0) / 1e9
            if (secs <= 0 || total == 0L) throw IllegalStateException("Download empty")
            return total * 8.0 / secs / 1_000_000.0
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun measureUpload(): Double {
        val bytes = 5_000_000
        val payload = ByteArray(bytes) { 0x55 }
        val conn = (URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/octet-stream")
            setFixedLengthStreamingMode(bytes)
        }
        try {
            val t0 = System.nanoTime()
            conn.outputStream.use { out ->
                out.write(payload)
                out.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("Upload HTTP $code")
            val secs = (System.nanoTime() - t0) / 1e9
            if (secs <= 0) throw IllegalStateException("Upload failed")
            return bytes * 8.0 / secs / 1_000_000.0
        } finally {
            conn.disconnect()
        }
    }
}
