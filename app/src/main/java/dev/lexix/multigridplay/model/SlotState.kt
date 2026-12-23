package dev.lexix.multigridplay.model

data class PlaylistEntry(
    val uriString: String,
    val displayName: String
)

data class SlotState(
    val index: Int,
    val uriString: String? = null,
    val displayName: String = "",
    val playlist: List<PlaylistEntry> = emptyList(),
    val playlistIndex: Int = 0,
    val isShuffle: Boolean = false,
    val isPlaying: Boolean = false,
    val volume: Float = 1.0f,
    val lastNonZeroVolume: Float = 1.0f,
    val isMuted: Boolean = false,
    val isLooping: Boolean = true,
    val speed: Float = 1.0f,
    val isZoomFill: Boolean = false,
    val transform: VideoTransformState = VideoTransformState(),
    val audioDelayMs: Long = 0L,
    val stereoPan: Float = 0f,
    val abLoopStartMs: Long? = null,
    val abLoopEndMs: Long? = null,
    val controlsVisible: Boolean = false,
    val externalSubtitleUri: String? = null,
    val externalSubtitleName: String = "",
    val subtitlesEnabled: Boolean = false,
    val hasEmbeddedSubtitles: Boolean = false,
    val errorMessage: String? = null
) {
    val hasMedia: Boolean
        get() = !uriString.isNullOrBlank()

    val hasPlaylist: Boolean
        get() = playlist.size > 1

    val hasExternalSubtitle: Boolean
        get() = !externalSubtitleUri.isNullOrBlank()

    val hasAbLoop: Boolean
        get() = abLoopStartMs != null && abLoopEndMs != null && abLoopEndMs > abLoopStartMs

    val hasAbStartOnly: Boolean
        get() = abLoopStartMs != null && abLoopEndMs == null

    val effectiveVolume: Float
        get() = if (isMuted) 0f else volume.coerceIn(0f, MAX_VOLUME)

    val isBoosted: Boolean
        get() = !isMuted && effectiveVolume > 1.001f

    val isStereoPanned: Boolean
        get() = kotlin.math.abs(stereoPan) >= PAN_EPSILON

    val volumePercent: Int
        get() = (effectiveVolume * 100f).toInt().coerceIn(0, MAX_VOLUME_PERCENT)

    companion object {
        const val MAX_VOLUME: Float = 2.0f
        const val MAX_VOLUME_PERCENT: Int = 200
        const val MAX_AUDIO_DELAY_MS: Long = 2_000L
        const val MIN_AB_SPAN_MS: Long = 300L
        const val PAN_EPSILON: Float = 0.02f
        val SPEED_STEPS: List<Float> = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f)

        fun formatStereoPanBadge(pan: Float): String? {
            if (!pan.isFinite() || kotlin.math.abs(pan) < PAN_EPSILON) return null
            val pct = kotlin.math.round(kotlin.math.abs(pan).coerceIn(0f, 1f) * 100f).toInt()
            return if (pan < 0f) {
                if (pct >= 98) "L" else "L$pct"
            } else {
                if (pct >= 98) "R" else "R$pct"
            }
        }

        fun formatSpeed(speed: Float): String {
            return if (speed % 1f == 0f) {
                "${speed.toInt()}x"
            } else {
                val trimmed = speed.toString().trimEnd('0').trimEnd('.')
                "${trimmed}x"
            }
        }

        fun formatAudioDelayMs(delayMs: Long): String {
            return when {
                delayMs > 0L -> "+${delayMs}ms"
                delayMs < 0L -> "${delayMs}ms"
                else -> "0ms"
            }
        }
    }
}
