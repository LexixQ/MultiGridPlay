package dev.lexix.multigridplay.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ScaleGestureDetector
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
import dev.lexix.multigridplay.model.AccentTheme
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SlotState
import dev.lexix.multigridplay.model.VideoTransformState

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
        fun onRelativeSeek(slotIndex: Int, deltaMs: Long)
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
        fun onStepFrame(slotIndex: Int, direction: Int)
        fun onCycleAbLoop(slotIndex: Int)
        fun onRotate90(slotIndex: Int)
        fun onToggleFlipH(slotIndex: Int)
        fun onToggleFlipV(slotIndex: Int)
        fun onTransformChanged(slotIndex: Int, transform: VideoTransformState)
        fun onResetTransform(slotIndex: Int)
        fun onOpenAudioTune(slotIndex: Int)
        fun onOpenPlaylist(slotIndex: Int)
    }

    private val binding: ViewVideoSlotBinding =
        ViewVideoSlotBinding.inflate(LayoutInflater.from(context), this)

    private var slotIndex: Int = 0
    private var callbacks: Callbacks? = null
    private var isUserSeekingPosition: Boolean = false
    private var isUpdatingVolumeProgrammatically: Boolean = false
    private var currentDurationMs: Long = 0L
    private var isInSwapMode: Boolean = false
    private var hasLoadedMedia: Boolean = false
    private var currentTransform: VideoTransformState = VideoTransformState()
    private var doubleTapSeekSec: Int = 5
    private var wipeClipFraction: Float? = null
    private var activeAccentTheme: AccentTheme = AccentTheme.NOTHING_RED

    private val hideHudRunnable = Runnable {
        binding.txtGestureHud.visibility = View.GONE
    }

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!hasLoadedMedia || isInSwapMode) return false
                val nextScale = currentTransform.zoomScale * detector.scaleFactor
                currentTransform = currentTransform.withZoomAndPan(
                    rawScale = nextScale,
                    rawPanX = currentTransform.panX,
                    rawPanY = currentTransform.panY,
                    viewWidth = width.toFloat(),
                    viewHeight = height.toFloat()
                )
                applyVideoTransform(currentTransform)
                callbacks?.onTransformChanged(slotIndex, currentTransform)
                showGestureHud(currentTransform.formatZoomLabel(), Gravity.CENTER)
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (isInSwapMode) {
                    callbacks?.onSwapTargetTapped(slotIndex)
                } else if (hasLoadedMedia) {
                    callbacks?.onToggleControls(slotIndex)
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (isInSwapMode || !hasLoadedMedia) return false
                val fracX = e.x / width.coerceAtLeast(1).toFloat()
                when {
                    fracX < 0.35f -> {
                        callbacks?.onRelativeSeek(slotIndex, -doubleTapSeekSec * 1_000L)
                        showGestureHud(
                            context.getString(R.string.gesture_seek_format, "-", doubleTapSeekSec),
                            Gravity.CENTER_VERTICAL or Gravity.START
                        )
                    }
                    fracX > 0.65f -> {
                        callbacks?.onRelativeSeek(slotIndex, doubleTapSeekSec * 1_000L)
                        showGestureHud(
                            context.getString(R.string.gesture_seek_format, "+", doubleTapSeekSec),
                            Gravity.CENTER_VERTICAL or Gravity.END
                        )
                    }
                    else -> {
                        if (currentTransform.isZoomed) {
                            currentTransform = currentTransform.resetZoomAndPan()
                            applyVideoTransform(currentTransform)
                            callbacks?.onTransformChanged(slotIndex, currentTransform)
                            showGestureHud(currentTransform.formatZoomLabel(), Gravity.CENTER)
                        } else {
                            callbacks?.onTogglePlayPause(slotIndex)
                        }
                    }
                }
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                if (!hasLoadedMedia || isInSwapMode || scaleDetector.isInProgress || !currentTransform.isZoomed) {
                    return false
                }
                currentTransform = currentTransform.withZoomAndPan(
                    rawScale = currentTransform.zoomScale,
                    rawPanX = currentTransform.panX - distanceX,
                    rawPanY = currentTransform.panY - distanceY,
                    viewWidth = width.toFloat(),
                    viewHeight = height.toFloat()
                )
                applyVideoTransform(currentTransform)
                callbacks?.onTransformChanged(slotIndex, currentTransform)
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (!scaleDetector.isInProgress) {
                    callbacks?.onStartSwap(slotIndex)
                }
            }
        }
    )

    val playerView: PlayerView
        get() = binding.playerView

    init {
        clipChildren = true
        clipToPadding = true
        binding.playerView.clipChildren = true
        setBackgroundResource(R.drawable.bg_slot_border)
        styleSubtitleView()
        setupListeners()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (hasLoadedMedia) {
            applyVideoTransform(currentTransform)
        }
        applyWipeClipBounds()
    }

    fun applyPreferences(doubleTapSec: Int, subtitleFontFraction: Float, accentTheme: AccentTheme) {
        doubleTapSeekSec = doubleTapSec.coerceIn(3, 30)
        activeAccentTheme = accentTheme
        binding.playerView.subtitleView?.setFractionalTextSize(subtitleFontFraction)
        val accentColor = ThemeAccentHelper.resolveAccentColor(context, accentTheme)
        binding.seekPosition.progressTintList = ColorStateList.valueOf(accentColor)
    }

    fun setWipeClipFraction(fraction: Float?) {
        wipeClipFraction = fraction?.coerceIn(0f, 1f)
        applyWipeClipBounds()
    }

    private fun applyWipeClipBounds() {
        val frac = wipeClipFraction
        if (frac == null || width <= 0 || height <= 0) {
            clipBounds = null
        } else {
            val cutX = (width * frac).toInt().coerceIn(0, width)
            clipBounds = Rect(cutX, 0, width, height)
        }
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
        hasLoadedMedia = state.hasMedia
        currentTransform = state.transform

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

        if (!hasMedia) {
            applyVideoTransform(VideoTransformState())
            return
        }

        val badges = buildList {
            if (syncOffsetBadge != null) add(syncOffsetBadge)
            if (state.hasPlaylist) add("${state.playlistIndex + 1}/${state.playlist.size}")
            SlotState.formatStereoPanBadge(state.stereoPan)?.let { add(it) }
            if (state.audioDelayMs != 0L) add(SlotState.formatAudioDelayMs(state.audioDelayMs))
        }
        binding.txtTitle.text = if (badges.isNotEmpty()) {
            "[${badges.joinToString(" • ")}] ${state.displayName}"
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
        applyVideoTransform(state.transform)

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

        // Tools row highlights (#7, #8, #15, #20, #21, #26)
        when {
            state.hasAbLoop -> {
                binding.btnAbLoop.setText(R.string.ab_loop_label)
                binding.btnAbLoop.setBackgroundResource(R.drawable.bg_pill_active)
            }
            state.hasAbStartOnly -> {
                binding.btnAbLoop.setText(R.string.ab_loop_a_label)
                binding.btnAbLoop.setBackgroundResource(R.drawable.bg_pill_active)
            }
            else -> {
                binding.btnAbLoop.setText(R.string.ab_loop_label)
                binding.btnAbLoop.setBackgroundResource(R.drawable.bg_pill_inactive)
            }
        }

        binding.btnRotate.setBackgroundResource(
            if (state.transform.rotationDegrees != 0) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnFlipH.setBackgroundResource(
            if (state.transform.flipHorizontal) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnFlipV.setBackgroundResource(
            if (state.transform.flipVertical) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnResetZoom.visibility = if (state.transform.isTransformed) View.VISIBLE else View.GONE
        binding.btnResetZoom.text = if (state.transform.isZoomed) {
            state.transform.formatZoomLabel()
        } else {
            context.getString(R.string.reset_zoom_label)
        }
        binding.btnAudioTune.setBackgroundResource(
            if (state.audioDelayMs != 0L || state.isStereoPanned) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnPlaylist.setBackgroundResource(
            if (state.hasPlaylist) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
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

    private fun applyVideoTransform(transform: VideoTransformState) {
        val surface = binding.playerView.videoSurfaceView ?: return
        val sw = surface.width
        val sh = surface.height
        if (sw > 0 && sh > 0) {
            surface.pivotX = sw / 2f
            surface.pivotY = sh / 2f
        }
        val rotFit = if ((transform.rotationDegrees == 90 || transform.rotationDegrees == 270) && sw > 0 && sh > 0 && width > 0 && height > 0) {
            minOf(width.toFloat() / sh.toFloat(), height.toFloat() / sw.toFloat()).coerceIn(0.25f, 4f)
        } else {
            1f
        }
        val signX = if (transform.flipHorizontal) -1f else 1f
        val signY = if (transform.flipVertical) -1f else 1f
        surface.rotation = transform.rotationDegrees.toFloat()
        surface.scaleX = signX * transform.zoomScale * rotFit
        surface.scaleY = signY * transform.zoomScale * rotFit
        surface.translationX = transform.panX
        surface.translationY = transform.panY
    }

    private fun showGestureHud(label: String, gravity: Int) {
        val lp = binding.txtGestureHud.layoutParams as FrameLayout.LayoutParams
        lp.gravity = gravity
        val marginPx = (20 * resources.displayMetrics.density).toInt()
        lp.marginStart = if (gravity and Gravity.START == Gravity.START) marginPx else 0
        lp.marginEnd = if (gravity and Gravity.END == Gravity.END) marginPx else 0
        binding.txtGestureHud.layoutParams = lp
        binding.txtGestureHud.text = label
        binding.txtGestureHud.visibility = View.VISIBLE
        removeCallbacks(hideHudRunnable)
        postDelayed(hideHudRunnable, HUD_HIDE_DELAY_MS)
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

    @SuppressLint("ClickableViewAccessibility")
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

        val longPressSwap = OnLongClickListener {
            callbacks?.onStartSwap(slotIndex)
            true
        }
        binding.emptyState.setOnLongClickListener(longPressSwap)
        binding.btnPickEmpty.setOnLongClickListener(longPressSwap)

        val surfaceTouchListener = OnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)
            true
        }
        binding.playerView.setOnTouchListener(surfaceTouchListener)
        binding.controlsOverlay.setOnTouchListener(surfaceTouchListener)

        binding.overlayTop.setOnClickListener { /* consume click */ }
        binding.overlayBottom.setOnClickListener { /* consume click */ }

        binding.btnPlayPause.setOnClickListener { callbacks?.onTogglePlayPause(slotIndex) }
        binding.btnMute.setOnClickListener { callbacks?.onToggleMute(slotIndex) }
        binding.btnAudioSolo.setOnClickListener { callbacks?.onToggleAudioSolo(slotIndex) }
        binding.btnSubtitles.setOnClickListener { callbacks?.onOpenSubtitles(slotIndex) }
        binding.btnLoop.setOnClickListener { callbacks?.onToggleLoop(slotIndex) }
        binding.btnSpeed.setOnClickListener { callbacks?.onCycleSpeed(slotIndex) }
        binding.btnResize.setOnClickListener { callbacks?.onToggleResize(slotIndex) }
        binding.btnSwap.setOnClickListener { callbacks?.onStartSwap(slotIndex) }
        binding.btnSolo.setOnClickListener { callbacks?.onToggleSolo(slotIndex) }
        binding.btnReplace.setOnClickListener { callbacks?.onPickVideo(slotIndex) }
        binding.btnClear.setOnClickListener { callbacks?.onClearSlot(slotIndex) }

        binding.btnFramePrev.setOnClickListener { callbacks?.onStepFrame(slotIndex, -1) }
        binding.btnFrameNext.setOnClickListener { callbacks?.onStepFrame(slotIndex, +1) }
        binding.btnAbLoop.setOnClickListener { callbacks?.onCycleAbLoop(slotIndex) }
        binding.btnRotate.setOnClickListener { callbacks?.onRotate90(slotIndex) }
        binding.btnFlipH.setOnClickListener { callbacks?.onToggleFlipH(slotIndex) }
        binding.btnFlipV.setOnClickListener { callbacks?.onToggleFlipV(slotIndex) }
        binding.btnResetZoom.setOnClickListener { callbacks?.onResetTransform(slotIndex) }
        binding.btnAudioTune.setOnClickListener { callbacks?.onOpenAudioTune(slotIndex) }
        binding.btnPlaylist.setOnClickListener { callbacks?.onOpenPlaylist(slotIndex) }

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

    companion object {
        private const val DOUBLE_TAP_SEEK_MS: Long = 5_000L
        private const val HUD_HIDE_DELAY_MS: Long = 650L
    }
}
