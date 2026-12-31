package me.gcworld.keymanager

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/** Friendly, user-readable failure (Burmese/English). */
class ApiException(message: String) : Exception(message)

data class OutlineKey(
    val id: String,
    val name: String,
    val accessUrl: String,
    val usedBytes: Long,
    val limitBytes: Long?,
    /** Last traffic time from server metrics; null = never seen in window. */
    val lastSeenMillis: Long? = null,
    /** Peak device estimate (30-day window); null = unavailable. */
    val peakDevices: Int? = null,
    /** True when the server metrics endpoint answered (status is meaningful). */
    val activityKnown: Boolean = false
)

/**
 * Minimal JSON-over-HTTP client on HttpURLConnection.
 * For Outline's self-signed cert, [fingerprint] pins the exact certificate:
 * the handshake only succeeds if the leaf cert's SHA-256 matches.
 */
object Http {

    data class Response(val code: Int, val body: String)

    fun request(
        method: String,
        url: String,
        jsonBody: JSONObject? = null,
        fingerprint: String = ""
    ): Response {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            if (conn is HttpsURLConnection && fingerprint.isNotBlank()) {
                conn.sslSocketFactory = pinnedSocketFactory(fingerprint)
                // Hostname check is meaningless for a self-signed IP cert;
                // safety comes from the fingerprint pin above, which already
                // verified the exact certificate during the handshake.
                conn.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }
            }
            conn.requestMethod = method
            conn.connectTimeout = 12_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Accept", "application/json")
            if (jsonBody != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(jsonBody.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return Response(code, body)
        } catch (e: ApiException) {
            throw e
        } catch (e: UnknownHostException) {
            throw ApiException("Server လိပ်စာ ရှာမတွေ့ပါ (host not found) — URL စစ်ပါ")
        } catch (e: SocketTimeoutException) {
            throw ApiException("အချိန်ကုန်သွားတယ် (timeout) — server / internet စစ်ပြီး ပြန်ကြိုးစားပါ")
        } catch (e: ConnectException) {
            throw ApiException("ချိတ်မရပါ (cannot connect) — server ပိတ်နေလား၊ URL/port မှန်လား စစ်ပါ")
        } catch (e: SSLHandshakeException) {
            throw ApiException(
                "Certificate မကိုက်ပါ (TLS failed) — certSha256 fingerprint မှန်လား စစ်ပါ"
            )
        } catch (e: IOException) {
            throw ApiException("Network အမှား: ${e.message ?: "unknown"}")
        } finally {
            conn?.disconnect()
        }
    }

    private fun pinnedSocketFactory(fingerprint: String): javax.net.ssl.SSLSocketFactory {
        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                val leaf = chain.firstOrNull()
                    ?: throw CertificateException("No certificate presented")
                if (!Util.fingerprintMatches(leaf.encoded, fingerprint)) {
                    throw CertificateException("Certificate fingerprint mismatch")
                }
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf<TrustManager>(trustManager), null)
        return ctx.socketFactory
    }

    /** Throws ApiException with a readable message for non-2xx. */
    fun requireOk(resp: Response, what: String): String {
        if (resp.code in 200..299) return resp.body
        // Some servers return {error: ..., message: ...}; show the readable part.
        val serverMsg = try {
            val o = JSONObject(resp.body)
            o.optString("message").ifBlank { o.optString("error") }
        } catch (e: Exception) {
            ""
        }
        val base = when (resp.code) {
            400 -> "တောင်းဆိုချက် မမှန်ပါ (400 Bad Request)"
            401, 403 -> "ခွင့်မပြုပါ (401/403) — URL မှန်လား စစ်ပါ"
            404 -> "ရှာမတွေ့ပါ (404) — URL မှန်လား စစ်ပါ"
            in 500..599 -> "Server အမှား (${resp.code}) — ခဏနေမှ ပြန်ကြိုးစားပါ"
            else -> "$what မအောင်မြင်ပါ (HTTP ${resp.code})"
        }
        throw ApiException(if (serverMsg.isNotBlank()) "$base\n$serverMsg" else base)
    }
}

/** Outline Management API client (direct to the Outline server). */
class OutlineApi(private val apiUrl: String, private val fingerprint: String) {

    private val base = apiUrl.trim().trimEnd('/')

    private fun call(method: String, path: String, body: JSONObject? = null): String {
        val resp = Http.request(method, base + path, body, fingerprint = fingerprint)
        return Http.requireOk(resp, "Outline")
    }

    fun testConnection(): Int = listKeys().size

    fun listKeys(): List<OutlineKey> {
        val keysBody = call("GET", "/access-keys")
        val usage = try {
            val metrics = JSONObject(call("GET", "/metrics/transfer"))
            metrics.optJSONObject("bytesTransferredByUserId") ?: JSONObject()
        } catch (e: Exception) {
            JSONObject() // usage is best-effort; key list still shows
        }
        // Active/inactive status: experimental metrics, best-effort only.
        // Older servers / metrics disabled -> null, list still shows and the
        // UI falls back to locally observed usage changes.
        val activity: Map<String, Util.KeyActivity>? = try {
            Util.parseKeyActivity(call("GET", "/experimental/server/metrics?since=30d"))
        } catch (e: Exception) {
            null
        }
        val arr = JSONObject(keysBody).optJSONArray("accessKeys") ?: JSONArray()
        val out = mutableListOf<OutlineKey>()
        for (i in 0 until arr.length()) {
            val k = arr.optJSONObject(i) ?: continue
            val id = k.optString("id")
            val limit = k.optJSONObject("dataLimit")?.optLong("bytes", -1L) ?: -1L
            out.add(
                OutlineKey(
                    id = id,
                    name = k.optString("name").ifBlank { "Key $id" },
                    accessUrl = k.optString("accessUrl"),
                    usedBytes = usage.optLong(id, 0L),
                    limitBytes = if (limit > 0) limit else null,
                    lastSeenMillis = activity?.get(id)?.lastSeenMillis,
                    peakDevices = activity?.get(id)?.peakDevices,
                    activityKnown = activity != null
                )
            )
        }
        return out.sortedBy { it.name.lowercase() }
    }

    /** Creates a key, sets name + optional GB limit. Returns the new key id. */
    fun createKey(name: String, limitGb: Long?): String {
        val created = JSONObject(call("POST", "/access-keys", JSONObject()))
        val id = created.optString("id")
        if (id.isBlank()) throw ApiException("Key ထုတ်ပြီးပေမယ့် id မရပါ — list ပြန်ဖတ်ကြည့်ပါ")
        try {
            rename(id, name)
            if (limitGb != null) setLimit(id, limitGb)
        } catch (e: ApiException) {
            throw ApiException("Key ထုတ်ပြီးပါပြီ (id $id)၊ ဒါပေမယ့် name/limit သတ်မှတ်တာ မအောင်မြင်ပါ:\n${e.message}")
        }
        return id
    }

    fun rename(id: String, name: String) {
        call("PUT", "/access-keys/$id/name", JSONObject().put("name", name))
    }

    fun setLimit(id: String, limitGb: Long) {
        val body = JSONObject().put(
            "limit", JSONObject().put("bytes", limitGb * Util.GB)
        )
        call("PUT", "/access-keys/$id/data-limit", body)
    }

    fun clearLimit(id: String) {
        call("DELETE", "/access-keys/$id/data-limit")
    }

    fun delete(id: String) {
        call("DELETE", "/access-keys/$id")
    }
}

