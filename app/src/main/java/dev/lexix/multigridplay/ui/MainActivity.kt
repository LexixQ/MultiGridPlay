package dev.lexix.multigridplay.ui

import android.content.Intent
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
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.data.PlaybackResumeStore
import dev.lexix.multigridplay.data.WorkspacePreset
import dev.lexix.multigridplay.data.WorkspacePresetCodec
import dev.lexix.multigridplay.data.WorkspacePresetStore
import dev.lexix.multigridplay.databinding.ActivityMainBinding
import dev.lexix.multigridplay.export.CollageExporter
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.SyncLockState
import dev.lexix.multigridplay.model.VideoTransformState
import dev.lexix.multigridplay.player.BackgroundAudioService
import dev.lexix.multigridplay.player.SlotPlayerHost
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@UnstableApi
class MainActivity : AppCompatActivity(), VideoSlotView.Callbacks {

    private lateinit var binding: ActivityMainBinding
    private lateinit var slotViews: List<VideoSlotView>
    private lateinit var playerHosts: MutableList<SlotPlayerHost>
    private lateinit var resumeStore: PlaybackResumeStore
    private lateinit var presetStore: WorkspacePresetStore
    private lateinit var collageExporter: CollageExporter

    private var state: MultiPlayerState = MultiPlayerState()
    private var pendingSinglePickSlot: Int = 0
    private var pendingSubtitlePickSlot: Int = 0
    private var pendingPlaylistPickSlot: Int = 0
    private var isLaunchingPicker: Boolean = false
    private var resumeSlotsAfterPicker: Set<Int> = emptySet()
    private var pendingPresetSeekPositions: MutableMap<Int, Long> = mutableMapOf()

    private var isUserSeekingMaster: Boolean = false
    private var isUpdatingMasterVolProgrammatically: Boolean = false
    private var currentMasterDurationMs: Long = 0L
    private var lastDriftCorrectionMs: Long = 0L
    private var lastUnlockTapMs: Long = 0L
    private var activeExportDialog: CollageExportDialog? = null

    private val uiHandler = Handler(Looper.getMainLooper())
    private val timelineTicker = object : Runnable {
        override fun run() {
            updateVisibleTimelines()
            enforceAbLoops()
            val delay = if (state.slots.any { it.hasAbLoop && it.isPlaying }) AB_LOOP_TICK_MS else TIMELINE_TICK_MS
            uiHandler.postDelayed(this, delay)
        }
    }

    private val openSingleDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uri != null) {
                IntentMediaExtractor.takePersistableReadPermission(contentResolver, uri)
                saveSlotResumePosition(pendingSinglePickSlot)
                val displayName = resolveDisplayName(uri)
                updateState(state.assignSingle(pendingSinglePickSlot, uri.toString(), displayName))
            }
        }

    private val openMultipleDocumentsLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uris.isNotEmpty()) {
                saveAllLoadedResumePositions()
                val items = uris.take(MultiPlayerState.MAX_SLOTS).map { uri ->
                    IntentMediaExtractor.takePersistableReadPermission(contentResolver, uri)
                    uri.toString() to resolveDisplayName(uri)
                }
                updateState(state.assignMultiple(items, preferHorizontal = isLandscape()))
            }
        }

    private val openSubtitleDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uri != null) {
                IntentMediaExtractor.takePersistableReadPermission(contentResolver, uri)
                val displayName = resolveDisplayName(uri)
                updateState(state.setExternalSubtitle(pendingSubtitlePickSlot, uri.toString(), displayName))
            }
        }

    private val openPlaylistDocumentsLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uris.isNotEmpty()) {
                val items = uris.map { uri ->
                    IntentMediaExtractor.takePersistableReadPermission(contentResolver, uri)
                    uri.toString() to resolveDisplayName(uri)
                }
                updateState(state.addToSlotPlaylist(pendingPlaylistPickSlot, items))
            }
        }

    private val createCollageDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri: Uri? ->
            isLaunchingPicker = false
            if (uri != null) {
                startCollageExportToUri(uri)
            } else {
                restorePickerPausedSlots()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBarInsets()

        resumeStore = PlaybackResumeStore(this)
        presetStore = WorkspacePresetStore(this)
        collageExporter = CollageExporter(this)

        slotViews = listOf(
            binding.slot0, binding.slot1, binding.slot2,
            binding.slot3, binding.slot4, binding.slot5,
            binding.slot6, binding.slot7, binding.slot8
        )
        playerHosts = MutableList(MultiPlayerState.MAX_SLOTS) { index ->
            SlotPlayerHost(
                context = this,
                slotIndex = index,
                onPlayingStateChanged = { slotIdx, isPlaying -> handlePlayerPlayingStateChanged(slotIdx, isPlaying) },
                onPlaybackError = { slotIdx, message -> updateState(state.setError(slotIdx, message)) },
                onTextTracksChanged = { slotIdx, hasText -> handleTextTracksChanged(slotIdx, hasText) },
                onMediaEnded = { slotIdx -> handleSlotMediaEnded(slotIdx) }
            )
        }

        slotViews.forEachIndexed { index, slotView ->
            slotView.configure(index, this)
            playerHosts[index].bindView(slotView.playerView)
        }

        setupTopBarListeners()
        setupMasterBarListeners()
        setupTouchLockListeners()
        setupDividerDragListeners()
        setupBackNavigation()

        val initialMode = if (isLandscape()) LayoutMode.DUAL_HORIZONTAL else LayoutMode.DUAL_VERTICAL
        state = state.withLayoutMode(initialMode)
        GridConstraintApplier.applyGridConstraints(binding, state)
        GridConstraintApplier.applyGuidelineRatios(binding, state)
        updateState(state)

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        BackgroundAudioService.stop(this)
        uiHandler.removeCallbacks(timelineTicker)
        uiHandler.post(timelineTicker)
    }

    override fun onStop() {
        super.onStop()
        uiHandler.removeCallbacks(timelineTicker)
        saveAllLoadedResumePositions()

        if (isLaunchingPicker) {
            resumeSlotsAfterPicker = state.visibleSlotIndices()
                .filter { state.slots[it].hasMedia && state.slots[it].isPlaying }
                .toSet()
            playerHosts.forEach { it.pauseForLifecycle() }
            return
        }

        resumeSlotsAfterPicker = emptySet()
        val playingCount = state.visibleSlotIndices().count { state.slots[it].hasMedia && state.slots[it].isPlaying }
        if (state.isBackgroundAudioEnabled && playingCount > 0) {
            BackgroundAudioService.start(this, playingCount)
            return
        }

        if (playingCount > 0) {
            updateState(state.setAllVisiblePlaying(false))
        } else {
            playerHosts.forEach { it.pauseForLifecycle() }
        }
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(timelineTicker)
        collageExporter.cancel()
        activeExportDialog?.dismiss()
        BackgroundAudioService.stop(this)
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

    private fun handleIncomingIntent(incoming: Intent?) {
        val uris = IntentMediaExtractor.extractVideoUris(incoming)
        if (uris.isEmpty()) return
        val items = uris.take(MultiPlayerState.MAX_SLOTS).map { uri ->
            IntentMediaExtractor.takePersistableReadPermission(contentResolver, uri)
            uri.toString() to resolveDisplayName(uri)
        }
        updateState(state.assignMultiple(items, preferHorizontal = isLandscape()))
    }

    // region VideoSlotView.Callbacks

    override fun onPickVideo(slotIndex: Int) {
        pendingSinglePickSlot = slotIndex
        isLaunchingPicker = true
        openSingleDocumentLauncher.launch(arrayOf("video/*"))
    }

    override fun onToggleControls(slotIndex: Int) = updateState(state.toggleControls(slotIndex))

    override fun onTogglePlayPause(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        val nextPlaying = !slot.isPlaying
        if (state.syncLock.isSlotLocked(slotIndex)) {
            if (nextPlaying) alignLockedSlotsToAnchor()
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
            val targets = state.syncLock.computeTargetsFromSlotSeek(slotIndex, positionMs, collectDurations())
            seekSlots(targets)
            lastDriftCorrectionMs = SystemClock.uptimeMillis()
            updateVisibleTimelines()
            return
        }
        playerHosts.getOrNull(slotIndex)?.seekTo(positionMs)
        updateVisibleTimelines()
    }

    override fun onRelativeSeek(slotIndex: Int, deltaMs: Long) {
        val host = playerHosts.getOrNull(slotIndex) ?: return
        val target = SyncLockState.clampPosition(host.currentPositionMs() + deltaMs, host.durationMs())
        onSeekTo(slotIndex, target)
    }

    override fun onVolumeChanged(slotIndex: Int, volume: Float) = updateState(state.setVolume(slotIndex, volume))

    override fun onToggleMute(slotIndex: Int) = updateState(state.toggleMute(slotIndex))

    override fun onToggleAudioSolo(slotIndex: Int) = updateState(state.toggleAudioSolo(slotIndex))

    override fun onOpenSubtitles(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        if (!slot.hasMedia) return
        SubtitlePickerDialog.show(
            context = this,
            slotIndex = slotIndex,
            slot = slot,
            host = playerHosts[slotIndex],
            onSubtitlesEnabledChanged = { enabled -> updateState(state.setSubtitlesEnabled(slotIndex, enabled)) },
            onPickExternalSubtitle = {
                pendingSubtitlePickSlot = slotIndex
                isLaunchingPicker = true
                openSubtitleDocumentLauncher.launch(arrayOf("*/*"))
            }
        )
    }

    override fun onToggleLoop(slotIndex: Int) = updateState(state.toggleLoop(slotIndex))

    override fun onCycleSpeed(slotIndex: Int) = updateState(state.cycleSpeed(slotIndex))

    override fun onToggleResize(slotIndex: Int) = updateState(state.toggleResize(slotIndex))

    override fun onStartSwap(slotIndex: Int) = updateState(state.startSwap(slotIndex))

    override fun onSwapTargetTapped(slotIndex: Int) {
        val source = state.swapSourceSlotIndex ?: return
        if (source == slotIndex) {
            updateState(state.cancelSwap())
            return
        }
        performZeroReloadSwap(source, slotIndex)
    }

    override fun onToggleSolo(slotIndex: Int) = updateState(state.toggleSolo(slotIndex))

    override fun onClearSlot(slotIndex: Int) {
        saveSlotResumePosition(slotIndex)
        updateState(state.clearSlot(slotIndex))
    }

    override fun onStepFrame(slotIndex: Int, direction: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        if (!slot.hasMedia) return
        updateState(state.setPlaying(slotIndex, false))
        playerHosts[slotIndex].stepFrame(direction)
        updateVisibleTimelines()
    }

    override fun onCycleAbLoop(slotIndex: Int) {
        val host = playerHosts.getOrNull(slotIndex) ?: return
        val next = state.cycleAbLoop(slotIndex, host.currentPositionMs(), host.durationMs())
        updateState(next)
        val slot = next.slots[slotIndex]
        if (slot.hasAbLoop && slot.abLoopStartMs != null && host.currentPositionMs() >= (slot.abLoopEndMs ?: Long.MAX_VALUE)) {
            host.seekTo(slot.abLoopStartMs)
        }
    }

    override fun onRotate90(slotIndex: Int) = updateState(state.rotateSlot90(slotIndex))

    override fun onToggleFlipH(slotIndex: Int) = updateState(state.toggleSlotFlipHorizontal(slotIndex))

    override fun onToggleFlipV(slotIndex: Int) = updateState(state.toggleSlotFlipVertical(slotIndex))

    override fun onTransformChanged(slotIndex: Int, transform: VideoTransformState) {
        state = state.updateSlotTransform(slotIndex, transform)
    }

    override fun onResetTransform(slotIndex: Int) = updateState(state.resetSlotTransform(slotIndex))

    override fun onOpenAudioTune(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        if (!slot.hasMedia) return
        AudioTuneDialog.show(
            context = this,
            slotIndex = slotIndex,
            host = playerHosts[slotIndex],
            delayProvider = { state.slots[slotIndex].audioDelayMs },
            onSelectAudioTrack = { choice -> playerHosts[slotIndex].selectAudioTrack(choice) },
            onNudgeDelay = { delta -> updateState(state.nudgeSlotAudioDelay(slotIndex, delta)) },
            onResetDelay = { updateState(state.setSlotAudioDelay(slotIndex, 0L)) }
        )
    }

    override fun onOpenPlaylist(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        if (!slot.hasMedia) return
        PlaylistDialog.show(
            context = this,
            slotIndex = slotIndex,
            slotProvider = { state.slots[slotIndex] },
            onAddVideos = {
                pendingPlaylistPickSlot = slotIndex
                isLaunchingPicker = true
                openPlaylistDocumentsLauncher.launch(arrayOf("video/*"))
            },
            onSelectEntry = { idx ->
                saveSlotResumePosition(slotIndex)
                updateState(state.selectPlaylistIndex(slotIndex, idx))
            },
            onRemoveEntry = { idx -> updateState(state.removePlaylistEntry(slotIndex, idx)) },
            onPrevious = {
                saveSlotResumePosition(slotIndex)
                updateState(state.previousSlotPlaylist(slotIndex))
            },
            onNext = {
                saveSlotResumePosition(slotIndex)
                updateState(state.advanceSlotPlaylist(slotIndex))
            },
            onToggleShuffle = { updateState(state.toggleSlotShuffle(slotIndex)) }
        )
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
                    state.isTouchLocked -> Toast.makeText(this@MainActivity, R.string.touch_locked_toast, Toast.LENGTH_SHORT).show()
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
        binding.btnLayout1.setOnClickListener { updateState(state.withLayoutMode(LayoutMode.SINGLE)) }
        binding.btnLayout2.setOnClickListener {
            updateState(state.withLayoutMode(if (isLandscape()) LayoutMode.DUAL_HORIZONTAL else LayoutMode.DUAL_VERTICAL))
        }
        binding.btnLayout3.setOnClickListener {
            updateState(state.withLayoutMode(if (isLandscape()) LayoutMode.TRIPLE_HORIZONTAL else LayoutMode.TRIPLE_VERTICAL))
        }
        binding.btnLayout4.setOnClickListener { updateState(state.withLayoutMode(LayoutMode.QUAD)) }
        binding.btnLayout6.setOnClickListener {
            updateState(state.withLayoutMode(if (isLandscape()) LayoutMode.SIX_LANDSCAPE else LayoutMode.SIX_PORTRAIT))
        }
        binding.btnLayout9.setOnClickListener { updateState(state.withLayoutMode(LayoutMode.NINE)) }
        binding.btnFlipLayout.setOnClickListener { updateState(state.cycleLayoutVariant(preferHorizontal = isLandscape())) }
        binding.btnExitSolo.setOnClickListener { updateState(state.exitSolo()) }
        binding.btnAudioSoloBadge.setOnClickListener { updateState(state.clearAudioSolo()) }
        binding.btnPickMulti.setOnClickListener {
            isLaunchingPicker = true
            openMultipleDocumentsLauncher.launch(arrayOf("video/*"))
        }
        binding.btnPlayAll.setOnClickListener {
            if (state.syncLock.isLocked) alignLockedSlotsToAnchor()
            updateState(state.setAllVisiblePlaying(true))
        }
        binding.btnPauseAll.setOnClickListener { updateState(state.setAllVisiblePlaying(false)) }
        binding.btnSyncAll.setOnClickListener { restartAllVisible() }
        binding.btnMasterMute.setOnClickListener { updateState(state.toggleMasterMute()) }
        binding.btnMasterSeek.setOnClickListener { updateState(state.toggleMasterSeekVisible()) }
        binding.btnSyncLock.setOnClickListener {
            if (state.syncLock.isLocked) showSyncOffsetDialog() else lockSyncOffsetsFromCurrentPositions(openMasterBar = true)
        }
        binding.btnPresets.setOnClickListener { showWorkspacePresetDialog() }
        binding.btnTouchLock.setOnClickListener {
            updateState(state.withTouchLocked(true))
            Toast.makeText(this, R.string.touch_locked_toast, Toast.LENGTH_SHORT).show()
        }
        binding.btnBgAudio.setOnClickListener {
            val nextEnabled = !state.isBackgroundAudioEnabled
            updateState(state.withBackgroundAudioEnabled(nextEnabled))
            Toast.makeText(
                this,
                if (nextEnabled) R.string.bg_audio_on_toast else R.string.bg_audio_off_toast,
                Toast.LENGTH_SHORT
            ).show()
        }
        binding.btnExportCollage.setOnClickListener { launchCollageExportPicker() }
        binding.btnImmersive.setOnClickListener { updateState(state.withImmersive(true)) }
        binding.btnRestoreBar.setOnClickListener { updateState(state.withImmersive(false)) }
        binding.swapBanner.setOnClickListener { updateState(state.cancelSwap()) }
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
        binding.btnGlobalSpeed.setOnClickListener { updateState(state.cycleAllVisibleSpeed()) }
        binding.btnMasterBarMute.setOnClickListener { updateState(state.toggleMasterMute()) }

        binding.seekMasterVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && !isUpdatingMasterVolProgrammatically) {
                    updateState(state.setMasterVolume(progress / 100f))
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.btnMasterSyncLock.setOnClickListener {
            if (state.syncLock.isLocked) unlockSyncWithFeedback() else lockSyncOffsetsFromCurrentPositions(openMasterBar = true)
        }
        binding.btnSyncOffsets.setOnClickListener { if (state.syncLock.isLocked) showSyncOffsetDialog() }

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
            override fun onStartTrackingTouch(seekBar: SeekBar?) { isUserSeekingMaster = true }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isUserSeekingMaster = false
                val progress = seekBar?.progress ?: 0
                if (currentMasterDurationMs > 0L) {
                    performMasterScrub((currentMasterDurationMs * progress) / 1000L)
                }
            }
        })
    }

    private fun setupTouchLockListeners() {
        binding.touchLockOverlay.setOnClickListener { /* absorb accidental touches */ }
        binding.btnUnlockTouch.setOnLongClickListener {
            releaseTouchLock()
            true
        }
        binding.btnUnlockTouch.setOnClickListener {
            val now = SystemClock.uptimeMillis()
            if (now - lastUnlockTapMs <= UNLOCK_DOUBLE_TAP_MS) {
                lastUnlockTapMs = 0L
                releaseTouchLock()
            } else {
                lastUnlockTapMs = now
            }
        }
    }

    private fun releaseTouchLock() {
        updateState(state.withTouchLocked(false))
        Toast.makeText(this, R.string.touch_unlocked_toast, Toast.LENGTH_SHORT).show()
    }

    private fun restartAllVisible() {
        if (state.syncLock.isLocked) {
            val anchorStart = state.syncLock.computeSyncedStartAnchorMs()
            val targets = state.syncLock.computeSyncedTargets(anchorStart, collectDurations())
            state.visibleLoadedSlotIndices().forEach { idx ->
                playerHosts[idx].seekTo(targets[idx] ?: 0L)
            }
            lastDriftCorrectionMs = SystemClock.uptimeMillis()
        } else {
            state.visibleLoadedSlotIndices().forEach { playerHosts[it].seekToStart() }
        }
        updateState(state.setAllVisiblePlaying(true))
        updateVisibleTimelines()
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
        if (openMasterBar) next = next.withMasterSeekVisible(true)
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
                updateState(state.withSyncLock(state.syncLock.withAdjustedOffset(slotIdx, deltaMs)))
                alignSingleLockedSlotToAnchor(slotIdx)
            },
            onResetOffset = { slotIdx ->
                updateState(state.withSyncLock(state.syncLock.withResetOffset(slotIdx)))
                alignSingleLockedSlotToAnchor(slotIdx)
            },
            onRecapture = { lockSyncOffsetsFromCurrentPositions(openMasterBar = false) },
            onUnlock = { unlockSyncWithFeedback() }
        )
    }

    private fun showWorkspacePresetDialog() {
        WorkspacePresetDialog.show(
            context = this,
            presetsProvider = { presetStore.loadAll() },
            resumeEnabled = resumeStore.isResumeEnabled,
            onToggleResume = { enabled -> resumeStore.isResumeEnabled = enabled },
            onClearResumePositions = {
                resumeStore.clearAll()
                Toast.makeText(this, R.string.resume_cleared_toast, Toast.LENGTH_SHORT).show()
            },
            onSaveNewPreset = { name ->
                if (state.slots.none { it.hasMedia }) {
                    Toast.makeText(this, R.string.presets_need_media, Toast.LENGTH_SHORT).show()
                } else {
                    val preset = WorkspacePresetCodec.capture(
                        id = "preset_${System.currentTimeMillis()}",
                        name = name,
                        savedAtMs = System.currentTimeMillis(),
                        state = state,
                        positionsMs = collectPositions()
                    )
                    presetStore.save(preset)
                    Toast.makeText(this, R.string.presets_saved_toast, Toast.LENGTH_SHORT).show()
                }
            },
            onLoadPreset = { preset -> loadWorkspacePreset(preset) },
            onDeletePreset = { id ->
                presetStore.delete(id)
                Toast.makeText(this, R.string.presets_deleted_toast, Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun loadWorkspacePreset(preset: WorkspacePreset) {
        saveAllLoadedResumePositions()
        val (restoredState, savedPositions) = WorkspacePresetCodec.restoreToState(preset, state)
        pendingPresetSeekPositions.clear()
        pendingPresetSeekPositions.putAll(savedPositions)
        updateState(restoredState)
        // Ensure already-loaded same URIs also jump to the preset's saved timestamp.
        savedPositions.forEach { (idx, posMs) ->
            if (restoredState.slots[idx].hasMedia) {
                playerHosts[idx].seekTo(posMs)
            }
        }
        pendingPresetSeekPositions.clear()
        Toast.makeText(this, getString(R.string.presets_loaded_toast, preset.name), Toast.LENGTH_SHORT).show()
    }

    private fun launchCollageExportPicker() {
        if (state.visibleLoadedSlotIndices().isEmpty()) {
            Toast.makeText(this, R.string.export_need_videos, Toast.LENGTH_SHORT).show()
            return
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        isLaunchingPicker = true
        createCollageDocumentLauncher.launch("MultiGridPlay_$stamp.mp4")
    }

    private fun startCollageExportToUri(targetUri: Uri) {
        if (state.hasAnyVisiblePlaying()) {
            updateState(state.setAllVisiblePlaying(false))
        }
        val dialog = CollageExportDialog(this) { collageExporter.cancel() }
        activeExportDialog = dialog
        dialog.show()

        collageExporter.startExport(
            state = state,
            isLandscape = isLandscape(),
            targetUri = targetUri,
            listener = object : CollageExporter.Listener {
                override fun onProgress(percent: Int) = dialog.updateProgress(percent)
                override fun onCompleted() {
                    dialog.dismiss()
                    activeExportDialog = null
                    Toast.makeText(this@MainActivity, R.string.export_success_toast, Toast.LENGTH_LONG).show()
                }
                override fun onError(message: String) {
                    dialog.dismiss()
                    activeExportDialog = null
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.export_failed_toast, message),
                        Toast.LENGTH_LONG
                    ).show()
                }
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
            if (kotlin.math.abs(playerHosts[slotIdx].currentPositionMs() - target) > ALIGN_BEFORE_PLAY_THRESHOLD_MS) {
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
        val playingLockedCount = lock.offsetsMs.keys.count { state.slots[it].hasMedia && state.slots[it].isPlaying }
        if (playingLockedCount < 2) return
        val corrections = lock.computeDriftedSlots(collectPositions(), collectDurations(), SyncLockState.DEFAULT_DRIFT_TOLERANCE_MS)
        if (corrections.isNotEmpty()) {
            seekSlots(corrections)
            lastDriftCorrectionMs = now
        }
    }

    private fun enforceAbLoops() {
        state.visibleSlotIndices().forEach { idx ->
            val slot = state.slots[idx]
            val start = slot.abLoopStartMs
            val end = slot.abLoopEndMs
            if (slot.hasMedia && slot.isPlaying && start != null && end != null && end > start) {
                val pos = playerHosts[idx].currentPositionMs()
                if (pos >= end || pos < start - AB_LOOP_PRE_MARGIN_MS) {
                    playerHosts[idx].seekTo(start)
                }
            }
        }
    }

    private fun collectPositions(): Map<Int, Long> =
        (0 until MultiPlayerState.MAX_SLOTS).associateWith { playerHosts[it].currentPositionMs() }

    private fun collectDurations(): Map<Int, Long> =
        (0 until MultiPlayerState.MAX_SLOTS).associateWith { playerHosts[it].durationMs() }

    private fun seekSlots(targets: Map<Int, Long>) {
        for ((slotIdx, targetMs) in targets) {
            playerHosts.getOrNull(slotIdx)?.seekTo(targetMs)
        }
    }

    private fun saveSlotResumePosition(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        if (!slot.hasMedia) return
        resumeStore.savePosition(slot.uriString, playerHosts[slotIndex].currentPositionMs(), playerHosts[slotIndex].durationMs())
    }

    private fun saveAllLoadedResumePositions() {
        for (i in 0 until MultiPlayerState.MAX_SLOTS) {
            saveSlotResumePosition(i)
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
            onResetCurrentMode = { updateState(state.resetSplitRatiosForCurrentMode()) }
        )
    }

    private fun restorePickerPausedSlots() {
        if (resumeSlotsAfterPicker.isEmpty()) return
        var next = state
        resumeSlotsAfterPicker.forEach { idx ->
            if (next.slots[idx].hasMedia) next = next.setPlaying(idx, true)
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

    private fun handleSlotMediaEnded(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        if (!slot.hasMedia) return
        // Clear finished video from resume store so future playback starts from 00:00.
        resumeStore.savePosition(slot.uriString, playerHosts[slotIndex].durationMs(), playerHosts[slotIndex].durationMs())
        if (slot.hasPlaylist) {
            updateState(state.advanceSlotPlaylist(slotIndex))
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

        renderBars()
        if (layoutChanged) GridConstraintApplier.applyGridConstraints(binding, state)
        if (layoutChanged || ratiosChanged) GridConstraintApplier.applyGuidelineRatios(binding, state)
        if (immersiveChanged) applyImmersiveUi(state.isImmersive)

        val isSolo = state.soloSlotIndex != null
        for (i in 0 until MultiPlayerState.MAX_SLOTS) {
            val slotState = state.slots[i]
            val initialResume = pendingPresetSeekPositions[i] ?: resumeStore.getResumePositionMs(slotState.uriString)
            playerHosts[i].applyState(slotState, state.effectiveVolumeForSlot(i), initialResume)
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

    private fun renderBars() {
        val inSolo = state.soloSlotIndex != null
        binding.btnLayout1.setBackgroundResource(if (!inSolo && state.layoutMode == LayoutMode.SINGLE) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.btnLayout2.setBackgroundResource(if (!inSolo && state.layoutMode.isDual) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.btnLayout3.setBackgroundResource(if (!inSolo && state.layoutMode.isTriple) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.btnLayout4.setBackgroundResource(if (!inSolo && state.layoutMode.isQuad) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.btnLayout6.setBackgroundResource(if (!inSolo && state.layoutMode.isSix) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.btnLayout9.setBackgroundResource(if (!inSolo && state.layoutMode.isNine) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)

        binding.btnFlipLayout.visibility = if (!inSolo && state.layoutMode.hasVariants) View.VISIBLE else View.GONE
        binding.btnFlipLayout.setBackgroundResource(if (!inSolo && state.layoutMode.isAsymmetricFocus) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.btnExitSolo.visibility = if (inSolo) View.VISIBLE else View.GONE

        val audioSolo = state.audioSoloSlotIndex
        if (audioSolo != null) {
            binding.btnAudioSoloBadge.visibility = View.VISIBLE
            binding.txtAudioSoloBadge.text = getString(R.string.audio_solo_badge_format, audioSolo + 1)
        } else {
            binding.btnAudioSoloBadge.visibility = View.GONE
        }

        val masterMuted = state.isMasterMuted || state.masterVolume == 0f
        binding.btnMasterMute.setImageResource(if (masterMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on)
        binding.btnMasterMute.setBackgroundResource(if (masterMuted) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.btnMasterBarMute.setImageResource(if (masterMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on)
        binding.btnMasterBarMute.setColorFilter(
            ContextCompat.getColor(this, if (masterMuted) R.color.accent_red else R.color.text_primary)
        )
        val masterPct = state.masterVolumePercent
        if (binding.seekMasterVolume.progress != masterPct) {
            isUpdatingMasterVolProgrammatically = true
            binding.seekMasterVolume.progress = masterPct
            isUpdatingMasterVolProgrammatically = false
        }
        binding.txtMasterVolumePercent.text = getString(R.string.volume_percent_format, masterPct)

        binding.btnGlobalSpeed.text = state.currentGlobalSpeedLabel()
        binding.btnGlobalSpeed.setBackgroundResource(
            if (state.currentGlobalSpeedLabel() != "1x") R.drawable.bg_pill_active else R.drawable.bg_pill_inactive
        )

        binding.btnMasterSeek.setBackgroundResource(if (state.isMasterSeekVisible) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        val syncLocked = state.syncLock.isLocked
        binding.btnSyncLock.setBackgroundResource(if (syncLocked) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.btnMasterSyncLock.setBackgroundResource(if (syncLocked) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.txtMasterSyncLock.setText(if (syncLocked) R.string.sync_lock_on else R.string.sync_lock_off)
        binding.btnSyncOffsets.visibility = if (syncLocked) View.VISIBLE else View.GONE

        binding.btnBgAudio.setBackgroundResource(if (state.isBackgroundAudioEnabled) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)
        binding.btnTouchLock.setBackgroundResource(if (state.isTouchLocked) R.drawable.bg_pill_active else R.drawable.bg_pill_inactive)

        val hideChrome = state.isImmersive || state.isTouchLocked
        binding.topBarScroll.visibility = if (hideChrome) View.GONE else View.VISIBLE
        binding.masterBar.visibility = if (state.isMasterSeekVisible && !hideChrome) View.VISIBLE else View.GONE
        binding.touchLockOverlay.visibility = if (state.isTouchLocked) View.VISIBLE else View.GONE

        val anyControlsVisible = state.visibleSlotIndices().any { state.slots[it].controlsVisible }
        binding.btnRestoreBar.visibility =
            if (state.isImmersive && !state.isTouchLocked && (anyControlsVisible || !state.hasAnyVisiblePlaying())) {
                View.VISIBLE
            } else {
                View.GONE
            }
        binding.swapBanner.visibility = if (state.swapSourceSlotIndex != null && !state.isTouchLocked) View.VISIBLE else View.GONE
    }

    private fun applyImmersiveUi(immersive: Boolean) {
        val controller = WindowInsetsControllerCompat(window, binding.root)
        if (immersive) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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
        val progress = if (durMs > 0L) ((posMs.coerceIn(0L, durMs) * 1000L) / durMs).toInt().coerceIn(0, 1000) else 0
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
                } else null
            } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        }
    }

    private fun isLandscape(): Boolean = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    companion object {
        private const val TIMELINE_TICK_MS: Long = 250L
        private const val AB_LOOP_TICK_MS: Long = 120L
        private const val AB_LOOP_PRE_MARGIN_MS: Long = 200L
        private const val DRIFT_CORRECTION_COOLDOWN_MS: Long = 2_000L
        private const val ALIGN_BEFORE_PLAY_THRESHOLD_MS: Long = 200L
        private const val UNLOCK_DOUBLE_TAP_MS: Long = 350L
    }
}
