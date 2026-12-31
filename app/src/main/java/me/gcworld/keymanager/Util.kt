package me.gcworld.keymanager

import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

/** Pure helpers — unit tested in UtilTest. */
object Util {

    const val GB: Long = 1_073_741_824L // 1024^3, matches 3x-ui/Outline panel GB

    /** 12.3 GB / 456 MB / 0 GB */
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "0 GB"
        val gb = bytes.toDouble() / GB
        return when {
            gb >= 100 -> String.format(Locale.US, "%.0f GB", gb)
            gb >= 1 -> String.format(Locale.US, "%.1f GB", gb)
            else -> String.format(Locale.US, "%.0f MB", bytes.toDouble() / 1_048_576.0)
        }
    }

    /** "12.3 / 100 GB" or "12.3 GB / Unlimited" */
    fun usedLimitText(used: Long, limit: Long?): String {
        return if (limit == null || limit <= 0) "${formatBytes(used)} / Unlimited"
        else "${formatBytes(used)} / ${formatBytes(limit)}"
    }

    fun percentUsed(used: Long, limit: Long?): Int? {
        if (limit == null || limit <= 0) return null
        return ((used.toDouble() / limit.toDouble()) * 100).toInt().coerceIn(0, 999)
    }

    fun fractionUsed(used: Long, limit: Long?): Float {
        if (limit == null || limit <= 0) return 0f
        return (used.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Days left until [expiryMillis] from [nowMillis], rounded up so a key
     * expiring later today still shows 1 day, not 0. Negative when expired.
     */
    fun daysLeft(expiryMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val diff = expiryMillis - nowMillis
        return ceil(diff.toDouble() / 86_400_000.0).toInt()
    }

    /** Today + [months] calendar months, as epoch millis. */
    fun plusMonths(months: Int, fromMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = fromMillis
        cal.add(Calendar.MONTH, months)
        return cal.timeInMillis
    }

    fun formatDate(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    /** Normalize a SHA-256 fingerprint: strip colons/spaces, lowercase. */
    fun normalizeFingerprint(raw: String): String =
        raw.replace(":", "").replace(" ", "").replace("-", "").trim().lowercase(Locale.US)

    fun isValidFingerprint(raw: String): Boolean {
        val n = normalizeFingerprint(raw)
        return n.length == 64 && n.all { it in '0'..'9' || it in 'a'..'f' }
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun fingerprintMatches(certEncoded: ByteArray, expectedRaw: String): Boolean {
        val expected = normalizeFingerprint(expectedRaw)
        if (expected.isEmpty()) return false
        return sha256Hex(certEncoded) == expected
    }

    data class AccessTxt(val apiUrl: String, val certSha256: String)

    /**
     * Parse a pasted Outline access.txt. Accepts the full JSON
     * ({"apiUrl": "...", "certSha256": "..."}) or just a bare URL.
     * Returns null if neither is recognizable.
     */
    fun parseAccessTxt(raw: String): AccessTxt? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        if (text.startsWith("{")) {
            return try {
                val obj = JSONObject(text)
                val url = obj.optString("apiUrl").trim()
                val fp = obj.optString("certSha256").trim()
                if (url.isEmpty()) null else AccessTxt(url.trimEnd('/'), fp)
            } catch (e: Exception) {
                null
            }
        }
        if (text.startsWith("http://") || text.startsWith("https://")) {
            return AccessTxt(text.trimEnd('/'), "")
        }
        return null
    }

    // ---- Active / inactive status (from Outline server metrics) ----

    /** Per-key activity: last traffic time + peak device estimate. */
    data class KeyActivity(val lastSeenMillis: Long?, val peakDevices: Int?)

    /**
     * Parse GET /experimental/server/metrics response:
     * {"accessKeys":[{"accessKeyId":1,"connection":
     *   {"lastTrafficSeen":<unix seconds>,"peakDeviceCount":{"data":2}}}]}
     * Defensive: returns null when the shape is unrecognizable (older server,
     * metrics disabled, malformed JSON) so callers can fall back gracefully.
     * An empty accessKeys array is valid and returns an empty map.
     */
    fun parseKeyActivity(body: String): Map<String, KeyActivity>? {
        return try {
            val arr = JSONObject(body).optJSONArray("accessKeys") ?: return null
            val out = mutableMapOf<String, KeyActivity>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.opt("accessKeyId")?.toString()?.trim().orEmpty()
                if (id.isEmpty() || id == "null") continue
                val conn = item.optJSONObject("connection")
                var lastSeen: Long? = null
                var peak: Int? = null
                if (conn != null) {
                    val raw = conn.optDouble("lastTrafficSeen", Double.NaN)
                    if (!raw.isNaN() && raw > 0) {
                        // Unix seconds normally; tolerate milliseconds too.
                        lastSeen = if (raw > 1e12) raw.toLong() else (raw * 1000).toLong()
                    }
                    val peakObj = conn.optJSONObject("peakDeviceCount")
                    peak = when {
                        peakObj != null -> peakObj.optInt("data", -1).takeIf { it >= 0 }
                        conn.has("peakDeviceCount") ->
                            conn.optInt("peakDeviceCount", -1).takeIf { it >= 0 }
                        else -> null
                    }
                }
                out[id] = KeyActivity(lastSeen, peak)
            }
            out
        } catch (e: Exception) {
            null
        }
    }

    /** Active = traffic seen within the last 5 minutes. */
    fun isActive(lastSeenMillis: Long?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (lastSeenMillis == null) return false
        return nowMillis - lastSeenMillis <= 5 * 60_000L
    }

    private fun burmeseDigits(n: Long): String =
        n.toString().map { c -> if (c in '0'..'9') "၀၁၂၃၄၅၆၇၈၉"[c - '0'] else c }
            .joinToString("")

    /** "အခုလေးတင်" / "၅ မိနစ်အရင်" / "၂ နာရီအရင်" / "၃ ရက်အရင်" / "မသုံးရသေး" */
    fun lastSeenText(lastSeenMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String {
        if (lastSeenMillis == null) return "မသုံးရသေး"
        val diffMin = (nowMillis - lastSeenMillis) / 60_000L
        return when {
            diffMin < 1 -> "အခုလေးတင်"
            diffMin < 60 -> "${burmeseDigits(diffMin)} မိနစ်အရင်"
            diffMin < 24 * 60 -> "${burmeseDigits(diffMin / 60)} နာရီအရင်"
            diffMin < 30 * 24 * 60 -> "${burmeseDigits(diffMin / (24 * 60))} ရက်အရင်"
            else -> "${burmeseDigits(diffMin / (30 * 24 * 60))} လအရင်"
        }
    }

    /** "Active" or "Inactive · ၂ နာရီအရင်" */
    fun statusText(lastSeenMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String =
        if (isActive(lastSeenMillis, nowMillis)) "Active"
        else "Inactive · ${lastSeenText(lastSeenMillis, nowMillis)}"

    fun initialOf(name: String): String {
        val t = name.trim()
        return if (t.isEmpty()) "?" else t.first().uppercase()
    }
}
