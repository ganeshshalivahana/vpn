package com.example.myvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MyVpnUnitTest {

    private val sampleConfig = """
        [Interface]
        PrivateKey = AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=
        Address = 10.0.0.2/32
        DNS = 9.9.9.9

        [Peer]
        PublicKey = ICEiIyQlJicoKSorLC0uLzAxMjM0NTY3ODk6Ozw9Pj8=
        PresharedKey = BwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwc=
        AllowedIPs = 0.0.0.0/0, ::/0
        Endpoint = nl-free.example.com:51820
        PersistentKeepalive = 25
    """.trimIndent()

    // ---------- Countries ----------

    @Test
    fun countryFromFileName() {
        assertEquals("US", Countries.fromFileName("us-nyc-01.conf"))
        assertEquals("DE", Countries.fromFileName("de_berlin.conf"))
        assertEquals("NL", Countries.fromFileName("NL-FREE#12.conf"))
        assertEquals("JP", Countries.fromFileName("jp.tokyo.conf"))
        assertEquals("ZZ", Countries.fromFileName("myserver.conf"))
        assertEquals("ZZ", Countries.fromFileName("a.conf"))
    }

    @Test
    fun countryNameAndFlag() {
        assertEquals("United States", Countries.name("US"))
        assertEquals("Other", Countries.name("ZZ"))
        assertEquals("🌐", Countries.flag("ZZ"))
        assertEquals(2, Countries.flag("US").lengthPad())
    }

    private fun String.lengthPad(): Int {
        // Flag emoji are surrogate pairs: 2 regional indicators = 4 chars, 2 code points.
        return codePointCount(0, length)
    }

    // ---------- ServerStore.create / endpoint ----------

    @Test
    fun createValidatesAndTrims() {
        val s = ServerStore.create("NL Free", "nl", "  $sampleConfig\n")
        assertEquals("NL", s.country)
        assertEquals(sampleConfig, s.config)
        assertFalse(s.favorite)
        assertEquals("NL", ServerStore.create("x", "NL", sampleConfig, favorite = true).country)
        assertTrue(ServerStore.create("x", "NL", sampleConfig, favorite = true).favorite)
    }

    @Test
    fun createRejectsInvalidConfig() {
        try {
            ServerStore.create("bad", "ZZ", "this is not a wireguard config")
            fail("expected validation failure")
        } catch (e: Exception) {
            // expected
        }
    }

    @Test
    fun endpointParsing() {
        assertEquals("nl-free.example.com:51820", ServerStore.endpointOf(sampleConfig))
        assertEquals("nl-free.example.com" to 51820, ServerStore.endpointHostPort(sampleConfig))
        assertNull(ServerStore.endpointOf("garbage"))
        val noEndpoint = sampleConfig.replace("Endpoint = nl-free.example.com:51820\n", "")
        assertNull(ServerStore.endpointOf(noEndpoint))
    }

    // ---------- ConfigEditor ----------

    @Test
    fun overridesReplaceDnsAndMtu() {
        val out = ConfigEditor.applyOverrides(sampleConfig, dnsOverride = "1.1.1.1, 1.0.0.1", mtu = 1280)
        assertTrue(out.contains("DNS = 1.1.1.1, 1.0.0.1"))
        assertFalse(out.contains("9.9.9.9"))
        assertTrue(out.contains("MTU = 1280"))
        // Still a valid config for the real parser.
        ServerStore.validate(out)
        assertEquals("nl-free.example.com:51820", ServerStore.endpointOf(out))
    }

    @Test
    fun overridesLeaveConfigUntouchedWhenBlank() {
        val out = ConfigEditor.applyOverrides(sampleConfig)
        assertEquals(sampleConfig + "\n", out)
        assertTrue(out.contains("DNS = 9.9.9.9"))
    }

    @Test
    fun splitTunnelingIncludeUsesIncludedApplicationsKey() {
        val out = ConfigEditor.applyOverrides(
            sampleConfig, splitMode = SplitMode.INCLUDE, splitApps = setOf("com.example.b", "com.example.a")
        )
        assertTrue(out.contains("IncludedApplications = com.example.a, com.example.b"))
        assertFalse(out.contains("ExcludedApplications"))
        ServerStore.validate(out)
    }

    @Test
    fun splitTunnelingExcludeAndReplacesPreviousSplitLines() {
        val withInclude = ConfigEditor.applyOverrides(
            sampleConfig, splitMode = SplitMode.INCLUDE, splitApps = setOf("com.example.a")
        )
        val out = ConfigEditor.applyOverrides(
            withInclude, splitMode = SplitMode.EXCLUDE, splitApps = setOf("com.example.c")
        )
        assertTrue(out.contains("ExcludedApplications = com.example.c"))
        assertFalse(out.contains("IncludedApplications"))
        ServerStore.validate(out)
    }

    @Test
    fun splitTunnelingOffDoesNotTouchAppsLines() {
        val withInclude = ConfigEditor.applyOverrides(
            sampleConfig, splitMode = SplitMode.INCLUDE, splitApps = setOf("com.example.a")
        )
        val out = ConfigEditor.applyOverrides(withInclude, splitMode = SplitMode.OFF, splitApps = setOf("com.example.b"))
        assertTrue(out.contains("IncludedApplications = com.example.a"))
    }

    @Test
    fun endpointPortOverrideRewritesPeerPort() {
        val out = ConfigEditor.applyOverrides(sampleConfig, endpointPortOverride = 443)
        assertTrue(out.contains("Endpoint = nl-free.example.com:443"))
        assertEquals("nl-free.example.com" to 443, ServerStore.endpointHostPort(out))
        ServerStore.validate(out)
        // 0 leaves it alone.
        val untouched = ConfigEditor.applyOverrides(sampleConfig, endpointPortOverride = 0)
        assertEquals("nl-free.example.com:51820", ServerStore.endpointOf(untouched))
    }

    @Test
    fun cityOfDerivesCityLabel() {
        assertEquals("NYC", Countries.cityOf("us-nyc-01", "US"))
        assertEquals("Berlin", Countries.cityOf("de_berlin.conf", "DE"))
        assertEquals("Frankfurt", Countries.cityOf("DE Frankfurt WG 03", "DE"))
        assertEquals("Home Server", Countries.cityOf("Home Server", "US"))
        assertEquals("US", Countries.cityOf("us", "US"))
        assertEquals("Other", Countries.cityOf("", "ZZ"))
    }

    @Test
    fun subscriptionSplitConfigs() {
        val two = sampleConfig + "\n\n" + sampleConfig.replace("10.0.0.2/32", "10.0.0.3/32")
        val parts = SubscriptionParser.splitConfigs(two)
        assertEquals(2, parts.size)
        assertTrue(parts[0].contains("10.0.0.2/32"))
        assertTrue(parts[1].contains("10.0.0.3/32"))
        assertEquals(1, SubscriptionParser.splitConfigs(sampleConfig).size)
        assertEquals(0, SubscriptionParser.splitConfigs("no configs here").size)
        // Every part still parses.
        parts.forEach { ServerStore.validate(it) }
    }

    @Test
    fun encryptedBackupRoundTrip() {
        val plain = "[{\"name\":\"x\"}]"
        val env = EncryptedBackup.encrypt(plain, "correct horse battery")
        assertFalse(env.contains("correct horse"))
        assertEquals(plain, EncryptedBackup.decrypt(env, "correct horse battery"))
        try {
            EncryptedBackup.decrypt(env, "wrong passphrase")
            fail("expected decryption failure")
        } catch (e: Exception) {
            // expected
        }
    }

    @Test
    fun scheduleWindowLogic() {
        assertEquals(9 * 60, ScheduleLogic.parseMinutes("09:00"))
        assertNull(ScheduleLogic.parseMinutes("9am"))
        assertNull(ScheduleLogic.parseMinutes("25:00"))
        fun cal(day: Int, hour: Int, min: Int) = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, day, hour, min, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        // 2026-12-14 is a Monday, 15 Tue, 16 Wed.
        val monFri = setOf(1, 2, 3, 4, 5)
        assertTrue(ScheduleLogic.inWindow(cal(14, 10, 0), 9 * 60, 17 * 60, monFri))
        assertFalse(ScheduleLogic.inWindow(cal(14, 18, 0), 9 * 60, 17 * 60, monFri))
        assertFalse(ScheduleLogic.inWindow(cal(19, 10, 0), 9 * 60, 17 * 60, monFri)) // Saturday
        // Overnight window Mon 22:00 -> Tue 06:00.
        assertTrue(ScheduleLogic.inWindow(cal(14, 23, 0), 22 * 60, 6 * 60, setOf(1)))
        assertTrue(ScheduleLogic.inWindow(cal(15, 5, 0), 22 * 60, 6 * 60, setOf(1)))
        assertFalse(ScheduleLogic.inWindow(cal(16, 5, 0), 22 * 60, 6 * 60, setOf(1)))
    }

    @Test
    fun haversineDistance() {
        val d = haversineKm(28.61, 77.20, 17.38, 78.48) // Delhi -> Hyderabad
        assertTrue("expected ~1250km, got $d", d in 1200.0..1320.0)
        assertEquals(0.0, haversineKm(10.0, 20.0, 10.0, 20.0), 0.001)
    }

    @Test
    fun serverScoreRanking() {
        val good = ServerScoreStore.Stats(success = 10, failure = 0, pingSum = 500, pingCount = 10)
        val bad = ServerScoreStore.Stats(success = 0, failure = 10, pingSum = 500, pingCount = 10)
        assertTrue(ServerScoreStore.score(good, 50) < ServerScoreStore.score(bad, 50))
        assertTrue(ServerScoreStore.score(null, null) > 0)
        // Fresh ping beats rolling average when provided.
        assertTrue(ServerScoreStore.score(good, 20) < ServerScoreStore.score(good, 200))
    }

    @Test
    fun updateVersionComparison() {
        assertTrue(UpdateChecker.isNewer("2.3.0", "2.2.9"))
        assertTrue(UpdateChecker.isNewer("3", "2.9.9"))
        assertFalse(UpdateChecker.isNewer("2.2.0", "2.2.0"))
        assertFalse(UpdateChecker.isNewer("2.1.9", "2.2.0"))
    }

    @Test
    fun freeServerUriParsing() {
        // Use the known-good sample keys, URL-encoded like real endpoints.
        val encPriv = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8%3D"
        val encPub = "ICEiIyQlJicoKSorLC0uLzAxMjM0NTY3ODk6Ozw9Pj8%3D"
        val plain = "wireguard://$encPriv@162.159.192.8:4500?address=172.16.0.2%2F32&publickey=$encPub&mtu=1280#%F0%9F%87%BA%F0%9F%87%B8%20US"
        val junk = "wireguard://$encPriv@162.159.192.9:4500?address=172.16.0.2%2F32&publickey=$encPub&wnoise=random#US"
        val dup = plain
        val entries = FreeWireGuardServers.parseEntries(listOf(plain, junk, dup, "not a uri").joinToString("\n"))
        assertEquals(1, entries.size)
        assertEquals("US", entries[0].country)
        assertTrue(entries[0].name.contains("162.159.192.8:4500"))
        assertTrue(entries[0].config.contains("PrivateKey = AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8="))
        assertTrue(entries[0].config.contains("Endpoint = 162.159.192.8:4500"))
        assertTrue(entries[0].config.contains("MTU = 1280"))
        ServerStore.validate(entries[0].config)
    }

    @Test
    fun freeServerNaming() {
        assertEquals(
            "Francisco · US · WARP",
            FreeWireGuardServers.freeName("US", "Francisco", "188.114.97.6:7281")
        )
        assertEquals(
            "WARP · DE · 188.114.97.6:7281",
            FreeWireGuardServers.freeName("DE", "", "188.114.97.6:7281")
        )
        assertEquals(
            "New York · US · WARP",
            FreeWireGuardServers.freeName("US", "  New   York ", "162.159.192.8:4500")
        )
    }

    @Test
    fun stripIpv6RemovesV6AllowedIp() {
        val out = ConfigEditor.applyOverrides(sampleConfig, stripIpv6 = true)
        assertFalse(out.contains("::/0"))
        assertTrue(out.contains("AllowedIPs = 0.0.0.0/0"))
        ServerStore.validate(out)
        val untouched = ConfigEditor.applyOverrides(sampleConfig, stripIpv6 = false)
        assertTrue(untouched.contains("::/0"))
    }

    @Test
    fun stripIpv4RemovesV4AllowedIp() {
        val out = ConfigEditor.applyOverrides(sampleConfig, stripIpv4 = true)
        assertFalse(out.contains("0.0.0.0/0"))
        assertTrue(out.contains("AllowedIPs = ::/0"))
        ServerStore.validate(out)
    }

    @Test
    fun configAuditGrades() {
        val good = ServerStore.create("good", "NL", sampleConfig)
        val goodAudit = ConfigAudit.audit(good, listOf(good))
        // Sample has DNS + MTU-less + keepalive + full routes: only MTU/port notes.
        assertTrue("expected A/B grade, got ${goodAudit.grade} (${goodAudit.score})", goodAudit.grade in listOf("A", "B"))

        val bare = """
            [Interface]
            PrivateKey = AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=
            Address = 10.0.0.2/32

            [Peer]
            PublicKey = ICEiIyQlJicoKSorLC0uLzAxMjM0NTY3ODk6Ozw9Pj8=
            AllowedIPs = 10.0.0.0/24
        """.trimIndent()
        val bad = ServerStore.create("bad", "ZZ", bare)
        val badAudit = ConfigAudit.audit(bad, listOf(bad, good))
        assertTrue("expected D/F grade, got ${badAudit.grade} (${badAudit.score})", badAudit.grade in listOf("D", "F"))
        assertTrue(badAudit.issues.any { it.contains("IPv6") })
        assertTrue(badAudit.issues.any { it.contains("DNS") })
    }

    @Test
    fun overridesStayInsideInterfaceSection() {
        val out = ConfigEditor.applyOverrides(sampleConfig, dnsOverride = "8.8.8.8", mtu = 1400)
        val peerIdx = out.indexOf("[Peer]")
        val dnsIdx = out.indexOf("DNS = 8.8.8.8")
        val mtuIdx = out.indexOf("MTU = 1400")
        assertTrue(dnsIdx in 0 until peerIdx)
        assertTrue(mtuIdx in 0 until peerIdx)
        // Peer keys untouched.
        assertTrue(out.contains("Endpoint = nl-free.example.com:51820"))
        assertTrue(out.contains("PersistentKeepalive = 25"))
    }
}
