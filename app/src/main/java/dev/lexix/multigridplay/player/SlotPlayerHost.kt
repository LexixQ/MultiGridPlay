package dev.lexix.multigridplay.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.ui.PlayerView
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.SlotState
import dev.lexix.multigridplay.model.SubtitleMimeResolver
import java.util.Locale
import kotlin.math.roundToLong

data class SubtitleTrackChoice(
    val label: String,
    val group: TrackGroup,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class AudioTrackChoice(
    val label: String,
    val group: TrackGroup,
    val trackIndex: Int,
    val isSelected: Boolean
)

@UnstableApi
class SlotPlayerHost(
    private val context: Context,
    var slotIndex: Int,
    private val onPlayingStateChanged: (slotIndex: Int, isPlaying: Boolean) -> Unit,
    private val onPlaybackError: (slotIndex: Int, message: String) -> Unit,
    private val onTextTracksChanged: (slotIndex: Int, hasAnyTextTracks: Boolean) -> Unit,
    private val onMediaEnded: (slotIndex: Int) -> Unit = {}
) {
    private var exoPlayer: ExoPlayer? = null
    private var boundView: PlayerView? = null
    private var loadedUriString: String? = null
    private var loadedSubtitleUriString: String? = null
    private val boostProcessor = VolumeBoostAudioProcessor()
    private var lastTargetOutputVolume: Float = 1.0f
    private var currentDuckMultiplier: Float = 1.0f
    private var currentSleepFadeMultiplier: Float = 1.0f

    @Volatile
    private var audioDelayUs: Long = 0L

    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val player = exoPlayer ?: return
            if (!playWhenReady || player.playbackState != Player.STATE_ENDED) {
                onPlayingStateChanged(slotIndex, playWhenReady)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                onPlayingStateChanged(slotIndex, false)
                onMediaEnded(slotIndex)
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val hasText = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }
            onTextTracksChanged(slotIndex, hasText)
        }

        override fun onPlayerError(error: PlaybackException) {
            val detail = error.errorCodeName.ifBlank {
                error.localizedMessage ?: context.getString(R.string.error_unknown)
            }
            onPlaybackError(slotIndex, detail)
        }
    }

    fun detachView() {
        boundView?.player = null
        boundView = null
    }

    fun bindView(playerView: PlayerView) {
        if (boundView !== playerView) {
            boundView?.player = null
        }
        boundView = playerView
        playerView.player = exoPlayer
    }

    fun applyState(
        state: SlotState,
        outputVolume: Float = state.effectiveVolume,
        initialResumeMs: Long = 0L
    ) {
        val uriStr = state.uriString
        if (uriStr.isNullOrBlank()) {
            release()
            return
        }

        val player = ensurePlayer()
        val sameVideo = loadedUriString == uriStr
        val sameSubtitle = loadedSubtitleUriString == state.externalSubtitleUri

        if (!sameVideo || !sameSubtitle) {
            val startPositionMs = if (sameVideo) {
                player.currentPosition.coerceAtLeast(0L)
            } else {
                initialResumeMs.coerceAtLeast(0L)
            }
            loadedUriString = uriStr
            loadedSubtitleUriString = state.externalSubtitleUri

            val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(uriStr))
            val externalSub = state.externalSubtitleUri
            if (!externalSub.isNullOrBlank()) {
                val mimeType = SubtitleMimeResolver.resolveMimeType(
                    state.externalSubtitleName.ifBlank { externalSub }
                )
                val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(externalSub))
                    .setMimeType(mimeType)
                    .setLabel(state.externalSubtitleName.ifBlank { "External" })
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
                mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
            }

            player.setMediaItem(mediaItemBuilder.build(), startPositionMs)
            player.prepare()
        }

        audioDelayUs = state.audioDelayMs * 1_000L
        boostProcessor.setStereoPan(state.stereoPan)

        lastTargetOutputVolume = outputVolume.coerceIn(0f, SlotState.MAX_VOLUME)
        applyEffectiveVolumeAndBoost(player)

        // Playlists advance on STATE_ENDED instead of looping a single clip forever.
        val repeatSingle = state.isLooping && !state.hasPlaylist
        player.repeatMode = if (repeatSingle) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

        if (player.playbackParameters.speed != state.speed) {
            player.playbackParameters = PlaybackParameters(state.speed)
        }

        val shouldDisableText = !state.subtitlesEnabled
        val currentlyDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        if (currentlyDisabled != shouldDisableText) {
            player.trackSelectionParameters = player.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, shouldDisableText)
                .build()
        }

        if (state.isPlaying) {
            player.setSeekParameters(SeekParameters.DEFAULT)
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            if (!player.playWhenReady) {
                player.playWhenReady = true
            }
        } else {
            if (player.playWhenReady) {
                player.playWhenReady = false
            }
        }
    }

    fun getAvailableAudioTracks(): List<AudioTrackChoice> {
        val player = exoPlayer ?: return emptyList()
        val results = mutableListOf<AudioTrackChoice>()
        var trackCounter = 0

        for (group in player.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (trackIdx in 0 until group.length) {
                trackCounter++
                val format = group.getTrackFormat(trackIdx)
                val langDisplay = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
                    ?.let { Locale.forLanguageTag(it).displayLanguage }
                    ?.takeIf { it.isNotBlank() }
                val rawLabel = format.label?.takeIf { it.isNotBlank() }
                val channels = if (format.channelCount > 0) "${format.channelCount}ch" else null
                val parts = listOfNotNull(
                    rawLabel ?: langDisplay ?: context.getString(R.string.audio_track_fallback, trackCounter),
                    if (rawLabel != null && langDisplay != null && !rawLabel.contains(langDisplay, ignoreCase = true)) langDisplay else null,
                    channels
                )
                results.add(
                    AudioTrackChoice(
                        label = parts.joinToString(" • "),
                        group = group.mediaTrackGroup,
                        trackIndex = trackIdx,
                        isSelected = group.isTrackSelected(trackIdx)
                    )
                )
            }
        }
        return results
    }

    fun selectAudioTrack(choice: AudioTrackChoice) {
        val player = exoPlayer ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .addOverride(TrackSelectionOverride(choice.group, listOf(choice.trackIndex)))
            .build()
    }

    fun getAvailableSubtitleTracks(): List<SubtitleTrackChoice> {
        val player = exoPlayer ?: return emptyList()
        val results = mutableListOf<SubtitleTrackChoice>()
        var trackCounter = 0

        for (group in player.currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_TEXT) continue
            for (trackIdx in 0 until group.length) {
                trackCounter++
                val format = group.getTrackFormat(trackIdx)
                val langDisplay = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
                    ?.let { Locale.forLanguageTag(it).displayLanguage }
                    ?.takeIf { it.isNotBlank() }
                val rawLabel = format.label?.takeIf { it.isNotBlank() }
                val display = when {
                    rawLabel != null && langDisplay != null && !rawLabel.contains(langDisplay, ignoreCase = true) ->
                        "$rawLabel ($langDisplay)"
                    rawLabel != null -> rawLabel
                    langDisplay != null -> langDisplay
                    else -> context.getString(R.string.subtitles_track_fallback, trackCounter)
                }
                results.add(
                    SubtitleTrackChoice(
                        label = display,
                        group = group.mediaTrackGroup,
                        trackIndex = trackIdx,
                        isSelected = group.isTrackSelected(trackIdx)
                    )
                )
            }
        }
        return results
    }

    fun selectSubtitleTrack(choice: SubtitleTrackChoice) {
        val player = exoPlayer ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .addOverride(TrackSelectionOverride(choice.group, listOf(choice.trackIndex)))
            .build()
    }

    fun disableSubtitles() {
        val player = exoPlayer ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    /**
     * Pauses and steps backward (-1) or forward (+1) by one exact video frame (#20).
     */
    fun stepFrame(direction: Int) {
        val player = exoPlayer ?: return
        player.playWhenReady = false
        val stepMs = estimateFrameStepMs(player.videoFormat?.frameRate)
        val delta = if (direction >= 0) stepMs else -stepMs
        player.setSeekParameters(SeekParameters.EXACT)
        seekTo(player.currentPosition + delta)
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val duration = player.duration
        val clamped = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
    }

    fun seekToStart() {
        exoPlayer?.seekTo(0L)
    }

    fun currentPositionMs(): Long {
        val pos = exoPlayer?.currentPosition ?: 0L
        return pos.coerceAtLeast(0L)
    }

    fun durationMs(): Long {
        val dur = exoPlayer?.duration ?: C.TIME_UNSET
        return if (dur == C.TIME_UNSET || dur < 0L) 0L else dur
    }

    fun currentAudioRms(): Float {
        val player = exoPlayer ?: return 0f
        return if (player.isPlaying) boostProcessor.currentRmsLevel else 0f
    }

    fun setDuckMultiplier(multiplier: Float) {
        val clamped = multiplier.coerceIn(0.05f, 1.0f)
        if (kotlin.math.abs(clamped - currentDuckMultiplier) < 0.005f) return
        currentDuckMultiplier = clamped
        exoPlayer?.let { applyEffectiveVolumeAndBoost(it) }
    }

    fun setSleepFadeMultiplier(multiplier: Float) {
        val clamped = multiplier.coerceIn(0.0f, 1.0f)
        if (kotlin.math.abs(clamped - currentSleepFadeMultiplier) < 0.005f) return
        currentSleepFadeMultiplier = clamped
        exoPlayer?.let { applyEffectiveVolumeAndBoost(it) }
    }

    fun isPlayerAllocated(): Boolean = exoPlayer != null

    private fun applyEffectiveVolumeAndBoost(player: ExoPlayer) {
        val combined = (lastTargetOutputVolume * currentDuckMultiplier * currentSleepFadeMultiplier)
            .coerceIn(0f, SlotState.MAX_VOLUME)
        player.volume = combined.coerceIn(0f, 1f)
        boostProcessor.setBoostGain(VolumeBoostAudioProcessor.boostGainForVolume(combined))
    }

    fun pauseForLifecycle() {
        exoPlayer?.playWhenReady = false
    }

    fun release() {
        loadedUriString = null
        loadedSubtitleUriString = null
        audioDelayUs = 0L
        boundView?.player = null
        exoPlayer?.let { player ->
            player.removeListener(listener)
            player.release()
        }
        exoPlayer = null
    }

    private fun ensurePlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        // Custom DefaultRenderersFactory providing:
        // 1) Software decoder fallback for concurrent high-res streams
        // 2) Per-slot VolumeBoostAudioProcessor (100%–200% boost)
        // 3) Live ±ms audio-video delay offset via MediaCodecVideoRenderer.render()
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(boostProcessor))
                    .build()
            }

            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>
            ) {
                val videoRenderer = object : MediaCodecVideoRenderer(
                    context,
                    codecAdapterFactory,
                    mediaCodecSelector,
                    allowedVideoJoiningTimeMs,
                    enableDecoderFallback,
                    eventHandler,
                    eventListener,
                    MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY
                ) {
                    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
                        val delay = audioDelayUs
                        val adjustedUs = if (delay == 0L) positionUs else (positionUs + delay).coerceAtLeast(0L)
                        super.render(adjustedUs, elapsedRealtimeUs)
                    }
                }
                out.add(videoRenderer)
            }
        }.setEnableDecoderFallback(true)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        // Disabling per-player audio focus lets AudioFlinger mix all active slots simultaneously.
        val created = ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .build()

        created.trackSelectionParameters = created.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()

        created.addListener(listener)
        exoPlayer = created
        boundView?.player = created
        return created
    }

    companion object {
        private const val DEFAULT_FRAME_STEP_MS: Long = 33L
        private const val MIN_FRAME_STEP_MS: Long = 16L
        private const val MAX_FRAME_STEP_MS: Long = 100L

        fun estimateFrameStepMs(frameRate: Float?): Long {
            if (frameRate == null || frameRate == Format.NO_VALUE.toFloat() || !frameRate.isFinite() || frameRate <= 1f) {
                return DEFAULT_FRAME_STEP_MS
            }
            return (1000.0 / frameRate.toDouble()).roundToLong().coerceIn(MIN_FRAME_STEP_MS, MAX_FRAME_STEP_MS)
        }
    }
}
