package dev.lexix.multigridplay.data

import android.content.Context
import java.io.File

data class TimelineBookmark(
    val id: String,
    val label: String,
    val createdAtMs: Long,
    val slotPositionsMs: Map<Int, Long>
)

/**
 * Pure zero-dependency codec for multi-slot Timeline Bookmarks (#44).
 */
object BookmarkCodec {

    fun encodeList(bookmarks: List<TimelineBookmark>): String {
        val sb = StringBuilder()
        for (b in bookmarks) {
            if (b.slotPositionsMs.isEmpty()) continue
            val pairs = b.slotPositionsMs.entries
                .sortedBy { it.key }
                .joinToString(";") { "${it.key}:${it.value.coerceAtLeast(0L)}" }
            sb.append(esc(b.id)).append('\t')
                .append(esc(b.label)).append('\t')
                .append(b.createdAtMs).append('\t')
                .append(pairs).append('\n')
        }
        return sb.toString()
    }

    fun decodeList(raw: String?): List<TimelineBookmark> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = mutableListOf<TimelineBookmark>()
        for (line in raw.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size < 4) continue
            val map = mutableMapOf<Int, Long>()
            for (pair in parts[3].split(';')) {
                val kv = pair.split(':')
                if (kv.size == 2) {
                    val slot = kv[0].toIntOrNull()
                    val pos = kv[1].toLongOrNull()
                    if (slot != null && pos != null && pos >= 0L) {
                        map[slot] = pos
                    }
                }
            }
            if (map.isNotEmpty()) {
                out.add(
                    TimelineBookmark(
                        id = unesc(parts[0]),
                        label = unesc(parts[1]),
                        createdAtMs = parts[2].toLongOrNull() ?: 0L,
                        slotPositionsMs = map.toMap()
                    )
                )
            }
        }
        return out
    }

    private fun esc(s: String): String = s
        .replace("\\", "\\\\")
        .replace("\t", "\\t")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    private fun unesc(s: String): String {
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

class BookmarkStore(context: Context) {
    private val file = File(context.filesDir, "timeline_bookmarks_v1.dat")

    fun loadAll(): List<TimelineBookmark> {
        if (!file.exists()) return emptyList()
        return runCatching { BookmarkCodec.decodeList(file.readText(Charsets.UTF_8)) }
            .getOrDefault(emptyList())
    }

    fun add(bookmark: TimelineBookmark): List<TimelineBookmark> {
        val updated = (listOf(bookmark) + loadAll().filterNot { it.id == bookmark.id }).take(MAX_BOOKMARKS)
        writeAll(updated)
        return updated
    }

    fun delete(id: String): List<TimelineBookmark> {
        val remaining = loadAll().filterNot { it.id == id }
        writeAll(remaining)
        return remaining
    }

    fun replaceAll(bookmarks: List<TimelineBookmark>) {
        val trimmed = bookmarks.take(MAX_BOOKMARKS)
        if (trimmed.isEmpty()) clearAll() else writeAll(trimmed)
    }

    fun clearAll() {
        runCatching { if (file.exists()) file.delete() }
    }

    private fun writeAll(list: List<TimelineBookmark>) {
        runCatching { file.writeText(BookmarkCodec.encodeList(list), Charsets.UTF_8) }
    }

    companion object {
        private const val MAX_BOOKMARKS = 60
    }
}
