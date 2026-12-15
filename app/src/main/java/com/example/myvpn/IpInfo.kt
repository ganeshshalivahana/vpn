package com.example.myvpn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class IpInfo(
    val ip: String,
    val city: String = "",
    val region: String = "",
    val country: String = "",
    val countryCode: String = "",
    val org: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0
) {
    val locationText: String
        get() = listOf(city, region, country).filter { it.isNotBlank() }.joinToString(", ")
    val hasGeo: Boolean get() = lat != 0.0 || lon != 0.0
}

data class GeoPoint(val lat: Double, val lon: Double, val label: String = "")

/** Great-circle distance in km (used for Nearby sorting + geofence radius checks). */
fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
        kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
        kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
    return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
}

/** Fetches the device's current public IP + geo info (works before and after connecting). */
object IpInfoFetcher {

    suspend fun fetch(): IpInfo? = withContext(Dispatchers.IO) {
        fetchFrom("https://ipapi.co/json/")?.let { return@withContext it }
        fetchFromIpWho()
    }

    private fun fetchFrom(url: String): IpInfo? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "MyVPN/2.1")
            // Never reuse a pooled socket: a connection opened before the VPN
            // came up is bound to the physical network and would report the
            // home IP even while the tunnel is fully working.
            setRequestProperty("Connection", "close")
        }
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(text)
            val ip = o.optString("ip")
            if (ip.isBlank() || o.optBoolean("error", false)) null else IpInfo(
                ip = ip,
                city = o.optString("city"),
                region = o.optString("region"),
                country = o.optString("country_name"),
                countryCode = o.optString("country_code"),
                org = o.optString("org"),
                lat = o.optDouble("latitude", 0.0),
                lon = o.optDouble("longitude", 0.0)
            )
        } finally {
            conn.disconnect()
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun fetchFromIpWho(url: String = "https://ipwho.is/"): IpInfo? = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("User-Agent", "MyVPN/2.1")
            setRequestProperty("Connection", "close")
        }
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val o = JSONObject(text)
            val ip = o.optString("ip")
            if (ip.isBlank() || !o.optBoolean("success", true)) null else IpInfo(
                ip = ip,
                city = o.optString("city"),
                region = o.optString("region"),
                country = o.optString("country"),
                countryCode = o.optString("country_code"),
                org = o.optJSONObject("connection")?.optString("org") ?: "",
                lat = o.optDouble("latitude", 0.0),
                lon = o.optDouble("longitude", 0.0)
            )
        } finally {
            conn.disconnect()
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** Public IPv6 address via an IPv6-only echo service, or null if IPv6 is unreachable. */
    suspend fun fetchIpv6(): String? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL("https://ipv6.icanhazip.com").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Connection", "close")
            }
            try {
                if (conn.responseCode != 200) return@withContext null
                conn.inputStream.bufferedReader().use { it.readText() }.trim().ifBlank { null }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Full info for a specific IP (used to country-tag built-in free servers). */
    suspend fun fetchInfoForIp(ip: String): IpInfo? = withContext(Dispatchers.IO) {
        fetchFrom("https://ipapi.co/$ip/json/") ?: fetchFromIpWho("https://ipwho.is/$ip")
    }

    /** Geolocation for a specific IP (used for server endpoint locations). */
    suspend fun fetchGeoForIp(ip: String): GeoPoint? = withContext(Dispatchers.IO) {
        try {
            val info = fetchFrom("https://ipapi.co/$ip/json/")
            if (info != null && info.hasGeo) GeoPoint(info.lat, info.lon, info.locationText) else null
        } catch (e: Exception) {
            null
        }
    }
}

/** Resolves a server config's endpoint host to an IP and geolocates it. */
object ServerGeo {
    suspend fun forConfig(configText: String): GeoPoint? = withContext(Dispatchers.IO) {
        try {
            val (host, _) = ServerStore.endpointHostPort(configText) ?: return@withContext null
            val bare = host.trim('[', ']')
            val ip = try {
                java.net.InetAddress.getByName(bare).hostAddress ?: return@withContext null
            } catch (e: Exception) {
                return@withContext null
            }
            IpInfoFetcher.fetchGeoForIp(ip)
        } catch (e: Exception) {
            null
        }
    }
}
