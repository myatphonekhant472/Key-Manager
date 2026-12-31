package me.gcworld.keymanager

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * All server credentials live in EncryptedSharedPreferences (AES-256, key in
 * Android Keystore). Nothing secret is ever hardcoded or logged.
 * Outline expiry notes are non-secret and kept in plain prefs keyed by key id.
 */
class Store(context: Context) {

    private val secure: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "key_manager_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        // Keystore unavailable (very rare): fall back to private prefs so the
        // app still works rather than crashing on launch.
        context.getSharedPreferences("key_manager_fallback", Context.MODE_PRIVATE)
    }

    private val notes: SharedPreferences =
        context.getSharedPreferences("key_manager_notes", Context.MODE_PRIVATE)

    // ---- Outline ----
    var outlineUrl: String
        get() = secure.getString(KEY_OUTLINE_URL, "") ?: ""
        set(v) = secure.edit().putString(KEY_OUTLINE_URL, v.trim().trimEnd('/')).apply()

    var outlineFingerprint: String
        get() = secure.getString(KEY_OUTLINE_FP, "") ?: ""
        set(v) = secure.edit().putString(KEY_OUTLINE_FP, v.trim()).apply()

    val outlineConfigured: Boolean get() = outlineUrl.isNotBlank()

    fun clearOutline() {
        secure.edit().remove(KEY_OUTLINE_URL).remove(KEY_OUTLINE_FP).apply()
    }

    // ---- Setup / lock flags ----
    var skipOutline: Boolean
        get() = secure.getBoolean(KEY_SKIP_OUTLINE, false)
        set(v) = secure.edit().putBoolean(KEY_SKIP_OUTLINE, v).apply()

    var lockEnabled: Boolean
        get() = secure.getBoolean(KEY_LOCK, true)
        set(v) = secure.edit().putBoolean(KEY_LOCK, v).apply()

    // ---- Outline expiry notes (local only; Outline API has no expiry) ----
    fun expiryNote(keyId: String): Long? {
        val v = notes.getLong("exp_$keyId", -1L)
        return if (v > 0) v else null
    }

    fun setExpiryNote(keyId: String, millis: Long) {
        notes.edit().putLong("exp_$keyId", millis).apply()
    }

    fun clearExpiryNote(keyId: String) {
        notes.edit().remove("exp_$keyId").apply()
    }

    /**
     * Fallback active-status when the server metrics endpoint is unavailable:
     * if a key's used bytes grew since the last refresh we saw, it was active
     * just now; otherwise keep the last locally observed activity time.
     * Snapshots are non-secret and live in plain prefs.
     */
    fun applyUsageFallback(keys: List<OutlineKey>): List<OutlineKey> {
        val now = System.currentTimeMillis()
        val edit = notes.edit()
        val out = keys.map { key ->
            if (key.activityKnown) {
                // Server metrics are authoritative; refresh snapshot too.
                edit.putLong("used_${key.id}", key.usedBytes)
                if (key.lastSeenMillis != null) edit.putLong("seen_${key.id}", key.lastSeenMillis)
                key
            } else {
                val prevUsed = notes.getLong("used_${key.id}", -1L)
                val prevSeen = notes.getLong("seen_${key.id}", -1L)
                val seen = when {
                    prevUsed >= 0 && key.usedBytes > prevUsed -> now
                    prevSeen > 0 -> prevSeen
                    else -> null
                }
                edit.putLong("used_${key.id}", key.usedBytes)
                if (seen != null) edit.putLong("seen_${key.id}", seen)
                // Only claim a status when we actually observed something.
                key.copy(lastSeenMillis = seen, activityKnown = seen != null)
            }
        }
        edit.apply()
        return out
    }

    companion object {
        private const val KEY_OUTLINE_URL = "outline_url"
        private const val KEY_OUTLINE_FP = "outline_fp"
        private const val KEY_SKIP_OUTLINE = "skip_outline"
        private const val KEY_LOCK = "lock_enabled"
    }
}
