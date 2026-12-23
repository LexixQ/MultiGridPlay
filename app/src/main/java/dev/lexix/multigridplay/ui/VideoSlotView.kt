package dev.lexix.multigridplay.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.SeekBar
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.databinding.ViewVideoSlotBinding
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SlotState

@UnstableApi
class VideoSlotView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    interface Callbacks {
        fun onPickVideo(slotIndex: Int)
        fun onToggleControls(slotIndex: Int)
        fun onTogglePlayPause(slotIndex: Int)
        fun onSeekTo(slotIndex: Int, positionMs: Long)
        fun onVolumeChanged(slotIndex: Int, volume: Float)
        fun onToggleMute(slotIndex: Int)
        fun onToggleAudioSolo(slotIndex: Int)
        fun onOpenSubtitles(slotIndex: Int)
        fun onToggleLoop(slotIndex: Int)
        fun onCycleSpeed(slotIndex: Int)
        fun onToggleResize(slotIndex: Int)
        fun onStartSwap(slotIndex: Int)
        fun onSwapTargetTapped(slotIndex: Int)
        fun onToggleSolo(slotIndex: Int)
        fun onClearSlot(slotIndex: Int)
    }

    private val binding: ViewVideoSlotBinding =
        ViewVideoSlotBinding.inflate(LayoutInflater.from(context), this)

    private var slotIndex: Int = 0
    private var callbacks: Callbacks? = null
    private var isUserSeekingPosition: Boolean = false
    private var isUpdatingVolumeProgrammatically: Boolean = false
    private var currentDurationMs: Long = 0L
    private var isInSwapMode: Boolean = false

    val playerView: PlayerView
        get() = binding.playerView

    init {
        setBackgroundResource(R.drawable.bg_slot_border)
        styleSubtitleView()
        setupListeners()
    }

    fun configure(index: Int, callbacks: Callbacks) {
        this.slotIndex = index
        this.callbacks = callbacks
        binding.txtSlotLabel.text = context.getString(R.string.slot_label_format, index + 1)
    }

    fun render(
        state: SlotState,
        isSoloMode: Boolean,
        swapSourceSlotIndex: Int?,
        audioSoloSlotIndex: Int? = null,
        syncOffsetBadge: String? = null
    ) {
        isInSwapMode = swapSourceSlotIndex != null
        val borderRes = when {
            swapSourceSlotIndex == slotIndex -> R.drawable.bg_slot_swap_source
            swapSourceSlotIndex != null -> R.drawable.bg_slot_swap_target
            else -> R.drawable.bg_slot_border
        }
        setBackgroundResource(borderRes)

        val hasMedia = state.hasMedia
        binding.emptyState.visibility = if (hasMedia) View.GONE else View.VISIBLE
        binding.playerView.visibility = if (hasMedia) View.VISIBLE else View.INVISIBLE
        binding.controlsOverlay.visibility =
            if (hasMedia && state.controlsVisible && !isInSwapMode) View.VISIBLE else View.GONE

        if (state.errorMessage != null) {
            binding.txtError.visibility = View.VISIBLE
            binding.txtError.text = context.getString(R.string.error_playback_prefix, state.errorMessage)
        } else {
            binding.txtError.visibility = View.GONE
        }

        if (!hasMedia) return

        binding.txtTitle.text = if (syncOffsetBadge != null) {
            "[$syncOffsetBadge] ${state.displayName}"
        } else {
            state.displayName
        }

        val isThisAudioSolo = audioSoloSlotIndex == slotIndex
        val silencedByOtherAudioSolo = audioSoloSlotIndex != null && !isThisAudioSolo

        binding.btnAudioSolo.visibility = if (isSoloMode) View.GONE else View.VISIBLE
        tintIcon(
            binding.btnAudioSolo,
            if (isThisAudioSolo) R.color.accent_red else R.color.text_primary
        )

        binding.btnSwap.visibility = if (isSoloMode) View.GONE else View.VISIBLE
        binding.playerView.resizeMode = if (state.isZoomFill) {
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        } else {
            AspectRatioFrameLayout.RESIZE_MODE_FIT
        }

        binding.btnPlayPause.setImageResource(
            if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        )

        val selfMuted = state.isMuted || state.volume == 0f
        val effectivelyMuted = selfMuted || silencedByOtherAudioSolo
        binding.btnMute.setImageResource(
            if (effectivelyMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on
        )
        val muteIconColor = when {
            selfMuted -> R.color.accent_red
            silencedByOtherAudioSolo -> R.color.text_secondary
            state.isBoosted -> R.color.accent_boost
            else -> R.color.text_primary
        }
        tintIcon(binding.btnMute, muteIconColor)

        val displayedPercent = if (silencedByOtherAudioSolo) 0 else state.volumePercent
        if (binding.seekVolume.progress != displayedPercent) {
            isUpdatingVolumeProgrammatically = true
            binding.seekVolume.progress = displayedPercent
            isUpdatingVolumeProgrammatically = false
        }

        val isBoostDisplayed = !silencedByOtherAudioSolo && state.isBoosted
        val volumeBarColor = ContextCompat.getColor(
            context,
            if (isBoostDisplayed) R.color.accent_boost else R.color.text_primary
        )
        binding.seekVolume.progressTintList = ColorStateList.valueOf(volumeBarColor)
        binding.seekVolume.thumbTintList = ColorStateList.valueOf(volumeBarColor)

        binding.txtVolumePercent.text = context.getString(R.string.volume_percent_format, displayedPercent)
        binding.txtVolumePercent.setTextColor(
            ContextCompat.getColor(
                context,
                if (isBoostDisplayed) R.color.accent_boost else R.color.text_secondary
            )
        )

        val subtitleColor = when {
            state.subtitlesEnabled -> R.color.accent_red
            state.hasExternalSubtitle || state.hasEmbeddedSubtitles -> R.color.text_primary
            else -> R.color.text_secondary
        }
        tintIcon(binding.btnSubtitles, subtitleColor)

        tintIcon(
            binding.btnLoop,
            if (state.isLooping) R.color.accent_red else R.color.text_secondary
        )

        binding.btnSpeed.text = SlotState.formatSpeed(state.speed)
        binding.btnSpeed.setTextColor(
            ContextCompat.getColor(
                context,
                if (state.speed != 1.0f) R.color.accent_red else R.color.text_primary
            )
        )

        tintIcon(
            binding.btnResize,
            if (state.isZoomFill) R.color.accent_red else R.color.text_secondary
        )

        binding.btnSolo.setImageResource(
            if (isSoloMode) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen
        )
    }

    fun updateTimeline(positionMs: Long, durationMs: Long) {
        currentDurationMs = durationMs
        if (isUserSeekingPosition) return

        val progress = if (durationMs > 0L) {
            ((positionMs.coerceIn(0L, durationMs) * 1000L) / durationMs).toInt().coerceIn(0, 1000)
        } else {
            0
        }
        binding.seekPosition.progress = progress
        binding.txtTime.text = context.getString(
            R.string.timeline_format,
            MultiPlayerState.formatTimeMs(positionMs),
            MultiPlayerState.formatTimeMs(durationMs)
        )
    }

    private fun styleSubtitleView() {
        binding.playerView.subtitleView?.apply {
            setApplyEmbeddedStyles(true)
            setApplyEmbeddedFontSizes(false)
            setFractionalTextSize(0.06f)
            setStyle(
                CaptionStyleCompat(
                    Color.WHITE,
                    Color.argb(170, 0, 0, 0),
                    Color.TRANSPARENT,
                    CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                    Color.BLACK,
                    null
                )
            )
        }
    }

    private fun setupListeners() {
        val emptyClick = OnClickListener {
            if (isInSwapMode) {
                callbacks?.onSwapTargetTapped(slotIndex)
            } else {
                callbacks?.onPickVideo(slotIndex)
            }
        }
        binding.btnPickEmpty.setOnClickListener(emptyClick)
        binding.emptyState.setOnClickListener(emptyClick)

        val videoSurfaceClick = OnClickListener {
            if (isInSwapMode) {
                callbacks?.onSwapTargetTapped(slotIndex)
            } else {
                callbacks?.onToggleControls(slotIndex)
            }
        }
        binding.playerView.setOnClickListener(videoSurfaceClick)
        binding.controlsOverlay.setOnClickListener(videoSurfaceClick)
        setOnClickListener {
            if (isInSwapMode) {
                callbacks?.onSwapTargetTapped(slotIndex)
            }
        }

        val longPressSwap = OnLongClickListener {
            callbacks?.onStartSwap(slotIndex)
            true
        }
        setOnLongClickListener(longPressSwap)
        binding.playerView.setOnLongClickListener(longPressSwap)
        binding.controlsOverlay.setOnLongClickListener(longPressSwap)
        binding.emptyState.setOnLongClickListener(longPressSwap)
        binding.btnPickEmpty.setOnLongClickListener(longPressSwap)

        binding.overlayTop.setOnClickListener { /* consume click so controls stay visible */ }
        binding.overlayBottom.setOnClickListener { /* consume click so controls stay visible */ }

        binding.btnPlayPause.setOnClickListener {
            callbacks?.onTogglePlayPause(slotIndex)
        }
        binding.btnMute.setOnClickListener {
            callbacks?.onToggleMute(slotIndex)
        }
        binding.btnAudioSolo.setOnClickListener {
            callbacks?.onToggleAudioSolo(slotIndex)
        }
        binding.btnSubtitles.setOnClickListener {
            callbacks?.onOpenSubtitles(slotIndex)
        }
        binding.btnLoop.setOnClickListener {
            callbacks?.onToggleLoop(slotIndex)
        }
        binding.btnSpeed.setOnClickListener {
            callbacks?.onCycleSpeed(slotIndex)
        }
        binding.btnResize.setOnClickListener {
            callbacks?.onToggleResize(slotIndex)
        }
        binding.btnSwap.setOnClickListener {
            callbacks?.onStartSwap(slotIndex)
        }
        binding.btnSolo.setOnClickListener {
            callbacks?.onToggleSolo(slotIndex)
        }
        binding.btnReplace.setOnClickListener {
            callbacks?.onPickVideo(slotIndex)
        }
        binding.btnClear.setOnClickListener {
            callbacks?.onClearSlot(slotIndex)
        }

        binding.seekPosition.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && currentDurationMs > 0L) {
                    val previewMs = (currentDurationMs * progress) / 1000L
                    binding.txtTime.text = context.getString(
                        R.string.timeline_format,
                        MultiPlayerState.formatTimeMs(previewMs),
                        MultiPlayerState.formatTimeMs(currentDurationMs)
                    )
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isUserSeekingPosition = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isUserSeekingPosition = false
                val progress = seekBar?.progress ?: 0
                if (currentDurationMs > 0L) {
                    val targetMs = (currentDurationMs * progress) / 1000L
                    callbacks?.onSeekTo(slotIndex, targetMs)
                }
            }
        })

        binding.seekVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && !isUpdatingVolumeProgrammatically) {
                    // Gentle magnetic detent around 100% makes landing on unity gain effortless.
                    val snapped = if (progress in 97..103) 100 else progress
                    if (snapped != progress) {
                        isUpdatingVolumeProgrammatically = true
                        seekBar?.progress = snapped
                        isUpdatingVolumeProgrammatically = false
                    }
                    callbacks?.onVolumeChanged(slotIndex, snapped / 100f)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
    }

    private fun tintIcon(view: android.widget.ImageView, colorRes: Int) {
        ImageViewCompat.setImageTintList(
            view,
            ColorStateList.valueOf(ContextCompat.getColor(context, colorRes))
        )
    }
}
