package com.example.myvpn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class MullvadRelay(
    val hostname: String,
    val countryCode: String,
    val countryName: String,
    val cityName: String,
    val ipv4: String,
    val ipv6: String,
    val publicKey: String,
    val active: Boolean = true,
    val owned: Boolean = false,
    val weight: Int = 100,
    val daita: Boolean = false,
    val multihopPort: Int = 0
)

data class MullvadCatalog(
    val relays: List<MullvadRelay>,
    val portRanges: List<IntRange> = emptyList(),
    val ipv4Gateway: String = "10.64.0.1",
    val ipv6Gateway: String = "fc00:bbbb:bbbb:bb01::1"
) {
    /** Representative starter ports from the official ranges (plus safe defaults). */
    fun starterPorts(): List<Int> {
        val ports = mutableSetOf(51820)
        portRanges.forEach { r ->
            ports += r.first
            if (51820 in r) ports += 51820
        }
        return ports.sorted()
    }

    fun portAllowed(port: Int): Boolean =
        portRanges.isEmpty() || portRanges.any { port in it }
}

/**
 * Mullvad provider import using their public APIs:
 *  1. POST https://api.mullvad.net/auth/v1/token  {account_number} -> access_token
 *  2. POST https://api.mullvad.net/accounts/v1/devices (Bearer) {pubkey, hijack_dns}
 *  3. GET  https://api.mullvad.net/public/relays/wireguard/v2/ -> relays with
 *     active/owned/weight + official port ranges; merged with v1 multihop ports
 *     and DAITA flags from the www relay list.
 */
object Mullvad {

    suspend fun fetchCatalog(): MullvadCatalog = withContext(Dispatchers.IO) {
        try {
            fetchCatalogV2()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.add("Mullvad", "v2 relays failed (${e.localizedMessage}), falling back to v1")
            MullvadCatalog(relays = fetchRelaysV1())
        }
    }

    private fun fetchCatalogV2(): MullvadCatalog {
        val text = HttpFetch.getHttps("https://api.mullvad.net/public/relays/wireguard/v2/")
        val root = JSONObject(text)
        val locations = root.optJSONObject("locations") ?: JSONObject()
        val wg = root.getJSONObject("wireguard")
        val portRanges = mutableListOf<IntRange>()
        val rangesArr = wg.optJSONArray("port_ranges")
        if (rangesArr != null) {
            for (i in 0 until rangesArr.length()) {
                val pair = rangesArr.optJSONArray(i) ?: continue
                if (pair.length() >= 2) portRanges += pair.optInt(0)..pair.optInt(1)
            }
        }
        val multihopByHost = fetchMultihopPorts()
        val daitaByHost = fetchDaitaHosts()

        val relays = mutableListOf<MullvadRelay>()
        val arr = wg.optJSONArray("relays") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            val pub = r.optString("public_key")
            val ipv4 = r.optString("ipv4_addr_in")
            if (pub.isBlank() || ipv4.isBlank()) continue
            val locCode = r.optString("location")
            val loc = locations.optJSONObject(locCode)
            val cc = locCode.substringBefore("-").uppercase()
            val hostname = r.optString("hostname")
            relays += MullvadRelay(
                hostname = hostname,
                countryCode = cc,
                countryName = loc?.optString("country") ?: cc,
                cityName = loc?.optString("city") ?: locCode,
                ipv4 = ipv4,
                ipv6 = r.optString("ipv6_addr_in"),
                publicKey = pub,
                active = r.optBoolean("active", true),
                owned = r.optBoolean("owned", false),
                weight = r.optInt("weight", 100),
                daita = daitaByHost[hostname] == true,
                multihopPort = multihopByHost[hostname] ?: 0
            )
        }
        return MullvadCatalog(
            relays = relays.sortedWith(compareBy({ it.countryName }, { it.cityName }, { it.hostname })),
            portRanges = portRanges,
            ipv4Gateway = wg.optString("ipv4_gateway", "10.64.0.1"),
            ipv6Gateway = wg.optString("ipv6_gateway", "fc00:bbbb:bbbb:bb01::1")
        )
    }

    private fun fetchRelaysV1(): List<MullvadRelay> {
        val text = HttpFetch.getHttps("https://api.mullvad.net/public/relays/wireguard/v1/")
        val root = JSONObject(text)
        val countries = root.getJSONArray("countries")
        val out = mutableListOf<MullvadRelay>()
        for (ci in 0 until countries.length()) {
            val country = countries.getJSONObject(ci)
            val cc = country.optString("code").uppercase()
            val cname = country.optString("name")
            val cities = country.optJSONArray("cities") ?: continue
            for (ti in 0 until cities.length()) {
                val city = cities.getJSONObject(ti)
                val relays = city.optJSONArray("relays") ?: continue
                for (ri in 0 until relays.length()) {
                    val r = relays.getJSONObject(ri)
                    val pub = r.optString("public_key")
                    val ipv4 = r.optString("ipv4_addr_in")
                    if (pub.isBlank() || ipv4.isBlank()) continue
                    out += MullvadRelay(
                        hostname = r.optString("hostname"),
                        countryCode = cc,
                        countryName = cname,
                        cityName = city.optString("name"),
                        ipv4 = ipv4,
                        ipv6 = r.optString("ipv6_addr_in"),
                        publicKey = pub,
                        multihopPort = r.optInt("multihop_port", 0)
                    )
                }
            }
        }
        return out.sortedWith(compareBy({ it.countryName }, { it.cityName }, { it.hostname }))
    }

    private fun fetchMultihopPorts(): Map<String, Int> = try {
        val text = HttpFetch.getHttps("https://api.mullvad.net/public/relays/wireguard/v1/")
        val root = JSONObject(text)
        val map = mutableMapOf<String, Int>()
        val countries = root.optJSONArray("countries") ?: JSONArray()
        for (ci in 0 until countries.length()) {
            val cities = countries.getJSONObject(ci).optJSONArray("cities") ?: continue
            for (ti in 0 until cities.length()) {
                val relays = cities.getJSONObject(ti).optJSONArray("relays") ?: continue
                for (ri in 0 until relays.length()) {
                    val r = relays.getJSONObject(ri)
                    val port = r.optInt("multihop_port", 0)
                    if (port > 0) map[r.optString("hostname")] = port
                }
            }
        }
        map
    } catch (e: Exception) {
        emptyMap()
    }

    private fun fetchDaitaHosts(): Map<String, Boolean> = try {
        val text = HttpFetch.getHttps("https://api.mullvad.net/www/relays/all", 4_000_000)
        val arr = JSONArray(text)
        val map = mutableMapOf<String, Boolean>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val type = o.optString("type", "wireguard")
            if (type == "wireguard") map[o.optString("hostname")] = o.optBoolean("daita", false)
        }
        map
    } catch (e: Exception) {
        emptyMap()
    }

    /** Registers [publicKeyB64] on the account; returns (ipv4Cidr, ipv6Cidr). */
    suspend fun registerDevice(accountNumber: String, publicKeyB64: String): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val tokenBody = JSONObject().put("account_number", accountNumber.filter { it.isDigit() }).toString()
            val (tCode, tBody) = HttpFetch.postJson("https://api.mullvad.net/auth/v1/token", tokenBody)
            if (tCode !in 200..299) throw IllegalStateException("Mullvad auth failed (HTTP $tCode): $tBody")
            val accessToken = JSONObject(tBody).getString("access_token")

            val deviceBody = JSONObject()
                .put("pubkey", publicKeyB64)
                .put("hijack_dns", true)
                .toString()
            val (dCode, dBody) = HttpFetch.postJson(
                "https://api.mullvad.net/accounts/v1/devices", deviceBody,
                mapOf("Authorization" to "Bearer $accessToken")
            )
            if (dCode !in 200..299) {
                throw IllegalStateException("Mullvad device creation failed (HTTP $dCode): $dBody")
            }
            val device = JSONObject(dBody)
            device.optString("ipv4_address") to device.optString("ipv6_address")
        }

    fun buildConfig(
        privateKeyB64: String,
        ipv4Cidr: String,
        ipv6Cidr: String,
        relay: MullvadRelay,
        port: Int = 51820,
        dnsGateway: String = "10.64.0.1",
        presharedKeyB64: String = ""
    ): String {
        val addresses = listOf(ipv4Cidr, ipv6Cidr).filter { it.isNotBlank() }.joinToString(", ")
        val pskLine = if (presharedKeyB64.isNotBlank()) "\n            PresharedKey = $presharedKeyB64" else ""
        return """
            [Interface]
            PrivateKey = $privateKeyB64
            Address = $addresses
            DNS = $dnsGateway

            [Peer]
            PublicKey = ${relay.publicKey}$pskLine
            AllowedIPs = 0.0.0.0/0, ::/0
            Endpoint = ${relay.ipv4}:$port
            PersistentKeepalive = 25
        """.trimIndent()
    }

    /**
     * Two-peer multi-hop config: all traffic exits via [exit], but packets to the
     * exit illegitimately addressed at the entry relay are routed through the
     * entry peer first (cryptokey routing on the entry's /32), where Mullvad's
     * multihop port forwards them to the exit relay.
     */
    fun buildMultiHopConfig(
        privateKeyB64: String,
        ipv4Cidr: String,
        ipv6Cidr: String,
        entry: MullvadRelay,
        exit: MullvadRelay,
        entryPort: Int = 51820,
        dnsGateway: String = "10.64.0.1",
        presharedKeyB64: String = ""
    ): String {
        require(entry.multihopPort > 0) { "Entry relay ${entry.hostname} has no multihop port" }
        val addresses = listOf(ipv4Cidr, ipv6Cidr).filter { it.isNotBlank() }.joinToString(", ")
        return """
            [Interface]
            PrivateKey = $privateKeyB64
            Address = $addresses
            DNS = $dnsGateway

            [Peer]
            # Exit relay ${exit.hostname}
            PublicKey = ${exit.publicKey}${if (presharedKeyB64.isNotBlank()) "\n            PresharedKey = $presharedKeyB64" else ""}
            AllowedIPs = 0.0.0.0/0, ::/0
            Endpoint = ${entry.ipv4}:${entry.multihopPort}
            PersistentKeepalive = 25

            [Peer]
            # Entry relay ${entry.hostname}
            PublicKey = ${entry.publicKey}
            AllowedIPs = ${entry.ipv4}/32
            Endpoint = ${entry.ipv4}:$entryPort
            PersistentKeepalive = 25
        """.trimIndent()
    }
}
