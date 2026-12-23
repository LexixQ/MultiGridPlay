package dev.lexix.multigridplay.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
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
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.ui.PlayerView
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.SlotState
import dev.lexix.multigridplay.model.SubtitleMimeResolver
import java.util.Locale

data class SubtitleTrackChoice(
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
    private val onTextTracksChanged: (slotIndex: Int, hasAnyTextTracks: Boolean) -> Unit
) {
    private var exoPlayer: ExoPlayer? = null
    private var boundView: PlayerView? = null
    private var loadedUriString: String? = null
    private var loadedSubtitleUriString: String? = null
    private val boostProcessor = VolumeBoostAudioProcessor()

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

    fun applyState(state: SlotState, outputVolume: Float = state.effectiveVolume) {
        val uriStr = state.uriString
        if (uriStr.isNullOrBlank()) {
            release()
            return
        }

        val player = ensurePlayer()
        val sameVideo = loadedUriString == uriStr
        val sameSubtitle = loadedSubtitleUriString == state.externalSubtitleUri

        if (!sameVideo || !sameSubtitle) {
            val resumePositionMs = if (sameVideo) player.currentPosition.coerceAtLeast(0L) else 0L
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

            player.setMediaItem(mediaItemBuilder.build(), resumePositionMs)
            player.prepare()
        }

        val clampedOutput = outputVolume.coerceIn(0f, SlotState.MAX_VOLUME)
        player.volume = clampedOutput.coerceIn(0f, 1f)
        boostProcessor.setBoostGain(VolumeBoostAudioProcessor.boostGainForVolume(clampedOutput))
        player.repeatMode = if (state.isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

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

    fun pauseForLifecycle() {
        exoPlayer?.playWhenReady = false
    }

    fun release() {
        loadedUriString = null
        loadedSubtitleUriString = null
        boundView?.player = null
        exoPlayer?.let { player ->
            player.removeListener(listener)
            player.release()
        }
        exoPlayer = null
    }

    private fun ensurePlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        // Enable software decoder fallback and attach per-slot VolumeBoostAudioProcessor for 100%–200% boost.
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
        }.setEnableDecoderFallback(true)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        // Disabling per-player audio focus lets AudioFlinger mix all active slots simultaneously.
        val created = ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .build()

        // Keep subtitles off until explicitly enabled or loaded by the user per slot.
        created.trackSelectionParameters = created.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()

        created.addListener(listener)
        exoPlayer = created
        boundView?.player = created
        return created
    }
}
