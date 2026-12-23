package dev.lexix.multigridplay.data

import android.content.Context

/**
 * Pure serialization codec for per-video resume timestamps (#28),
 * tested directly under standard JUnit without Android framework stubs.
 */
object ResumePositionCodec {
    const val MIN_RESUME_MS: Long = 3_000L
    const val END_CLEAR_MARGIN_MS: Long = 2_500L
    const val MAX_ENTRIES: Int = 200

    fun shouldPersist(positionMs: Long, durationMs: Long): Boolean {
        if (positionMs < MIN_RESUME_MS) return false
        if (durationMs > 0L && positionMs >= durationMs - END_CLEAR_MARGIN_MS) return false
        return true
    }

    fun updateMap(
        existing: LinkedHashMap<String, Long>,
        uriString: String,
        positionMs: Long,
        durationMs: Long
    ): LinkedHashMap<String, Long> {
        val updated = LinkedHashMap(existing)
        updated.remove(uriString)
        if (shouldPersist(positionMs, durationMs)) {
            updated[uriString] = positionMs
            while (updated.size > MAX_ENTRIES) {
                val oldestKey = updated.keys.firstOrNull() ?: break
                updated.remove(oldestKey)
            }
        }
        return updated
    }

    fun encode(entries: Map<String, Long>): String {
        val sb = StringBuilder()
        for ((uri, pos) in entries) {
            if (uri.isBlank() || pos < MIN_RESUME_MS) continue
            sb.append(escape(uri)).append('\t').append(pos).append('\n')
        }
        return sb.toString()
    }

    fun decode(raw: String?): LinkedHashMap<String, Long> {
        val out = LinkedHashMap<String, Long>()
        if (raw.isNullOrBlank()) return out
        for (line in raw.lineSequence()) {
            val sep = line.indexOf('\t')
            if (sep <= 0) continue
            val uri = unescape(line.substring(0, sep))
            val pos = line.substring(sep + 1).toLongOrNull() ?: continue
            if (uri.isNotBlank() && pos >= MIN_RESUME_MS) {
                out[uri] = pos
            }
        }
        return out
    }

    private fun escape(s: String): String = s
        .replace("\\", "\\\\")
        .replace("\t", "\\t")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    private fun unescape(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    '\\' -> sb.append('\\')
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}

class PlaybackResumeStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var cache: LinkedHashMap<String, Long> =
        ResumePositionCodec.decode(prefs.getString(KEY_POSITIONS, null))

    var isResumeEnabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    fun savePosition(uriString: String?, positionMs: Long, durationMs: Long) {
        if (uriString.isNullOrBlank()) return
        cache = ResumePositionCodec.updateMap(cache, uriString, positionMs, durationMs)
        prefs.edit().putString(KEY_POSITIONS, ResumePositionCodec.encode(cache)).apply()
    }

    fun getResumePositionMs(uriString: String?): Long {
        if (!isResumeEnabled || uriString.isNullOrBlank()) return 0L
        return cache[uriString] ?: 0L
    }

    fun exportMap(): Map<String, Long> = LinkedHashMap(cache)

    fun replaceAll(entries: Map<String, Long>) {
        val sanitized = LinkedHashMap<String, Long>()
        for ((uri, pos) in entries) {
            if (uri.isNotBlank() && pos >= ResumePositionCodec.MIN_RESUME_MS) {
                sanitized[uri] = pos
                if (sanitized.size >= ResumePositionCodec.MAX_ENTRIES) break
            }
        }
        cache = sanitized
        prefs.edit().putString(KEY_POSITIONS, ResumePositionCodec.encode(cache)).apply()
    }

    fun clearAll() {
        cache.clear()
        prefs.edit().remove(KEY_POSITIONS).apply()
    }

    companion object {
        private const val PREFS_NAME = "multigridplay_resume"
        private const val KEY_POSITIONS = "positions_v1"
        private const val KEY_ENABLED = "resume_enabled"
    }
}
