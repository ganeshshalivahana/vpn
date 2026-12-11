package com.example.myvpn

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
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

    /** Writes the diagnostics log to cache and returns a shareable content Uri. */
    fun exportToFile(context: Context): Uri? = try {
        val dir = File(context.cacheDir, "logs").apply { mkdirs() }
        val file = File(dir, "myvpn-diagnostics.txt")
        file.writeText(exportText())
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    } catch (e: Exception) {
        null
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
            sb.appendLine("${timeFmt.format(Date(e.time))} [${e.tag}] ${e.message}")
        }
        return sb.toString()
    }
}
