package dev.lexix.multigridplay.model

data class SlotState(
    val index: Int,
    val uriString: String? = null,
    val displayName: String = "",
    val isPlaying: Boolean = false,
    val volume: Float = 1.0f,
    val lastNonZeroVolume: Float = 1.0f,
    val isMuted: Boolean = false,
    val isLooping: Boolean = true,
    val speed: Float = 1.0f,
    val isZoomFill: Boolean = false,
    val controlsVisible: Boolean = false,
    val externalSubtitleUri: String? = null,
    val externalSubtitleName: String = "",
    val subtitlesEnabled: Boolean = false,
    val hasEmbeddedSubtitles: Boolean = false,
    val errorMessage: String? = null
) {
    val hasMedia: Boolean
        get() = !uriString.isNullOrBlank()

    val hasExternalSubtitle: Boolean
        get() = !externalSubtitleUri.isNullOrBlank()

    val effectiveVolume: Float
        get() = if (isMuted) 0f else volume.coerceIn(0f, MAX_VOLUME)

    val isBoosted: Boolean
        get() = !isMuted && effectiveVolume > 1.001f

    val volumePercent: Int
        get() = (effectiveVolume * 100f).toInt().coerceIn(0, MAX_VOLUME_PERCENT)

    companion object {
        const val MAX_VOLUME: Float = 2.0f
        const val MAX_VOLUME_PERCENT: Int = 200
        val SPEED_STEPS: List<Float> = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)

        fun formatSpeed(speed: Float): String {
            return if (speed % 1f == 0f) {
                "${speed.toInt()}x"
            } else {
                val trimmed = speed.toString().trimEnd('0').trimEnd('.')
                "${trimmed}x"
            }
        }
    }
}
