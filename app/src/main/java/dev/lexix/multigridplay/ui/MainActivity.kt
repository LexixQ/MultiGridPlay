package dev.lexix.multigridplay.ui

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintSet
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.databinding.ActivityMainBinding
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.player.SlotPlayerHost

@UnstableApi
class MainActivity : AppCompatActivity(), VideoSlotView.Callbacks {

    private enum class DividerAxis {
        H_PRIMARY,
        H_SECONDARY,
        V_PRIMARY,
        V_SECONDARY
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var slotViews: List<VideoSlotView>
    private lateinit var playerHosts: MutableList<SlotPlayerHost>

    private var state: MultiPlayerState = MultiPlayerState()
    private var pendingSinglePickSlot: Int = 0
    private var pendingSubtitlePickSlot: Int = 0
    private var isLaunchingPicker: Boolean = false
    private var resumeSlotsAfterPicker: Set<Int> = emptySet()

    private val uiHandler = Handler(Looper.getMainLooper())
    private val timelineTicker = object : Runnable {
        override fun run() {
            updateVisibleTimelines()
            uiHandler.postDelayed(this, TIMELINE_TICK_MS)
        }
    }

    private val openSingleDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uri != null) {
                val displayName = resolveDisplayName(uri)
                updateState(state.assignSingle(pendingSinglePickSlot, uri.toString(), displayName))
            }
        }

    private val openMultipleDocumentsLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uris.isNotEmpty()) {
                val items = uris.take(MultiPlayerState.MAX_SLOTS).map { uri ->
                    uri.toString() to resolveDisplayName(uri)
                }
                val preferHorizontal = isLandscape()
                updateState(state.assignMultiple(items, preferHorizontal = preferHorizontal))
            }
        }

    private val openSubtitleDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uri != null) {
                val displayName = resolveDisplayName(uri)
                updateState(state.setExternalSubtitle(pendingSubtitlePickSlot, uri.toString(), displayName))
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBarInsets()

        slotViews = listOf(binding.slot0, binding.slot1, binding.slot2, binding.slot3)
        playerHosts = MutableList(MultiPlayerState.MAX_SLOTS) { index ->
            SlotPlayerHost(
                context = this,
                slotIndex = index,
                onPlayingStateChanged = { slotIdx, isPlaying ->
                    handlePlayerPlayingStateChanged(slotIdx, isPlaying)
                },
                onPlaybackError = { slotIdx, message ->
                    updateState(state.setError(slotIdx, message))
                },
                onTextTracksChanged = { slotIdx, hasText ->
                    handleTextTracksChanged(slotIdx, hasText)
                }
            )
        }

        slotViews.forEachIndexed { index, slotView ->
            slotView.configure(index, this)
            playerHosts[index].bindView(slotView.playerView)
        }

        setupTopBarListeners()
        setupDividerDragListeners()
        setupBackNavigation()

        val initialMode = if (isLandscape()) LayoutMode.DUAL_HORIZONTAL else LayoutMode.DUAL_VERTICAL
        state = state.withLayoutMode(initialMode)
        applyGridConstraints()
        applyGuidelineRatios()
        updateState(state)
    }

    override fun onStart() {
        super.onStart()
        uiHandler.removeCallbacks(timelineTicker)
        uiHandler.post(timelineTicker)
    }

    override fun onStop() {
        super.onStop()
        uiHandler.removeCallbacks(timelineTicker)

        if (isLaunchingPicker) {
            resumeSlotsAfterPicker = state.visibleSlotIndices()
                .filter { state.slots[it].hasMedia && state.slots[it].isPlaying }
                .toSet()
            playerHosts.forEach { it.pauseForLifecycle() }
        } else {
            resumeSlotsAfterPicker = emptySet()
            if (state.hasAnyVisiblePlaying()) {
                updateState(state.setAllVisiblePlaying(false))
            } else {
                playerHosts.forEach { it.pauseForLifecycle() }
            }
        }
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(timelineTicker)
        playerHosts.forEach { it.release() }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        val adapted = state.adaptOrientation(landscape)
        if (adapted != state) {
            updateState(adapted)
        }
    }

    // region VideoSlotView.Callbacks
    override fun onPickVideo(slotIndex: Int) {
        pendingSinglePickSlot = slotIndex
        isLaunchingPicker = true
        openSingleDocumentLauncher.launch(arrayOf("video/*"))
    }

    override fun onToggleControls(slotIndex: Int) {
        updateState(state.toggleControls(slotIndex))
    }

    override fun onTogglePlayPause(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        updateState(state.setPlaying(slotIndex, !slot.isPlaying))
    }

    override fun onSeekTo(slotIndex: Int, positionMs: Long) {
        playerHosts.getOrNull(slotIndex)?.seekTo(positionMs)
        updateVisibleTimelines()
    }

    override fun onVolumeChanged(slotIndex: Int, volume: Float) {
        updateState(state.setVolume(slotIndex, volume))
    }

    override fun onToggleMute(slotIndex: Int) {
        updateState(state.toggleMute(slotIndex))
    }

    override fun onOpenSubtitles(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        if (!slot.hasMedia) return

        val host = playerHosts[slotIndex]
        val tracks = host.getAvailableSubtitleTracks()

        val labels = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()

        val offLabel = if (!slot.subtitlesEnabled) "✓ ${getString(R.string.subtitles_off)}" else getString(R.string.subtitles_off)
        labels.add(offLabel)
        actions.add {
            host.disableSubtitles()
            updateState(state.setSubtitlesEnabled(slotIndex, false))
        }

        tracks.forEach { track ->
            val prefix = if (slot.subtitlesEnabled && track.isSelected) "✓ " else ""
            val isExternalMatch = slot.hasExternalSubtitle && track.label == slot.externalSubtitleName
            val text = if (isExternalMatch) {
                "$prefix${getString(R.string.subtitles_external_format, track.label)}"
            } else {
                "$prefix${getString(R.string.subtitles_embedded_format, track.label)}"
            }
            labels.add(text)
            actions.add {
                host.selectSubtitleTrack(track)
                updateState(state.setSubtitlesEnabled(slotIndex, true))
            }
        }

        labels.add(getString(R.string.subtitles_load_external))
        actions.add {
            pendingSubtitlePickSlot = slotIndex
            isLaunchingPicker = true
            openSubtitleDocumentLauncher.launch(arrayOf("*/*"))
        }

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.subtitles_dialog_title, slotIndex + 1))
            .setItems(labels.toTypedArray()) { _, which ->
                actions.getOrNull(which)?.invoke()
            }
            .show()
    }

    override fun onToggleLoop(slotIndex: Int) {
        updateState(state.toggleLoop(slotIndex))
    }

    override fun onCycleSpeed(slotIndex: Int) {
        updateState(state.cycleSpeed(slotIndex))
    }

    override fun onToggleResize(slotIndex: Int) {
        updateState(state.toggleResize(slotIndex))
    }

    override fun onStartSwap(slotIndex: Int) {
        updateState(state.startSwap(slotIndex))
    }

    override fun onSwapTargetTapped(slotIndex: Int) {
        val source = state.swapSourceSlotIndex ?: return
        if (source == slotIndex) {
            updateState(state.cancelSwap())
            return
        }
        performZeroReloadSwap(source, slotIndex)
    }

    override fun onToggleSolo(slotIndex: Int) {
        updateState(state.toggleSolo(slotIndex))
    }

    override fun onClearSlot(slotIndex: Int) {
        updateState(state.clearSlot(slotIndex))
    }
    // endregion

    private fun performZeroReloadSwap(firstIndex: Int, secondIndex: Int) {
        val hostA = playerHosts[firstIndex]
        val hostB = playerHosts[secondIndex]

        hostA.detachView()
        hostB.detachView()

        playerHosts[firstIndex] = hostB
        playerHosts[secondIndex] = hostA
        hostB.slotIndex = firstIndex
        hostA.slotIndex = secondIndex

        hostB.bindView(slotViews[firstIndex].playerView)
        hostA.bindView(slotViews[secondIndex].playerView)

        updateState(state.swapSlots(firstIndex, secondIndex))
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    state.swapSourceSlotIndex != null -> updateState(state.cancelSwap())
                    state.isImmersive -> updateState(state.withImmersive(false))
                    state.soloSlotIndex != null -> updateState(state.exitSolo())
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    private fun setupTopBarListeners() {
        binding.btnLayout1.setOnClickListener {
            updateState(state.withLayoutMode(LayoutMode.SINGLE))
        }
        binding.btnLayout2.setOnClickListener {
            val mode = if (isLandscape()) LayoutMode.DUAL_HORIZONTAL else LayoutMode.DUAL_VERTICAL
            updateState(state.withLayoutMode(mode))
        }
        binding.btnLayout3.setOnClickListener {
            val mode = if (isLandscape()) LayoutMode.TRIPLE_HORIZONTAL else LayoutMode.TRIPLE_VERTICAL
            updateState(state.withLayoutMode(mode))
        }
        binding.btnLayout4.setOnClickListener {
            updateState(state.withLayoutMode(LayoutMode.QUAD))
        }
        binding.btnFlipLayout.setOnClickListener {
            updateState(state.cycleLayoutVariant(preferHorizontal = isLandscape()))
        }
        binding.btnExitSolo.setOnClickListener {
            updateState(state.exitSolo())
        }
        binding.btnPickMulti.setOnClickListener {
            isLaunchingPicker = true
            openMultipleDocumentsLauncher.launch(arrayOf("video/*"))
        }
        binding.btnPlayAll.setOnClickListener {
            updateState(state.setAllVisiblePlaying(true))
        }
        binding.btnPauseAll.setOnClickListener {
            updateState(state.setAllVisiblePlaying(false))
        }
        binding.btnSyncAll.setOnClickListener {
            state.visibleSlotIndices().forEach { idx ->
                if (state.slots[idx].hasMedia) {
                    playerHosts[idx].seekToStart()
                }
            }
            updateState(state.setAllVisiblePlaying(true))
            updateVisibleTimelines()
        }
        binding.btnImmersive.setOnClickListener {
            updateState(state.withImmersive(true))
        }
        binding.btnRestoreBar.setOnClickListener {
            updateState(state.withImmersive(false))
        }
        binding.swapBanner.setOnClickListener {
            updateState(state.cancelSwap())
        }
        binding.btnPrivacy.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.privacy_title)
                .setMessage(R.string.privacy_body)
                .setPositiveButton(R.string.ok, null)
                .show()
        }
    }

    private fun setupDividerDragListeners() {
        attachDividerDrag(binding.dividerH1, binding.pillH1, DividerAxis.H_PRIMARY)
        attachDividerDrag(binding.dividerH2, binding.pillH2, DividerAxis.H_SECONDARY)
        attachDividerDrag(binding.dividerV1, binding.pillV1, DividerAxis.V_PRIMARY)
        attachDividerDrag(binding.dividerV2, binding.pillV2, DividerAxis.V_SECONDARY)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDividerDrag(handle: View, pill: View, axis: DividerAxis) {
        var lastTapMs = 0L
        var moved = false
        var downX = 0f
        var downY = 0f
        val containerLoc = IntArray(2)

        handle.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    moved = false
                    downX = event.rawX
                    downY = event.rawY
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    pill.setBackgroundResource(R.drawable.bg_divider_pill_active)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!moved && (kotlin.math.abs(event.rawX - downX) > 6f || kotlin.math.abs(event.rawY - downY) > 6f)) {
                        moved = true
                    }
                    binding.slotContainer.getLocationOnScreen(containerLoc)
                    val isHorizontalBar = axis == DividerAxis.H_PRIMARY || axis == DividerAxis.H_SECONDARY
                    val rawRatio = if (isHorizontalBar) {
                        val h = binding.slotContainer.height.coerceAtLeast(1)
                        (event.rawY - containerLoc[1]) / h.toFloat()
                    } else {
                        val w = binding.slotContainer.width.coerceAtLeast(1)
                        (event.rawX - containerLoc[0]) / w.toFloat()
                    }
                    applyDividerDragRatio(axis, rawRatio)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pill.setBackgroundResource(R.drawable.bg_divider_pill)
                    if (!moved && event.actionMasked == MotionEvent.ACTION_UP) {
                        val now = SystemClock.uptimeMillis()
                        if (now - lastTapMs <= DOUBLE_TAP_RESET_MS) {
                            lastTapMs = 0L
                            updateState(state.resetSplitRatiosForCurrentMode())
                        } else {
                            lastTapMs = now
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun applyDividerDragRatio(axis: DividerAxis, rawRatio: Float) {
        val current = state.splitRatios
        val updated = when (state.layoutMode) {
            LayoutMode.DUAL_VERTICAL, LayoutMode.DUAL_HORIZONTAL ->
                current.withDualRatio(rawRatio)
            LayoutMode.TRIPLE_VERTICAL -> when (axis) {
                DividerAxis.H_PRIMARY -> current.withTripleFirstRatio(rawRatio)
                DividerAxis.H_SECONDARY -> current.withTripleSecondRatio(rawRatio)
                else -> current
            }
            LayoutMode.TRIPLE_HORIZONTAL -> when (axis) {
                DividerAxis.V_PRIMARY -> current.withTripleFirstRatio(rawRatio)
                DividerAxis.V_SECONDARY -> current.withTripleSecondRatio(rawRatio)
                else -> current
            }
            LayoutMode.TRIPLE_FOCUS_TOP -> when (axis) {
                DividerAxis.H_PRIMARY -> current.withFocusMainRatio(rawRatio)
                DividerAxis.V_PRIMARY -> current.withFocusSubRatio(rawRatio)
                else -> current
            }
            LayoutMode.TRIPLE_FOCUS_LEFT -> when (axis) {
                DividerAxis.V_PRIMARY -> current.withFocusMainRatio(rawRatio)
                DividerAxis.H_PRIMARY -> current.withFocusSubRatio(rawRatio)
                else -> current
            }
            LayoutMode.QUAD -> when (axis) {
                DividerAxis.H_PRIMARY -> current.withQuadRowRatio(rawRatio)
                DividerAxis.V_PRIMARY -> current.withQuadColRatio(rawRatio)
                else -> current
            }
            LayoutMode.QUAD_FOCUS_TOP -> current.withFocusMainRatio(rawRatio)
            LayoutMode.QUAD_FOCUS_LEFT -> current.withFocusMainRatio(rawRatio)
            LayoutMode.SINGLE -> current
        }

        if (updated != current) {
            state = state.withSplitRatios(updated)
            applyGuidelineRatios()
        }
    }

    private fun restorePickerPausedSlots() {
        if (resumeSlotsAfterPicker.isEmpty()) return
        var next = state
        resumeSlotsAfterPicker.forEach { idx ->
            if (next.slots[idx].hasMedia) {
                next = next.setPlaying(idx, true)
            }
        }
        resumeSlotsAfterPicker = emptySet()
        updateState(next)
    }

    private fun handlePlayerPlayingStateChanged(slotIndex: Int, isPlaying: Boolean) {
        if (isLaunchingPicker) return
        val current = state.slots.getOrNull(slotIndex) ?: return
        if (current.hasMedia && current.isPlaying != isPlaying) {
            state = state.setPlaying(slotIndex, isPlaying)
            slotViews[slotIndex].render(state.slots[slotIndex], state.soloSlotIndex == slotIndex, state.swapSourceSlotIndex)
            syncKeepScreenOn()
        }
    }

    private fun handleTextTracksChanged(slotIndex: Int, hasAnyTextTracks: Boolean) {
        val current = state.slots.getOrNull(slotIndex) ?: return
        if (current.hasMedia && current.hasEmbeddedSubtitles != hasAnyTextTracks) {
            state = state.setHasEmbeddedSubtitles(slotIndex, hasAnyTextTracks)
            slotViews[slotIndex].render(state.slots[slotIndex], state.soloSlotIndex == slotIndex, state.swapSourceSlotIndex)
        }
    }

    private fun updateState(newState: MultiPlayerState) {
        val layoutChanged = state.layoutMode != newState.layoutMode || state.soloSlotIndex != newState.soloSlotIndex
        val ratiosChanged = state.splitRatios != newState.splitRatios
        val immersiveChanged = state.isImmersive != newState.isImmersive
        state = newState

        renderTopBar()
        if (layoutChanged) {
            applyGridConstraints()
        }
        if (layoutChanged || ratiosChanged) {
            applyGuidelineRatios()
        }
        if (immersiveChanged) {
            applyImmersiveUi(state.isImmersive)
        }

        val isSolo = state.soloSlotIndex != null
        for (i in 0 until MultiPlayerState.MAX_SLOTS) {
            val slotState = state.slots[i]
            playerHosts[i].applyState(slotState)
            slotViews[i].render(slotState, isSolo && state.soloSlotIndex == i, state.swapSourceSlotIndex)
        }

        syncKeepScreenOn()
        updateVisibleTimelines()
    }

    private fun renderTopBar() {
        val inSolo = state.soloSlotIndex != null
        binding.btnLayout1.setBackgroundResource(
            if (!inSolo && state.layoutMode == LayoutMode.SINGLE) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnLayout2.setBackgroundResource(
            if (!inSolo && state.layoutMode.isDual) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnLayout3.setBackgroundResource(
            if (!inSolo && state.layoutMode.isTriple) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnLayout4.setBackgroundResource(
            if (!inSolo && state.layoutMode.isQuad) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnFlipLayout.visibility = if (!inSolo && state.layoutMode.hasVariants) View.VISIBLE else View.GONE
        binding.btnFlipLayout.setBackgroundResource(
            if (!inSolo && state.layoutMode.isAsymmetricFocus) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnExitSolo.visibility = if (inSolo) View.VISIBLE else View.GONE

        binding.topBarScroll.visibility = if (state.isImmersive) View.GONE else View.VISIBLE
        val anyControlsVisible = state.visibleSlotIndices().any { state.slots[it].controlsVisible }
        binding.btnRestoreBar.visibility =
            if (state.isImmersive && (anyControlsVisible || !state.hasAnyVisiblePlaying())) {
                View.VISIBLE
            } else {
                View.GONE
            }
        binding.swapBanner.visibility = if (state.swapSourceSlotIndex != null) View.VISIBLE else View.GONE
    }

    private fun applyGuidelineRatios() {
        val r = state.splitRatios
        when (state.layoutMode) {
            LayoutMode.DUAL_VERTICAL -> binding.guideHPrimary.setGuidelinePercent(r.dualRatio)
            LayoutMode.DUAL_HORIZONTAL -> binding.guideVPrimary.setGuidelinePercent(r.dualRatio)
            LayoutMode.TRIPLE_VERTICAL -> {
                binding.guideHPrimary.setGuidelinePercent(r.tripleFirstRatio)
                binding.guideHSecondary.setGuidelinePercent(r.tripleSecondRatio)
            }
            LayoutMode.TRIPLE_HORIZONTAL -> {
                binding.guideVPrimary.setGuidelinePercent(r.tripleFirstRatio)
                binding.guideVSecondary.setGuidelinePercent(r.tripleSecondRatio)
            }
            LayoutMode.TRIPLE_FOCUS_TOP -> {
                binding.guideHPrimary.setGuidelinePercent(r.focusMainRatio)
                binding.guideVPrimary.setGuidelinePercent(r.focusSubRatio)
            }
            LayoutMode.TRIPLE_FOCUS_LEFT -> {
                binding.guideVPrimary.setGuidelinePercent(r.focusMainRatio)
                binding.guideHPrimary.setGuidelinePercent(r.focusSubRatio)
            }
            LayoutMode.QUAD -> {
                binding.guideHPrimary.setGuidelinePercent(r.quadRowRatio)
                binding.guideVPrimary.setGuidelinePercent(r.quadColRatio)
            }
            LayoutMode.QUAD_FOCUS_TOP -> binding.guideHPrimary.setGuidelinePercent(r.focusMainRatio)
            LayoutMode.QUAD_FOCUS_LEFT -> binding.guideVPrimary.setGuidelinePercent(r.focusMainRatio)
            LayoutMode.SINGLE -> Unit
        }
    }

    private fun applyGridConstraints() {
        val set = ConstraintSet()
        set.clone(binding.slotContainer)

        val slotIds = intArrayOf(R.id.slot0, R.id.slot1, R.id.slot2, R.id.slot3)
        slotIds.forEach { id ->
            set.clear(id, ConstraintSet.TOP)
            set.clear(id, ConstraintSet.BOTTOM)
            set.clear(id, ConstraintSet.START)
            set.clear(id, ConstraintSet.END)
            set.setVisibility(id, View.GONE)
        }

        val dividerIds = intArrayOf(R.id.dividerH1, R.id.dividerH2, R.id.dividerV1, R.id.dividerV2)
        dividerIds.forEach { id ->
            set.setVisibility(id, View.GONE)
        }
        // Reset divider spans to full container before narrowing in focus layouts
        set.connect(R.id.dividerH1, ConstraintSet.START, ConstraintSet.PARENT_ID, ConstraintSet.START)
        set.connect(R.id.dividerH1, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
        set.connect(R.id.dividerV1, ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP)
        set.connect(R.id.dividerV1, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)

        val solo = state.soloSlotIndex
        if (solo != null) {
            constrainFull(set, slotIds[solo])
        } else {
            when (state.layoutMode) {
                LayoutMode.SINGLE -> {
                    constrainFull(set, slotIds[0])
                }
                LayoutMode.DUAL_VERTICAL -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[1], R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                }
                LayoutMode.DUAL_HORIZONTAL -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                }
                LayoutMode.TRIPLE_VERTICAL -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[1], R.id.guideHPrimary, R.id.guideHSecondary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[2], R.id.guideHSecondary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                    set.setVisibility(R.id.dividerH2, View.VISIBLE)
                }
                LayoutMode.TRIPLE_HORIZONTAL -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary, R.id.guideVSecondary)
                    constrainBox(set, slotIds[2], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVSecondary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                    set.setVisibility(R.id.dividerV2, View.VISIBLE)
                }
                LayoutMode.TRIPLE_FOCUS_TOP -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[1], R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[2], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                    set.connect(R.id.dividerV1, ConstraintSet.TOP, R.id.guideHPrimary, ConstraintSet.BOTTOM)
                    set.connect(R.id.dividerV1, ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                }
                LayoutMode.TRIPLE_FOCUS_LEFT -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, R.id.guideHPrimary, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[2], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                    set.connect(R.id.dividerH1, ConstraintSet.START, R.id.guideVPrimary, ConstraintSet.END)
                    set.connect(R.id.dividerH1, ConstraintSet.END, ConstraintSet.PARENT_ID, ConstraintSet.END)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                }
                LayoutMode.QUAD -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, R.id.guideHPrimary, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[2], R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[3], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                }
                LayoutMode.QUAD_FOCUS_TOP -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[1], R.id.guideHPrimary, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVFixed33)
                    constrainBox(set, slotIds[2], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVFixed33, R.id.guideVFixed66)
                    constrainBox(set, slotIds[3], R.id.guideHPrimary, ConstraintSet.PARENT_ID, R.id.guideVFixed66, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerH1, View.VISIBLE)
                }
                LayoutMode.QUAD_FOCUS_LEFT -> {
                    constrainBox(set, slotIds[0], ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, R.id.guideVPrimary)
                    constrainBox(set, slotIds[1], ConstraintSet.PARENT_ID, R.id.guideHFixed33, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[2], R.id.guideHFixed33, R.id.guideHFixed66, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    constrainBox(set, slotIds[3], R.id.guideHFixed66, ConstraintSet.PARENT_ID, R.id.guideVPrimary, ConstraintSet.PARENT_ID)
                    set.setVisibility(R.id.dividerV1, View.VISIBLE)
                }
            }
        }

        set.applyTo(binding.slotContainer)
    }

    private fun constrainFull(set: ConstraintSet, id: Int) {
        constrainBox(set, id, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID, ConstraintSet.PARENT_ID)
    }

    private fun constrainBox(
        set: ConstraintSet,
        id: Int,
        topTarget: Int,
        bottomTarget: Int,
        startTarget: Int,
        endTarget: Int
    ) {
        set.setVisibility(id, View.VISIBLE)
        val topSide = if (topTarget == ConstraintSet.PARENT_ID) ConstraintSet.TOP else ConstraintSet.BOTTOM
        val bottomSide = if (bottomTarget == ConstraintSet.PARENT_ID) ConstraintSet.BOTTOM else ConstraintSet.TOP
        val startSide = if (startTarget == ConstraintSet.PARENT_ID) ConstraintSet.START else ConstraintSet.END
        val endSide = if (endTarget == ConstraintSet.PARENT_ID) ConstraintSet.END else ConstraintSet.START

        set.connect(id, ConstraintSet.TOP, topTarget, topSide)
        set.connect(id, ConstraintSet.BOTTOM, bottomTarget, bottomSide)
        set.connect(id, ConstraintSet.START, startTarget, startSide)
        set.connect(id, ConstraintSet.END, endTarget, endSide)
    }

    private fun applyImmersiveUi(immersive: Boolean) {
        val controller = WindowInsetsControllerCompat(window, binding.root)
        if (immersive) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainColumn) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun syncKeepScreenOn() {
        if (state.hasAnyVisiblePlaying()) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun updateVisibleTimelines() {
        state.visibleSlotIndices().forEach { idx ->
            val slot = state.slots[idx]
            if (slot.hasMedia && slot.controlsVisible) {
                val host = playerHosts[idx]
                slotViews[idx].updateTimeline(host.currentPositionMs(), host.durationMs())
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        }
    }

    private fun isLandscape(): Boolean {
        return resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    companion object {
        private const val TIMELINE_TICK_MS: Long = 250L
        private const val DOUBLE_TAP_RESET_MS: Long = 280L
    }
}
