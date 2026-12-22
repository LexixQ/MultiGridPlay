package dev.lexix.multigridplay.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.model.SlotState

@UnstableApi
class SlotPlayerHost(
    private val context: Context,
    val slotIndex: Int,
    private val onPlayingStateChanged: (slotIndex: Int, isPlaying: Boolean) -> Unit,
    private val onPlaybackError: (slotIndex: Int, message: String) -> Unit
) {
    private var exoPlayer: ExoPlayer? = null
    private var boundView: PlayerView? = null
    private var loadedUriString: String? = null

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

        override fun onPlayerError(error: PlaybackException) {
            val detail = error.errorCodeName.ifBlank {
                error.localizedMessage ?: context.getString(R.string.error_unknown)
            }
            onPlaybackError(slotIndex, detail)
        }
    }

    fun bindView(playerView: PlayerView) {
        boundView = playerView
        playerView.player = exoPlayer
    }

    fun applyState(state: SlotState) {
        val uriStr = state.uriString
        if (uriStr.isNullOrBlank()) {
            release()
            return
        }

        val player = ensurePlayer()

        if (loadedUriString != uriStr) {
            loadedUriString = uriStr
            player.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)))
            player.prepare()
        }

        player.volume = state.effectiveVolume
        player.repeatMode = if (state.isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

        if (player.playbackParameters.speed != state.speed) {
            player.playbackParameters = PlaybackParameters(state.speed)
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
        boundView?.player = null
        exoPlayer?.let { player ->
            player.removeListener(listener)
            player.release()
        }
        exoPlayer = null
    }

    private fun ensurePlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        // Enable software decoder fallback when concurrent high-res streams exceed hardware MediaCodec limits.
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        // Disabling per-player audio focus lets AudioFlinger mix all active slots simultaneously.
        val created = ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .build()

        created.addListener(listener)
        exoPlayer = created
        boundView?.player = created
        return created
    }
}
