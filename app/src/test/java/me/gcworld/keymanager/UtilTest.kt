package me.gcworld.keymanager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class UtilTest {

    @Test
    fun daysLeftRoundsUpAndGoesNegative() {
        val now = 1_700_000_000_000L
        val day = 86_400_000L
        assertEquals(30, Util.daysLeft(now + 30 * day, now))
        assertEquals(1, Util.daysLeft(now + day / 2, now)) // later today = 1
        assertEquals(0, Util.daysLeft(now, now))
        assertEquals(-2, Util.daysLeft(now - 2 * day, now))
    }

    @Test
    fun plusMonthsAddsCalendarMonths() {
        val cal = Calendar.getInstance()
        cal.set(2026, Calendar.JANUARY, 15, 12, 0, 0)
        val out = Calendar.getInstance()
        out.timeInMillis = Util.plusMonths(3, cal.timeInMillis)
        assertEquals(2026, out.get(Calendar.YEAR))
        assertEquals(Calendar.APRIL, out.get(Calendar.MONTH))
        assertEquals(15, out.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun formatBytesGbAndMb() {
        assertEquals("0 GB", Util.formatBytes(0))
        assertEquals("100 GB", Util.formatBytes(100L * 1024 * 1024 * 1024))
        assertEquals("12.3 GB", Util.formatBytes((12.3 * 1024 * 1024 * 1024).toLong()))
        assertEquals("500 MB", Util.formatBytes(500L * 1024 * 1024))
        assertEquals("12.3 GB / 100 GB", Util.usedLimitText((12.3 * 1024 * 1024 * 1024).toLong(), 100L * 1024 * 1024 * 1024))
        assertEquals("12.3 GB / Unlimited", Util.usedLimitText((12.3 * 1024 * 1024 * 1024).toLong(), null))
    }

    @Test
    fun percentAndFraction() {
        assertEquals(50, Util.percentUsed(50, 100))
        assertNull(Util.percentUsed(50, null))
        assertEquals(0.5f, Util.fractionUsed(50, 100), 0.001f)
        assertEquals(1f, Util.fractionUsed(200, 100), 0.001f)
        assertEquals(0f, Util.fractionUsed(50, null), 0.001f)
    }

    @Test
    fun fingerprintNormalizeAndValidate() {
        val fp = "AA:BB:cc:dd " + "11:".repeat(27) + "22"
        val n = Util.normalizeFingerprint(fp)
        assertFalse(n.contains(":"))
        assertEquals(n, n.lowercase())
        assertTrue(Util.isValidFingerprint("ab".repeat(32)))
        assertTrue(Util.isValidFingerprint(("AB:".repeat(31)) + "AB"))
        assertFalse(Util.isValidFingerprint("xyz"))
        assertFalse(Util.isValidFingerprint(""))
    }

    @Test
    fun fingerprintMatchesCertBytes() {
        val cert = "fake-cert-bytes".toByteArray()
        val hex = Util.sha256Hex(cert)
        assertEquals(64, hex.length)
        assertTrue(Util.fingerprintMatches(cert, hex.uppercase()))
        assertTrue(Util.fingerprintMatches(cert, hex.chunked(2).joinToString(":")))
        assertFalse(Util.fingerprintMatches(cert, "00".repeat(32)))
        assertFalse(Util.fingerprintMatches(cert, ""))
    }

    @Test
    fun parseAccessTxtJsonAndBareUrl() {
        val parsed = Util.parseAccessTxt(
            """{"apiUrl":"https://1.2.3.4:1234/secret/","certSha256":"ABCD"}"""
        )
        assertEquals("https://1.2.3.4:1234/secret", parsed?.apiUrl)
        assertEquals("ABCD", parsed?.certSha256)

        val bare = Util.parseAccessTxt(" https://example.com:8443/abc ")
        assertEquals("https://example.com:8443/abc", bare?.apiUrl)
        assertEquals("", bare?.certSha256)

        assertNull(Util.parseAccessTxt(""))
        assertNull(Util.parseAccessTxt("not a url"))
        assertNull(Util.parseAccessTxt("""{"certSha256":"ABCD"}"""))
    }


    @Test
    fun parseKeyActivityNormalAndVariants() {
        val body = """{"server":{},"accessKeys":[
            {"accessKeyId":1,"connection":{"lastTrafficSeen":1700000000.5,
             "peakDeviceCount":{"data":3,"timestamp":1700000000}}},
            {"accessKeyId":"2","connection":{"lastTrafficSeen":1700000000000,
             "peakDeviceCount":1}},
            {"accessKeyId":3},
            {"accessKeyId":4,"connection":null},
            {"connection":{"lastTrafficSeen":1700000000}}
        ]}"""
        val map = Util.parseKeyActivity(body)!!
        assertEquals(4, map.size)
        assertEquals(1700000000500L, map["1"]?.lastSeenMillis)
        assertEquals(3, map["1"]?.peakDevices)
        assertEquals(1700000000000L, map["2"]?.lastSeenMillis) // ms tolerated
        assertEquals(1, map["2"]?.peakDevices)
        assertNull(map["3"]?.lastSeenMillis)
        assertNull(map["4"]?.peakDevices)
    }

    @Test
    fun parseKeyActivityEmptyAndMalformed() {
        assertEquals(0, Util.parseKeyActivity("""{"accessKeys":[]}""")?.size)
        assertNull(Util.parseKeyActivity("not json"))
        assertNull(Util.parseKeyActivity("""{"server":{}}"""))
        assertNull(Util.parseKeyActivity(""))
        assertNull(Util.parseKeyActivity("""{"accessKeys":"nope"}"""))
    }

    @Test
    fun activeWithinFiveMinutes() {
        val now = 1_700_000_000_000L
        assertTrue(Util.isActive(now - 60_000, now))
        assertTrue(Util.isActive(now - 5 * 60_000, now))
        assertFalse(Util.isActive(now - 5 * 60_000 - 1, now))
        assertFalse(Util.isActive(null, now))
    }

    @Test
    fun lastSeenTextBurmese() {
        val now = 1_700_000_000_000L
        assertEquals("မသုံးရသေး", Util.lastSeenText(null, now))
        assertEquals("အခုလေးတင်", Util.lastSeenText(now - 30_000, now))
        assertEquals("၅ မိနစ်အရင်", Util.lastSeenText(now - 5 * 60_000, now))
        assertEquals("၂ နာရီအရင်", Util.lastSeenText(now - 2 * 3_600_000, now))
        assertEquals("၃ ရက်အရင်", Util.lastSeenText(now - 3 * 86_400_000, now))
        assertEquals("Active", Util.statusText(now - 60_000, now))
        assertEquals("Inactive · ၂ နာရီအရင်", Util.statusText(now - 2 * 3_600_000, now))
        assertEquals("Inactive · မသုံးရသေး", Util.statusText(null, now))
    }
}
