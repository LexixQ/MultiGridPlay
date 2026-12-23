package dev.lexix.multigridplay.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.session.MediaSession
import android.media.session.PlaybackState
import androidx.core.content.ContextCompat

/**
 * Opt-in headset disconnect auto-pause (ACTION_AUDIO_BECOMING_NOISY) and
 * hardware media button / lockscreen control handler via platform MediaSession (#36).
 */
class MediaButtonController(
    private val context: Context,
    private val onHeadsetDisconnected: () -> Unit,
    private val onPlayAll: () -> Unit,
    private val onPauseAll: () -> Unit,
    private val onJumpForward: () -> Unit,
    private val onJumpBackward: () -> Unit
) {
    private var noisyReceiverRegistered: Boolean = false
    private var mediaSession: MediaSession? = null
    private var isHeadsetPauseEnabled: Boolean = true
    private var isMediaButtonsEnabled: Boolean = true

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && isHeadsetPauseEnabled) {
                onHeadsetDisconnected()
            }
        }
    }

    fun applyPreferences(pauseOnHeadsetDisconnect: Boolean, mediaButtonsEnabled: Boolean) {
        isHeadsetPauseEnabled = pauseOnHeadsetDisconnect
        isMediaButtonsEnabled = mediaButtonsEnabled

        if (pauseOnHeadsetDisconnect && !noisyReceiverRegistered) {
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    noisyReceiver,
                    IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                noisyReceiverRegistered = true
            }
        } else if (!pauseOnHeadsetDisconnect && noisyReceiverRegistered) {
            unregisterNoisyReceiver()
        }

        if (mediaButtonsEnabled && mediaSession == null) {
            createMediaSession()
        } else if (!mediaButtonsEnabled && mediaSession != null) {
            releaseMediaSession()
        }
    }

    fun updatePlaybackState(isAnyPlaying: Boolean) {
        val session = mediaSession ?: return
        val stateCode = if (isAnyPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_FAST_FORWARD or
            PlaybackState.ACTION_REWIND
        val pbState = PlaybackState.Builder()
            .setActions(actions)
            .setState(stateCode, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1.0f)
            .build()
        session.setPlaybackState(pbState)
        session.isActive = isMediaButtonsEnabled
    }

    fun release() {
        unregisterNoisyReceiver()
        releaseMediaSession()
    }

    private fun createMediaSession() {
        val session = MediaSession(context, "MultiGridPlaySession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = onPlayAll()
                override fun onPause() = onPauseAll()
                override fun onFastForward() = onJumpForward()
                override fun onRewind() = onJumpBackward()
            })
            isActive = true
        }
        mediaSession = session
    }

    private fun releaseMediaSession() {
        mediaSession?.let {
            runCatching {
                it.isActive = false
                it.release()
            }
        }
        mediaSession = null
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { context.unregisterReceiver(noisyReceiver) }
        noisyReceiverRegistered = false
    }
}
