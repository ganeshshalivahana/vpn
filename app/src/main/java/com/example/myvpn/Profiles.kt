package com.example.myvpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A named bundle of connection settings + preferred server, applied in one tap. */
data class ConnectionProfile(
    val id: String,
    val name: String,
    val serverId: String = "",
    val dnsOverride: String = "",
    val mtu: Int = 0,
    val endpointPortOverride: Int = 0,
    val splitMode: SplitMode = SplitMode.OFF,
    val splitApps: Set<String> = emptySet(),
    val scheduleEnabled: Boolean = false,
    val scheduleStart: String = "09:00",
    val scheduleEnd: String = "17:00",
    val scheduleDays: String = "1,2,3,4,5",
    /** Wi-Fi SSID this profile auto-applies on ("" = manual only). */
    val ssid: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("serverId", serverId)
        .put("dns", dnsOverride).put("mtu", mtu).put("port", endpointPortOverride)
        .put("splitMode", splitMode.name)
        .put("splitApps", JSONArray(splitApps.toList()))
        .put("scheduleEnabled", scheduleEnabled)
        .put("scheduleStart", scheduleStart)
        .put("scheduleEnd", scheduleEnd)
        .put("scheduleDays", scheduleDays)
        .put("ssid", ssid)

    companion object {
        fun fromJson(o: JSONObject): ConnectionProfile {
            val arr = o.optJSONArray("splitApps") ?: JSONArray()
            val apps = (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.toSet()
            val mode = try {
                SplitMode.valueOf(o.optString("splitMode", SplitMode.OFF.name))
            } catch (e: Exception) {
                SplitMode.OFF
            }
            return ConnectionProfile(
                id = o.optString("id"),
                name = o.optString("name", "Profile"),
                serverId = o.optString("serverId", ""),
                dnsOverride = o.optString("dns", ""),
                mtu = o.optInt("mtu", 0),
                endpointPortOverride = o.optInt("port", 0),
                splitMode = mode,
                splitApps = apps,
                scheduleEnabled = o.optBoolean("scheduleEnabled", false),
                scheduleStart = o.optString("scheduleStart", "09:00"),
                scheduleEnd = o.optString("scheduleEnd", "17:00"),
                scheduleDays = o.optString("scheduleDays", "1,2,3,4,5"),
                ssid = o.optString("ssid", "")
            )
        }
    }
}

object ProfileStore {

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("profiles", Context.MODE_PRIVATE)

    fun load(context: Context): List<ConnectionProfile> {
        val arr = try {
            JSONArray(prefs(context).getString("list", "[]") ?: "[]")
        } catch (e: Exception) {
            return emptyList()
        }
        val out = mutableListOf<ConnectionProfile>()
        for (i in 0 until arr.length()) {
            try {
                out += ConnectionProfile.fromJson(arr.getJSONObject(i))
            } catch (e: Exception) {
                AppLog.add("Profiles", "skipped malformed profile #$i")
            }
        }
        return out
    }

    fun save(context: Context, profiles: List<ConnectionProfile>) {
        val arr = JSONArray()
        profiles.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString("list", arr.toString()).apply()
    }

    fun capture(name: String, settings: AppSettingsData, serverId: String): ConnectionProfile =
        ConnectionProfile(
            id = java.util.UUID.randomUUID().toString(),
            name = name.ifBlank { "Profile" },
            serverId = serverId,
            dnsOverride = settings.dnsOverride,
            mtu = settings.mtu,
            endpointPortOverride = settings.endpointPortOverride,
            splitMode = settings.splitMode,
            splitApps = settings.splitApps,
            scheduleEnabled = settings.scheduleEnabled,
            scheduleStart = settings.scheduleStart,
            scheduleEnd = settings.scheduleEnd,
            scheduleDays = settings.scheduleDays
        )
}
