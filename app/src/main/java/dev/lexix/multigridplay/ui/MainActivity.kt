package dev.lexix.multigridplay.ui

import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.View
import android.view.WindowManager
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.databinding.ActivityMainBinding
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SyncLockState
import dev.lexix.multigridplay.player.SlotPlayerHost

@UnstableApi
class MainActivity : AppCompatActivity(), VideoSlotView.Callbacks {

    private lateinit var binding: ActivityMainBinding
    private lateinit var slotViews: List<VideoSlotView>
    private lateinit var playerHosts: MutableList<SlotPlayerHost>

    private var state: MultiPlayerState = MultiPlayerState()
    private var pendingSinglePickSlot: Int = 0
    private var pendingSubtitlePickSlot: Int = 0
    private var isLaunchingPicker: Boolean = false
    private var resumeSlotsAfterPicker: Set<Int> = emptySet()
    private var isUserSeekingMaster: Boolean = false
    private var currentMasterDurationMs: Long = 0L
    private var lastDriftCorrectionMs: Long = 0L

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
        setupMasterBarListeners()
        setupDividerDragListeners()
        setupBackNavigation()

        val initialMode = if (isLandscape()) LayoutMode.DUAL_HORIZONTAL else LayoutMode.DUAL_VERTICAL
        state = state.withLayoutMode(initialMode)
        GridConstraintApplier.applyGridConstraints(binding, state)
        GridConstraintApplier.applyGuidelineRatios(binding, state)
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
        val nextPlaying = !slot.isPlaying
        if (state.syncLock.isSlotLocked(slotIndex)) {
            if (nextPlaying) {
                alignLockedSlotsToAnchor()
            }
            var next = state
            state.syncLock.offsetsMs.keys.forEach { lockedIdx ->
                next = next.setPlaying(lockedIdx, nextPlaying)
            }
            updateState(next)
            return
        }
        updateState(state.setPlaying(slotIndex, nextPlaying))
    }

    override fun onSeekTo(slotIndex: Int, positionMs: Long) {
        if (state.syncLock.isSlotLocked(slotIndex)) {
            val targets = state.syncLock.computeTargetsFromSlotSeek(
                sourceSlot = slotIndex,
                sourcePosMs = positionMs,
                durationsMs = collectDurations()
            )
            seekSlots(targets)
            lastDriftCorrectionMs = SystemClock.uptimeMillis()
            updateVisibleTimelines()
            return
        }
        playerHosts.getOrNull(slotIndex)?.seekTo(positionMs)
        updateVisibleTimelines()
    }

    override fun onVolumeChanged(slotIndex: Int, volume: Float) {
        updateState(state.setVolume(slotIndex, volume))
    }

    override fun onToggleMute(slotIndex: Int) {
        updateState(state.toggleMute(slotIndex))
    }

    override fun onToggleAudioSolo(slotIndex: Int) {
        updateState(state.toggleAudioSolo(slotIndex))
    }

    override fun onOpenSubtitles(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        if (!slot.hasMedia) return
        SubtitlePickerDialog.show(
            context = this,
            slotIndex = slotIndex,
            slot = slot,
            host = playerHosts[slotIndex],
            onSubtitlesEnabledChanged = { enabled ->
                updateState(state.setSubtitlesEnabled(slotIndex, enabled))
            },
            onPickExternalSubtitle = {
                pendingSubtitlePickSlot = slotIndex
                isLaunchingPicker = true
                openSubtitleDocumentLauncher.launch(arrayOf("*/*"))
            }
        )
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
        binding.btnAudioSoloBadge.setOnClickListener {
            updateState(state.clearAudioSolo())
        }
        binding.btnPickMulti.setOnClickListener {
            isLaunchingPicker = true
            openMultipleDocumentsLauncher.launch(arrayOf("video/*"))
        }
        binding.btnPlayAll.setOnClickListener {
            if (state.syncLock.isLocked) {
                alignLockedSlotsToAnchor()
            }
            updateState(state.setAllVisiblePlaying(true))
        }
        binding.btnPauseAll.setOnClickListener {
            updateState(state.setAllVisiblePlaying(false))
        }
        binding.btnSyncAll.setOnClickListener {
            if (state.syncLock.isLocked) {
                val anchorStart = state.syncLock.computeSyncedStartAnchorMs()
                val targets = state.syncLock.computeSyncedTargets(anchorStart, collectDurations())
                state.visibleLoadedSlotIndices().forEach { idx ->
                    val target = targets[idx] ?: 0L
                    playerHosts[idx].seekTo(target)
                }
                lastDriftCorrectionMs = SystemClock.uptimeMillis()
            } else {
                state.visibleSlotIndices().forEach { idx ->
                    if (state.slots[idx].hasMedia) {
                        playerHosts[idx].seekToStart()
                    }
                }
            }
            updateState(state.setAllVisiblePlaying(true))
            updateVisibleTimelines()
        }
        binding.btnMasterSeek.setOnClickListener {
            updateState(state.toggleMasterSeekVisible())
        }
        binding.btnSyncLock.setOnClickListener {
            if (state.syncLock.isLocked) {
                showSyncOffsetDialog()
            } else {
                lockSyncOffsetsFromCurrentPositions(openMasterBar = true)
            }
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

    private fun setupMasterBarListeners() {
        binding.btnJumpBack10.setOnClickListener { performMasterJump(-10_000L) }
        binding.btnJumpBack5.setOnClickListener { performMasterJump(-5_000L) }
        binding.btnJumpFwd5.setOnClickListener { performMasterJump(5_000L) }
        binding.btnJumpFwd10.setOnClickListener { performMasterJump(10_000L) }

        binding.btnMasterSyncLock.setOnClickListener {
            if (state.syncLock.isLocked) {
                unlockSyncWithFeedback()
            } else {
                lockSyncOffsetsFromCurrentPositions(openMasterBar = true)
            }
        }
        binding.btnSyncOffsets.setOnClickListener {
            if (state.syncLock.isLocked) {
                showSyncOffsetDialog()
            }
        }

        binding.seekMaster.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && currentMasterDurationMs > 0L) {
                    val previewMs = (currentMasterDurationMs * progress) / 1000L
                    binding.txtMasterTime.text = getString(
                        R.string.timeline_format,
                        MultiPlayerState.formatTimeMs(previewMs),
                        MultiPlayerState.formatTimeMs(currentMasterDurationMs)
                    )
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isUserSeekingMaster = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isUserSeekingMaster = false
                val progress = seekBar?.progress ?: 0
                if (currentMasterDurationMs > 0L) {
                    val targetMs = (currentMasterDurationMs * progress) / 1000L
                    performMasterScrub(targetMs)
                }
            }
        })
    }

    private fun performMasterJump(deltaMs: Long) {
        val visibleLoaded = state.visibleLoadedSlotIndices()
        if (visibleLoaded.isEmpty()) return
        val targets = SyncLockState.computeMasterJumpTargets(
            syncLock = state.syncLock,
            visibleLoadedSlots = visibleLoaded,
            currentPositionsMs = collectPositions(),
            durationsMs = collectDurations(),
            deltaMs = deltaMs
        )
        seekSlots(targets)
        lastDriftCorrectionMs = SystemClock.uptimeMillis()
        updateVisibleTimelines()
    }

    private fun performMasterScrub(targetMs: Long) {
        val visibleLoaded = state.visibleLoadedSlotIndices()
        if (visibleLoaded.isEmpty()) return
        val targets = SyncLockState.computeMasterScrubTargets(
            syncLock = state.syncLock,
            visibleLoadedSlots = visibleLoaded,
            masterTargetMs = targetMs,
            durationsMs = collectDurations()
        )
        seekSlots(targets)
        lastDriftCorrectionMs = SystemClock.uptimeMillis()
        updateVisibleTimelines()
    }

    private fun lockSyncOffsetsFromCurrentPositions(openMasterBar: Boolean) {
        val visibleLoaded = state.visibleLoadedSlotIndices()
        if (visibleLoaded.size < 2) {
            Toast.makeText(this, R.string.sync_need_two_videos, Toast.LENGTH_SHORT).show()
            return
        }
        val locked = SyncLockState.captureFromPositions(visibleLoaded, collectPositions())
        if (!locked.isLocked) return
        lastDriftCorrectionMs = SystemClock.uptimeMillis()
        var next = state.withSyncLock(locked)
        if (openMasterBar) {
            next = next.withMasterSeekVisible(true)
        }
        updateState(next)
        Toast.makeText(this, R.string.sync_locked_toast, Toast.LENGTH_SHORT).show()
    }

    private fun unlockSyncWithFeedback() {
        updateState(state.unlockSync())
        Toast.makeText(this, R.string.sync_unlocked_toast, Toast.LENGTH_SHORT).show()
    }

    private fun showSyncOffsetDialog() {
        if (!state.syncLock.isLocked) return
        SyncOffsetDialog.show(
            context = this,
            stateProvider = { state },
            onNudgeOffset = { slotIdx, deltaMs ->
                val updatedLock = state.syncLock.withAdjustedOffset(slotIdx, deltaMs)
                updateState(state.withSyncLock(updatedLock))
                alignSingleLockedSlotToAnchor(slotIdx)
            },
            onResetOffset = { slotIdx ->
                val updatedLock = state.syncLock.withResetOffset(slotIdx)
                updateState(state.withSyncLock(updatedLock))
                alignSingleLockedSlotToAnchor(slotIdx)
            },
            onRecapture = {
                lockSyncOffsetsFromCurrentPositions(openMasterBar = false)
            },
            onUnlock = {
                unlockSyncWithFeedback()
            }
        )
    }

    private fun alignSingleLockedSlotToAnchor(slotIdx: Int) {
        val lock = state.syncLock
        if (!lock.isSlotLocked(slotIdx)) return
        val anchorPos = playerHosts[lock.anchorSlotIndex].currentPositionMs()
        val targets = lock.computeSyncedTargets(anchorPos, collectDurations())
        targets[slotIdx]?.let { playerHosts[slotIdx].seekTo(it) }
        lastDriftCorrectionMs = SystemClock.uptimeMillis()
        updateVisibleTimelines()
    }

    private fun alignLockedSlotsToAnchor() {
        val lock = state.syncLock
        if (!lock.isLocked) return
        val anchorPos = playerHosts[lock.anchorSlotIndex].currentPositionMs()
        val targets = lock.computeSyncedTargets(anchorPos, collectDurations())
        for ((slotIdx, target) in targets) {
            if (slotIdx == lock.anchorSlotIndex) continue
            val current = playerHosts[slotIdx].currentPositionMs()
            if (kotlin.math.abs(current - target) > ALIGN_BEFORE_PLAY_THRESHOLD_MS) {
                playerHosts[slotIdx].seekTo(target)
            }
        }
        lastDriftCorrectionMs = SystemClock.uptimeMillis()
    }

    private fun maybeCorrectSyncDrift() {
        val lock = state.syncLock
        if (!lock.isLocked || isUserSeekingMaster) return
        val now = SystemClock.uptimeMillis()
        if (now - lastDriftCorrectionMs < DRIFT_CORRECTION_COOLDOWN_MS) return

        val playingLockedCount = lock.offsetsMs.keys.count { idx ->
            state.slots[idx].hasMedia && state.slots[idx].isPlaying
        }
        if (playingLockedCount < 2) return

        val corrections = lock.computeDriftedSlots(
            currentPositionsMs = collectPositions(),
            durationsMs = collectDurations(),
            toleranceMs = SyncLockState.DEFAULT_DRIFT_TOLERANCE_MS
        )
        if (corrections.isNotEmpty()) {
            seekSlots(corrections)
            lastDriftCorrectionMs = now
        }
    }

    private fun collectPositions(): Map<Int, Long> {
        return (0 until MultiPlayerState.MAX_SLOTS).associateWith { playerHosts[it].currentPositionMs() }
    }

    private fun collectDurations(): Map<Int, Long> {
        return (0 until MultiPlayerState.MAX_SLOTS).associateWith { playerHosts[it].durationMs() }
    }

    private fun seekSlots(targets: Map<Int, Long>) {
        for ((slotIdx, targetMs) in targets) {
            playerHosts.getOrNull(slotIdx)?.seekTo(targetMs)
        }
    }

    private fun syncBadgeForSlot(slotIndex: Int): String? {
        val lock = state.syncLock
        if (!lock.isSlotLocked(slotIndex)) return null
        return if (slotIndex == lock.anchorSlotIndex) {
            getString(R.string.sync_tag_ref)
        } else {
            SyncLockState.formatOffsetMs(lock.offsetForSlot(slotIndex))
        }
    }

    private fun setupDividerDragListeners() {
        DividerDragController.attach(
            binding = binding,
            stateProvider = { state },
            onRatiosChanged = { updated ->
                state = state.withSplitRatios(updated)
                GridConstraintApplier.applyGuidelineRatios(binding, state)
            },
            onResetCurrentMode = {
                updateState(state.resetSplitRatiosForCurrentMode())
            }
        )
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
            renderSingleSlotView(slotIndex)
            syncKeepScreenOn()
        }
    }

    private fun handleTextTracksChanged(slotIndex: Int, hasAnyTextTracks: Boolean) {
        val current = state.slots.getOrNull(slotIndex) ?: return
        if (current.hasMedia && current.hasEmbeddedSubtitles != hasAnyTextTracks) {
            state = state.setHasEmbeddedSubtitles(slotIndex, hasAnyTextTracks)
            renderSingleSlotView(slotIndex)
        }
    }

    private fun renderSingleSlotView(slotIndex: Int) {
        val isSolo = state.soloSlotIndex != null
        slotViews[slotIndex].render(
            state = state.slots[slotIndex],
            isSoloMode = isSolo && state.soloSlotIndex == slotIndex,
            swapSourceSlotIndex = state.swapSourceSlotIndex,
            audioSoloSlotIndex = state.audioSoloSlotIndex,
            syncOffsetBadge = syncBadgeForSlot(slotIndex)
        )
    }

    private fun updateState(newState: MultiPlayerState) {
        val layoutChanged = state.layoutMode != newState.layoutMode || state.soloSlotIndex != newState.soloSlotIndex
        val ratiosChanged = state.splitRatios != newState.splitRatios
        val immersiveChanged = state.isImmersive != newState.isImmersive
        state = newState

        renderTopBar()
        if (layoutChanged) {
            GridConstraintApplier.applyGridConstraints(binding, state)
        }
        if (layoutChanged || ratiosChanged) {
            GridConstraintApplier.applyGuidelineRatios(binding, state)
        }
        if (immersiveChanged) {
            applyImmersiveUi(state.isImmersive)
        }

        val isSolo = state.soloSlotIndex != null
        for (i in 0 until MultiPlayerState.MAX_SLOTS) {
            val slotState = state.slots[i]
            playerHosts[i].applyState(slotState, state.effectiveVolumeForSlot(i))
            slotViews[i].render(
                state = slotState,
                isSoloMode = isSolo && state.soloSlotIndex == i,
                swapSourceSlotIndex = state.swapSourceSlotIndex,
                audioSoloSlotIndex = state.audioSoloSlotIndex,
                syncOffsetBadge = syncBadgeForSlot(i)
            )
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

        val audioSolo = state.audioSoloSlotIndex
        if (audioSolo != null) {
            binding.btnAudioSoloBadge.visibility = View.VISIBLE
            binding.txtAudioSoloBadge.text = getString(R.string.audio_solo_badge_format, audioSolo + 1)
        } else {
            binding.btnAudioSoloBadge.visibility = View.GONE
        }

        binding.btnMasterSeek.setBackgroundResource(
            if (state.isMasterSeekVisible) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        val syncLocked = state.syncLock.isLocked
        binding.btnSyncLock.setBackgroundResource(
            if (syncLocked) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.btnMasterSyncLock.setBackgroundResource(
            if (syncLocked) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )
        binding.txtMasterSyncLock.setText(
            if (syncLocked) R.string.sync_lock_on else R.string.sync_lock_off
        )
        binding.btnSyncOffsets.visibility = if (syncLocked) View.VISIBLE else View.GONE

        binding.topBarScroll.visibility = if (state.isImmersive) View.GONE else View.VISIBLE
        binding.masterBar.visibility =
            if (state.isMasterSeekVisible && !state.isImmersive) View.VISIBLE else View.GONE
        val anyControlsVisible = state.visibleSlotIndices().any { state.slots[it].controlsVisible }
        binding.btnRestoreBar.visibility =
            if (state.isImmersive && (anyControlsVisible || !state.hasAnyVisiblePlaying())) {
                View.VISIBLE
            } else {
                View.GONE
            }
        binding.swapBanner.visibility = if (state.swapSourceSlotIndex != null) View.VISIBLE else View.GONE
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

        if (state.isMasterSeekVisible && !isUserSeekingMaster) {
            updateMasterTimelineBar()
        }
        maybeCorrectSyncDrift()
    }

    private fun updateMasterTimelineBar() {
        val visibleLoaded = state.visibleLoadedSlotIndices()
        if (visibleLoaded.isEmpty()) {
            currentMasterDurationMs = 0L
            binding.seekMaster.progress = 0
            binding.txtMasterTime.text = getString(R.string.timeline_format, "00:00", "00:00")
            return
        }

        val (posMs, durMs) = if (state.syncLock.isLocked) {
            val anchor = state.syncLock.anchorSlotIndex
            playerHosts[anchor].currentPositionMs() to playerHosts[anchor].durationMs()
        } else {
            val lead = visibleLoaded.firstOrNull { state.slots[it].isPlaying } ?: visibleLoaded.first()
            val maxDur = visibleLoaded.maxOfOrNull { playerHosts[it].durationMs() } ?: 0L
            playerHosts[lead].currentPositionMs() to maxDur
        }

        currentMasterDurationMs = durMs
        val progress = if (durMs > 0L) {
            ((posMs.coerceIn(0L, durMs) * 1000L) / durMs).toInt().coerceIn(0, 1000)
        } else {
            0
        }
        binding.seekMaster.progress = progress
        binding.txtMasterTime.text = getString(
            R.string.timeline_format,
            MultiPlayerState.formatTimeMs(posMs),
            MultiPlayerState.formatTimeMs(durMs)
        )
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
        private const val DRIFT_CORRECTION_COOLDOWN_MS: Long = 2_000L
        private const val ALIGN_BEFORE_PLAY_THRESHOLD_MS: Long = 200L
    }
}
