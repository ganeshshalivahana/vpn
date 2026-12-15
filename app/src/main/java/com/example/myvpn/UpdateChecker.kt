package com.example.myvpn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val version: String,
    val url: String,
    val body: String
)

/** Checks GitHub Releases for a newer build (for sideloaded installs). */
object UpdateChecker {

    suspend fun fetchLatest(repo: String): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val r = repo.trim()
            if (!r.contains("/")) return@withContext null
            val conn = (URL("https://api.github.com/repos/$r/releases/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", "MyVPN/2.1")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            try {
                if (conn.responseCode != 200) return@withContext null
                val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val tag = o.optString("tag_name").trimStart('v', 'V')
                if (tag.isBlank()) return@withContext null
                UpdateInfo(
                    version = tag,
                    url = o.optString("html_url"),
                    body = o.optString("body")
                )
            } finally {
                conn.disconnect()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.add("Update", "check failed: ${e.localizedMessage}")
            null
        }
    }

    /** Numeric dotted-version comparison: true when [candidate] > [current]. */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.split(".").map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return false
    }
}
