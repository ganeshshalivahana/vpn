package com.example.myvpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.net.VpnService
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Time-window evaluation for scheduled connect/disconnect (supports overnight windows). */
object ScheduleLogic {

    fun parseMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    /** ISO weekday: Mon=1 .. Sun=7. */
    fun isoDay(cal: Calendar): Int = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        else -> 7
    }

    fun inWindow(now: Calendar, startMin: Int, endMin: Int, daysIso: Set<Int>): Boolean {
        if (daysIso.isEmpty()) return false
        val mins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val today = isoDay(now)
        return if (startMin <= endMin) {
            today in daysIso && mins in startMin until endMin
        } else {
            // Overnight window: evening of a selected day → morning of the next.
            val yesterday = if (today == 1) 7 else today - 1
            (today in daysIso && mins >= startMin) || (yesterday in daysIso && mins < endMin)
        }
    }
}

fun notifyUser(context: Context, id: Int, title: String, text: String) {
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel("myvpn_alerts", "MyVPN alerts", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val n = NotificationCompat.Builder(context, "myvpn_alerts")
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        nm.notify(id, n)
    } catch (e: Exception) {
        AppLog.add("Notify", "failed: ${e.localizedMessage}")
    }
}

private suspend fun connectLastIfPossible(context: Context, reason: String): Boolean =
    withContext(Dispatchers.IO) {
        try {
            if (VpnManager.isRunning(context)) return@withContext true
            if (VpnService.prepare(context) != null) {
                AppLog.add(reason, "VPN consent not granted — cannot connect in background")
                return@withContext false
            }
            val settings = AppSettings(context).load()
            val server = ServerStore(context).load()
                .firstOrNull { it.id == settings.lastServerId }
                ?: ServerStore(context).load().firstOrNull()
                ?: return@withContext false
            VpnManager.connect(context, EffectiveConfig.apply(context, server))
            AppLog.add(reason, "connecting to ${server.name}")
            true
        } catch (e: Exception) {
            AppLog.add(reason, "connect failed: ${e.localizedMessage}")
            false
        }
    }

/** Every 15 minutes: connects inside the schedule window, disconnects outside it. */
class ScheduleWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = AppSettings(applicationContext).load()
        if (!settings.scheduleEnabled) return Result.success()
        val start = ScheduleLogic.parseMinutes(settings.scheduleStart) ?: return Result.success()
        val end = ScheduleLogic.parseMinutes(settings.scheduleEnd) ?: return Result.success()
        val days = settings.scheduleDays.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
        val inside = ScheduleLogic.inWindow(Calendar.getInstance(), start, end, days)
        val running = VpnManager.isRunning(applicationContext)
        if (inside && !running) connectLastIfPossible(applicationContext, "Schedule")
        if (!inside && running) {
            VpnManager.disconnect(applicationContext)
            AppLog.add("Schedule", "outside window — disconnected")
        }
        return Result.success()
    }
}

/** Every 15 minutes: geofence home-radius connect/disconnect using last-known location. */
class GeofenceWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = AppSettings(applicationContext).load()
        if (!settings.geofenceEnabled) return Result.success()
        val homeLat = settings.homeLat.toDoubleOrNull() ?: return Result.success()
        val homeLon = settings.homeLon.toDoubleOrNull() ?: return Result.success()
        val hasLoc = androidx.core.content.ContextCompat.checkSelfPermission(
            applicationContext, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                applicationContext, android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasLoc) {
            AppLog.add("Geofence", "location permission not granted — skipping")
            return Result.success()
        }
        val lm = applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return Result.success()
        val loc: Location? = try {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .mapNotNull { lm.getLastKnownLocation(it) }
                .maxByOrNull { it.time }
        } catch (e: Exception) {
            null
        }
        if (loc == null) {
            AppLog.add("Geofence", "no last-known location (grant location permission)")
            return Result.success()
        }
        val results = FloatArray(1)
        Location.distanceBetween(homeLat, homeLon, loc.latitude, loc.longitude, results)
        val inside = results[0] <= settings.geofenceRadiusM
        val running = VpnManager.isRunning(applicationContext)
        AppLog.add("Geofence", "inside=$inside dist=${results[0].toInt()}m running=$running")
        if (!inside && !running) connectLastIfPossible(applicationContext, "Geofence")
        if (inside && running && settings.geofenceDisconnectHome) {
            VpnManager.disconnect(applicationContext)
        }
        return Result.success()
    }
}

/** Hourly: pings favorites and notifies when one goes down or comes back. */
class FavoriteHealthWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val favorites = ServerStore(applicationContext).load().filter { it.favorite }
        if (favorites.isEmpty()) return Result.success()
        val prevJson = SecurePrefs.get(applicationContext, "fav_health")
        val prev = try {
            val o = JSONObject(prevJson.ifBlank { "{}" })
            val map = mutableMapOf<String, Boolean>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = o.optBoolean(k, true)
            }
            map
        } catch (e: Exception) {
            emptyMap()
        }
        val next = JSONObject()
        for (srv in favorites) {
            val reachable = ServerStore.pingMs(srv.config) != null
            next.put(srv.id, reachable)
            val was = prev[srv.id]
            if (was == true && !reachable) {
                notifyUser(applicationContext, 4201, "Favorite server down", "${srv.name} is not responding to ping.")
                AppLog.add("Health", "${srv.name} down")
            } else if (was == false && reachable) {
                notifyUser(applicationContext, 4202, "Favorite server back", "${srv.name} is reachable again.")
                AppLog.add("Health", "${srv.name} back up")
            }
        }
        SecurePrefs.put(applicationContext, "fav_health", next.toString())
        return Result.success()
    }
}

/** Daily: uploads the encrypted backup to WebDAV and/or the watched Drive folder. */
class AutoBackupWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = AppSettings(applicationContext).load()
        if (!settings.webDavAutoBackup && !settings.driveAutoBackup) return Result.success()
        val pass = SecurePrefs.get(applicationContext, "webdav_backup_passphrase")
        if (pass.isBlank()) {
            AppLog.add("AutoBackup", "no stored backup passphrase — skipping")
            return Result.success()
        }
        var ok = true
        var attempted = false
        if (settings.webDavAutoBackup && settings.webDavUrl.isNotBlank()) {
            attempted = true
            val err = WebDavSync.upload(applicationContext, pass)
            AppLog.add("AutoBackup", if (err == null) "daily WebDAV upload ok" else "daily upload failed: $err")
            if (err != null) ok = false
        }
        if (settings.driveAutoBackup && settings.downloadsTreeUri.isNotBlank()) {
            attempted = true
            val written = writeDriveBackup(applicationContext, settings, pass)
            AppLog.add("AutoBackup", if (written) "daily watched-folder backup ok" else "daily watched-folder backup failed")
            if (!written) ok = false
        }
        return if (!attempted || ok) Result.success() else Result.retry()
    }

    private fun writeDriveBackup(context: Context, settings: AppSettingsData, pass: String): Boolean {
        return try {
            val treeUri = android.net.Uri.parse(settings.downloadsTreeUri)
            val rootId = android.provider.DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri =
                android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId)
            val fileName = "myvpn-auto-backup.enc.json"
            // Remove any previous auto-backup to keep the folder tidy.
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME
                ),
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) == fileName) {
                        val docId = cursor.getString(0)
                        val docUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        android.provider.DocumentsContract.deleteDocument(context.contentResolver, docUri)
                    }
                }
            }
            val newUri = android.provider.DocumentsContract.createDocument(
                context.contentResolver,
                android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId),
                "application/json",
                fileName
            ) ?: return false
            val envelope = EncryptedBackup.encrypt(
                WebDavSync.backupJson(ServerStore(context).load()), pass
            )
            context.contentResolver.openOutputStream(newUri, "wt")?.use { it.write(envelope.toByteArray()) }
                ?: return false
            true
        } catch (e: Exception) {
            AppLog.add("AutoBackup", "drive write failed: ${e.localizedMessage}")
            false
        }
    }
}

/** Every 15 min: rotates to the next-best server after the configured interval. */
class RotateWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = AppSettings(applicationContext).load()
        if (!settings.rotateEnabled) return Result.success()
        if (!VpnManager.isRunning(applicationContext)) return Result.success()
        val lastRotate = SecurePrefs.get(applicationContext, "last_rotate_at").toLongOrNull() ?: 0L
        val intervalMs = settings.rotateMinutes.coerceAtLeast(5) * 60_000L
        if (System.currentTimeMillis() - lastRotate < intervalMs) return Result.success()

        val servers = ServerStore(applicationContext).load()
        if (servers.size < 2) return Result.success()
        val currentId = settings.lastServerId
        val scores = ServerScoreStore.loadAll(applicationContext)
        var best: Server? = null
        var bestScore = Double.MAX_VALUE
        for (s in servers) {
            if (s.id == currentId) continue
            val ms = ServerStore.pingMs(s.config)
            val sc = ServerScoreStore.score(scores[s.id], ms)
            if (sc < bestScore) {
                bestScore = sc
                best = s
            }
        }
        val target = best ?: return Result.success()
        AppLog.add("Rotate", "rotating to ${target.name} (score $bestScore)")
        val store = AppSettings(applicationContext)
        store.save(settings.copy(lastServerId = target.id, lastServerName = target.name))
        SecurePrefs.put(applicationContext, "last_rotate_at", System.currentTimeMillis().toString())
        VpnManager.connect(applicationContext, EffectiveConfig.apply(applicationContext, target))
        return Result.success()
    }
}

/** Daily: refreshes the built-in free WARP server list. */
class FreeServersWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = AppSettings(applicationContext).load()
        if (!settings.freeAutoRefresh) return Result.success()
        return try {
            val added = FreeWireGuardServers.load(applicationContext)
            AppLog.add("FreeServers", "daily refresh -> $added server(s)")
            Result.success()
        } catch (e: Exception) {
            AppLog.add("FreeServers", "daily refresh failed: ${e.localizedMessage}")
            Result.retry()
        }
    }
}

/** Daily (when enabled): runs a full speed test and stores it in speed history. */
class SpeedWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = AppSettings(applicationContext).load()
        if (!settings.speedTestScheduleEnabled) return Result.success()
        val result = SpeedTester.run { }
        SpeedHistory.add(applicationContext, result)
        AppLog.add(
            "SpeedWorker",
            "ping=${result.pingMs} down=${result.downloadMbps} up=${result.uploadMbps}"
        )
        notifyUser(
            applicationContext, 4301, "Daily speed test",
            "Ping ${result.pingMs ?: "?"} ms • ↓ ${result.downloadMbps?.let { String.format(Locale.US, "%.1f Mbps", it) } ?: "?"}"
        )
        return Result.success()
    }
}

object PeriodicJobs {

    fun enqueueAll(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val connectedBatteryOk = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        wm.enqueueUniquePeriodicWork(
            "myvpn-schedule",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ScheduleWorker>(15, TimeUnit.MINUTES)
                .setConstraints(connected).build()
        )
        wm.enqueueUniquePeriodicWork(
            "myvpn-geofence",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<GeofenceWorker>(15, TimeUnit.MINUTES)
                .setConstraints(connectedBatteryOk).build()
        )
        wm.enqueueUniquePeriodicWork(
            "myvpn-fav-health",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<FavoriteHealthWorker>(1, TimeUnit.HOURS)
                .setConstraints(connectedBatteryOk).build()
        )
        wm.enqueueUniquePeriodicWork(
            "myvpn-auto-backup",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(connected).build()
        )
        wm.enqueueUniquePeriodicWork(
            "myvpn-rotate",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RotateWorker>(15, TimeUnit.MINUTES)
                .setConstraints(connected).build()
        )
        wm.enqueueUniquePeriodicWork(
            "myvpn-free-servers",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<FreeServersWorker>(1, TimeUnit.DAYS)
                .setConstraints(connected).build()
        )
        wm.enqueueUniquePeriodicWork(
            "myvpn-speed-test",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SpeedWorker>(1, TimeUnit.DAYS)
                .setConstraints(connectedBatteryOk).build()
        )
    }
}
