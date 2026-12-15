package com.example.myvpn

import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** In-memory diagnostic log (session-scoped), viewable/shareable from Tools. Never logs keys/configs. */
object AppLog {

    data class Entry(val time: Long, val tag: String, val message: String)

    private const val MAX = 300
    private val entries = ArrayDeque<Entry>()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    @Synchronized
    fun add(tag: String, message: String) {
        entries.addLast(Entry(System.currentTimeMillis(), tag, message))
        while (entries.size > MAX) entries.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<Entry> = entries.toList()

    @Synchronized
    fun clear() = entries.clear()

    /**
     * Redacts secrets that can end up in log messages before export: full
     * URLs (subscription URLs often carry bearer tokens in path/query) are
     * reduced to scheme+host, labelled coordinates are masked, and
     * token/password-looking values are blanked. Internal snapshot() keeps
     * full detail for on-device viewing.
     */
    internal fun redact(message: String): String {
        var m = message
        m = Regex("""https?://[^\s"')\]]+""").replace(m) { match ->
            val raw = match.value
            val host = raw.substringAfter("://").substringBefore("/").substringBefore("?").substringBefore("#")
            raw.substringBefore("://") + "://" + host + "/…"
        }
        m = Regex("""(?i)(token|password|passphrase|passwd|secret|api[_-]?key|auth)=[^\s&]+""")
            .replace(m) { it.groupValues[1] + "=•••" }
        m = Regex("""(?i)\b(lat|lon|latitude|longitude)\s*[=:]\s*-?\d{1,3}(\.\d+)?""")
            .replace(m) { it.groupValues[1] + "=•••" }
        return m
    }

    @Synchronized
    fun exportText(): String {
        val sb = StringBuilder()
        sb.appendLine("MyVPN diagnostics")
        sb.appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        sb.appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        sb.appendLine("Exported: ${dateFmt.format(Date())}")
        sb.appendLine("-----")
        for (e in entries) {
            sb.appendLine("${timeFmt.format(Date(e.time))} [${e.tag}] ${redact(e.message)}")
        }
        return sb.toString()
    }
}
