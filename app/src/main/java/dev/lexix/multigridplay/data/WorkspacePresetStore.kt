package dev.lexix.multigridplay.data

import android.content.Context
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.PlaylistEntry
import dev.lexix.multigridplay.model.SlotState
import dev.lexix.multigridplay.model.SplitRatios
import dev.lexix.multigridplay.model.SyncLockState
import dev.lexix.multigridplay.model.VideoTransformState
import java.io.File

data class SlotPresetSnapshot(
    val index: Int,
    val playlist: List<PlaylistEntry>,
    val playlistIndex: Int,
    val isShuffle: Boolean,
    val volume: Float,
    val isMuted: Boolean,
    val isLooping: Boolean,
    val speed: Float,
    val isZoomFill: Boolean,
    val rotationDegrees: Int,
    val flipHorizontal: Boolean,
    val flipVertical: Boolean,
    val audioDelayMs: Long,
    val abLoopStartMs: Long?,
    val abLoopEndMs: Long?,
    val externalSubtitleUri: String?,
    val externalSubtitleName: String,
    val subtitlesEnabled: Boolean,
    val positionMs: Long,
    val stereoPan: Float = 0f
)

data class WorkspacePreset(
    val id: String,
    val name: String,
    val savedAtMs: Long,
    val layoutMode: LayoutMode,
    val splitRatios: SplitRatios,
    val masterVolume: Float,
    val isMasterMuted: Boolean,
    val audioSoloSlotIndex: Int?,
    val syncLock: SyncLockState,
    val slots: List<SlotPresetSnapshot>
)

/**
 * Zero-dependency, pure-Kotlin serializer/deserializer for Workspace Presets (#27).
 * Captures and restores complete multi-slot sessions including layout, split ratios,
 * master audio, sync offsets, playlists, transforms, subtitles, and playback timestamps.
 */
object WorkspacePresetCodec {

    fun capture(
        id: String,
        name: String,
        savedAtMs: Long,
        state: MultiPlayerState,
        positionsMs: Map<Int, Long>
    ): WorkspacePreset {
        val snapshots = state.slots
            .filter { it.hasMedia }
            .map { slot ->
                val list = if (slot.playlist.isNotEmpty()) {
                    slot.playlist
                } else {
                    listOf(PlaylistEntry(slot.uriString!!, slot.displayName))
                }
                SlotPresetSnapshot(
                    index = slot.index,
                    playlist = list,
                    playlistIndex = slot.playlistIndex.coerceIn(list.indices),
                    isShuffle = slot.isShuffle,
                    volume = slot.volume,
                    isMuted = slot.isMuted,
                    isLooping = slot.isLooping,
                    speed = slot.speed,
                    isZoomFill = slot.isZoomFill,
                    rotationDegrees = slot.transform.rotationDegrees,
                    flipHorizontal = slot.transform.flipHorizontal,
                    flipVertical = slot.transform.flipVertical,
                    audioDelayMs = slot.audioDelayMs,
                    abLoopStartMs = slot.abLoopStartMs,
                    abLoopEndMs = slot.abLoopEndMs,
                    externalSubtitleUri = slot.externalSubtitleUri,
                    externalSubtitleName = slot.externalSubtitleName,
                    subtitlesEnabled = slot.subtitlesEnabled,
                    positionMs = (positionsMs[slot.index] ?: 0L).coerceAtLeast(0L),
                    stereoPan = slot.stereoPan
                )
            }

        return WorkspacePreset(
            id = id,
            name = name.trim().ifBlank { "Preset" },
            savedAtMs = savedAtMs,
            layoutMode = state.layoutMode,
            splitRatios = state.splitRatios,
            masterVolume = state.masterVolume,
            isMasterMuted = state.isMasterMuted,
            audioSoloSlotIndex = state.audioSoloSlotIndex,
            syncLock = state.syncLock,
            slots = snapshots
        )
    }

    fun restoreToState(
        preset: WorkspacePreset,
        baseState: MultiPlayerState = MultiPlayerState()
    ): Pair<MultiPlayerState, Map<Int, Long>> {
        val restoredSlots = MutableList(MultiPlayerState.MAX_SLOTS) { SlotState(index = it) }
        val positions = mutableMapOf<Int, Long>()

        for (snap in preset.slots) {
            if (snap.index !in 0 until MultiPlayerState.MAX_SLOTS || snap.playlist.isEmpty()) continue
            val idx = snap.playlistIndex.coerceIn(snap.playlist.indices)
            val currentItem = snap.playlist[idx]
            restoredSlots[snap.index] = SlotState(
                index = snap.index,
                uriString = currentItem.uriString,
                displayName = currentItem.displayName,
                playlist = snap.playlist,
                playlistIndex = idx,
                isShuffle = snap.isShuffle,
                isPlaying = true,
                volume = snap.volume.coerceIn(0f, SlotState.MAX_VOLUME),
                lastNonZeroVolume = snap.volume.coerceIn(0.1f, SlotState.MAX_VOLUME),
                isMuted = snap.isMuted,
                isLooping = snap.isLooping,
                speed = snap.speed,
                isZoomFill = snap.isZoomFill,
                transform = VideoTransformState(
                    rotationDegrees = snap.rotationDegrees,
                    flipHorizontal = snap.flipHorizontal,
                    flipVertical = snap.flipVertical
                ),
                audioDelayMs = snap.audioDelayMs.coerceIn(-SlotState.MAX_AUDIO_DELAY_MS, SlotState.MAX_AUDIO_DELAY_MS),
                stereoPan = snap.stereoPan.coerceIn(-1f, 1f),
                abLoopStartMs = snap.abLoopStartMs,
                abLoopEndMs = snap.abLoopEndMs,
                externalSubtitleUri = snap.externalSubtitleUri,
                externalSubtitleName = snap.externalSubtitleName,
                subtitlesEnabled = snap.subtitlesEnabled
            )
            if (snap.positionMs > 0L) {
                positions[snap.index] = snap.positionMs
            }
        }

        val validAudioSolo = preset.audioSoloSlotIndex
            ?.takeIf { it in 0 until MultiPlayerState.MAX_SLOTS && restoredSlots[it].hasMedia }

        val restored = baseState.copy(
            layoutMode = preset.layoutMode,
            soloSlotIndex = null,
            audioSoloSlotIndex = validAudioSolo,
            swapSourceSlotIndex = null,
            masterVolume = preset.masterVolume.coerceIn(0f, 1f),
            lastNonZeroMasterVolume = preset.masterVolume.coerceIn(0.1f, 1f),
            isMasterMuted = preset.isMasterMuted,
            syncLock = preset.syncLock,
            splitRatios = preset.splitRatios,
            slots = restoredSlots.toList()
        ).withLayoutMode(preset.layoutMode).copy(
            audioSoloSlotIndex = validAudioSolo,
            syncLock = preset.syncLock
        )

        return restored to positions
    }

    fun encodeList(presets: List<WorkspacePreset>): String {
        val sb = StringBuilder()
        for (p in presets) {
            sb.append("P\t")
                .append(esc(p.id)).append('\t')
                .append(esc(p.name)).append('\t')
                .append(p.savedAtMs).append('\t')
                .append(p.layoutMode.name).append('\t')
                .append(encodeRatios(p.splitRatios)).append('\t')
                .append(p.masterVolume).append('\t')
                .append(p.isMasterMuted).append('\t')
                .append(p.audioSoloSlotIndex ?: -1).append('\t')
                .append(encodeSyncLock(p.syncLock)).append('\n')

            for (s in p.slots) {
                sb.append("S\t")
                    .append(s.index).append('\t')
                    .append(s.playlistIndex).append('\t')
                    .append(s.isShuffle).append('\t')
                    .append(s.volume).append('\t')
                    .append(s.isMuted).append('\t')
                    .append(s.isLooping).append('\t')
                    .append(s.speed).append('\t')
                    .append(s.isZoomFill).append('\t')
                    .append(s.rotationDegrees).append('\t')
                    .append(s.flipHorizontal).append('\t')
                    .append(s.flipVertical).append('\t')
                    .append(s.audioDelayMs).append('\t')
                    .append(s.abLoopStartMs ?: -1L).append('\t')
                    .append(s.abLoopEndMs ?: -1L).append('\t')
                    .append(esc(s.externalSubtitleUri ?: "")).append('\t')
                    .append(esc(s.externalSubtitleName)).append('\t')
                    .append(s.subtitlesEnabled).append('\t')
                    .append(s.positionMs).append('\t')
                    .append(s.stereoPan).append('\n')

                for (entry in s.playlist) {
                    sb.append("E\t")
                        .append(esc(entry.uriString)).append('\t')
                        .append(esc(entry.displayName)).append('\n')
                }
            }
        }
        return sb.toString()
    }

    fun decodeList(raw: String?): List<WorkspacePreset> {
        if (raw.isNullOrBlank()) return emptyList()
        val presets = mutableListOf<WorkspacePreset>()
        var currentHeader: List<String>? = null
        val currentSlots = mutableListOf<MutableSlotBuilder>()

        fun flushCurrent() {
            val h = currentHeader ?: return
            if (h.size >= 10) {
                val mode = runCatching { LayoutMode.valueOf(h[4]) }.getOrDefault(LayoutMode.DUAL_VERTICAL)
                val ratios = decodeRatios(h[5])
                val audioSolo = h[8].toIntOrNull()?.takeIf { it in 0 until MultiPlayerState.MAX_SLOTS }
                presets.add(
                    WorkspacePreset(
                        id = unesc(h[1]),
                        name = unesc(h[2]),
                        savedAtMs = h[3].toLongOrNull() ?: 0L,
                        layoutMode = mode,
                        splitRatios = ratios,
                        masterVolume = h[6].toFloatOrNull() ?: 1.0f,
                        isMasterMuted = h[7].toBooleanStrictOrNull() ?: false,
                        audioSoloSlotIndex = audioSolo,
                        syncLock = decodeSyncLock(h[9]),
                        slots = currentSlots.map { it.build() }
                    )
                )
            }
            currentHeader = null
            currentSlots.clear()
        }

        for (line in raw.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            when (parts.firstOrNull()) {
                "P" -> {
                    flushCurrent()
                    currentHeader = parts
                }
                "S" -> {
                    if (currentHeader != null && parts.size >= 19) {
                        currentSlots.add(MutableSlotBuilder.fromParts(parts))
                    }
                }
                "E" -> {
                    val lastSlot = currentSlots.lastOrNull()
                    if (lastSlot != null && parts.size >= 3) {
                        lastSlot.playlist.add(PlaylistEntry(unesc(parts[1]), unesc(parts[2])))
                    }
                }
            }
        }
        flushCurrent()
        return presets
    }

    private class MutableSlotBuilder(
        val index: Int,
        val playlistIndex: Int,
        val isShuffle: Boolean,
        val volume: Float,
        val isMuted: Boolean,
        val isLooping: Boolean,
        val speed: Float,
        val isZoomFill: Boolean,
        val rotationDegrees: Int,
        val flipHorizontal: Boolean,
        val flipVertical: Boolean,
        val audioDelayMs: Long,
        val abLoopStartMs: Long?,
        val abLoopEndMs: Long?,
        val externalSubtitleUri: String?,
        val externalSubtitleName: String,
        val subtitlesEnabled: Boolean,
        val positionMs: Long,
        val stereoPan: Float
    ) {
        val playlist = mutableListOf<PlaylistEntry>()

        fun build() = SlotPresetSnapshot(
            index = index,
            playlist = playlist.toList(),
            playlistIndex = playlistIndex,
            isShuffle = isShuffle,
            volume = volume,
            isMuted = isMuted,
            isLooping = isLooping,
            speed = speed,
            isZoomFill = isZoomFill,
            rotationDegrees = rotationDegrees,
            flipHorizontal = flipHorizontal,
            flipVertical = flipVertical,
            audioDelayMs = audioDelayMs,
            abLoopStartMs = abLoopStartMs,
            abLoopEndMs = abLoopEndMs,
            externalSubtitleUri = externalSubtitleUri,
            externalSubtitleName = externalSubtitleName,
            subtitlesEnabled = subtitlesEnabled,
            positionMs = positionMs,
            stereoPan = stereoPan
        )

        companion object {
            fun fromParts(p: List<String>) = MutableSlotBuilder(
                index = p[1].toIntOrNull() ?: 0,
                playlistIndex = p[2].toIntOrNull() ?: 0,
                isShuffle = p[3].toBooleanStrictOrNull() ?: false,
                volume = p[4].toFloatOrNull() ?: 1.0f,
                isMuted = p[5].toBooleanStrictOrNull() ?: false,
                isLooping = p[6].toBooleanStrictOrNull() ?: true,
                speed = p[7].toFloatOrNull() ?: 1.0f,
                isZoomFill = p[8].toBooleanStrictOrNull() ?: false,
                rotationDegrees = p[9].toIntOrNull() ?: 0,
                flipHorizontal = p[10].toBooleanStrictOrNull() ?: false,
                flipVertical = p[11].toBooleanStrictOrNull() ?: false,
                audioDelayMs = p[12].toLongOrNull() ?: 0L,
                abLoopStartMs = p[13].toLongOrNull()?.takeIf { it >= 0L },
                abLoopEndMs = p[14].toLongOrNull()?.takeIf { it >= 0L },
                externalSubtitleUri = unesc(p[15]).ifBlank { null },
                externalSubtitleName = unesc(p[16]),
                subtitlesEnabled = p[17].toBooleanStrictOrNull() ?: false,
                positionMs = p[18].toLongOrNull() ?: 0L,
                stereoPan = p.getOrNull(19)?.toFloatOrNull()?.coerceIn(-1f, 1f) ?: 0f
            )
        }
    }

    private fun encodeRatios(r: SplitRatios): String = listOf(
        r.dualRatio, r.focusMainRatio, r.focusSubRatio,
        r.quadRowRatio, r.quadColRatio,
        r.tripleFirstRatio, r.tripleSecondRatio,
        r.gridRowFirstRatio, r.gridRowSecondRatio,
        r.gridColFirstRatio, r.gridColSecondRatio
    ).joinToString(",")

    private fun decodeRatios(s: String): SplitRatios {
        val vals = s.split(',').mapNotNull { it.toFloatOrNull() }
        if (vals.size < 7) return SplitRatios()
        return SplitRatios(
            dualRatio = vals[0],
            focusMainRatio = vals[1],
            focusSubRatio = vals[2],
            quadRowRatio = vals[3],
            quadColRatio = vals[4],
            tripleFirstRatio = vals[5],
            tripleSecondRatio = vals[6],
            gridRowFirstRatio = vals.getOrElse(7) { SplitRatios.DEFAULT_THIRD },
            gridRowSecondRatio = vals.getOrElse(8) { SplitRatios.DEFAULT_TWO_THIRDS },
            gridColFirstRatio = vals.getOrElse(9) { SplitRatios.DEFAULT_THIRD },
            gridColSecondRatio = vals.getOrElse(10) { SplitRatios.DEFAULT_TWO_THIRDS }
        )
    }

    private fun encodeSyncLock(lock: SyncLockState): String {
        if (!lock.isLocked || lock.offsetsMs.isEmpty()) return "0"
        val pairs = lock.offsetsMs.entries.joinToString(";") { "${it.key}:${it.value}" }
        return "1|${lock.anchorSlotIndex}|$pairs"
    }

    private fun decodeSyncLock(s: String): SyncLockState {
        if (!s.startsWith("1|")) return SyncLockState()
        val segs = s.split('|')
        if (segs.size < 3) return SyncLockState()
        val anchor = segs[1].toIntOrNull() ?: return SyncLockState()
        val map = mutableMapOf<Int, Long>()
        for (pair in segs[2].split(';')) {
            val kv = pair.split(':')
            if (kv.size == 2) {
                val k = kv[0].toIntOrNull()
                val v = kv[1].toLongOrNull()
                if (k != null && v != null) map[k] = v
            }
        }
        return if (map.size >= 2) SyncLockState(true, anchor, map) else SyncLockState()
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

/**
 * Automatic single-session persistence store (#52) replacing manual named presets.
 * Saves the active grid, split ratios, audio balance, sync lock, playlists, and timestamps
 * automatically when leaving the app and restores them cleanly on next cold start.
 */
class LastSessionStore(context: Context) {
    private val file = File(context.filesDir, "last_session_v1.dat")

    fun load(): WorkspacePreset? {
        if (!file.exists()) return null
        return runCatching { WorkspacePresetCodec.decodeList(file.readText(Charsets.UTF_8)).firstOrNull() }
            .getOrNull()
            ?.takeIf { it.slots.isNotEmpty() }
    }

    fun save(snapshot: WorkspacePreset?) {
        if (snapshot == null || snapshot.slots.isEmpty()) {
            clear()
            return
        }
        runCatching {
            file.writeText(WorkspacePresetCodec.encodeList(listOf(snapshot)), Charsets.UTF_8)
        }
    }

    fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }
}
