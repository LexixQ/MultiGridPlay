package dev.lexix.multigridplay.ui

import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.KeyEvent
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import dev.lexix.multigridplay.R
import dev.lexix.multigridplay.data.AppBackupBundle
import dev.lexix.multigridplay.data.AppBackupCodec
import dev.lexix.multigridplay.data.AppSettingsStore
import dev.lexix.multigridplay.data.BookmarkStore
import dev.lexix.multigridplay.data.FolderVideoScanner
import dev.lexix.multigridplay.data.LastSessionStore
import dev.lexix.multigridplay.data.PlaybackResumeStore
import dev.lexix.multigridplay.data.TimelineBookmark
import dev.lexix.multigridplay.data.WorkspacePreset
import dev.lexix.multigridplay.data.WorkspacePresetCodec
import dev.lexix.multigridplay.databinding.ActivityMainBinding
import dev.lexix.multigridplay.export.CollageExporter
import dev.lexix.multigridplay.model.AppSettings
import dev.lexix.multigridplay.model.AudioDuckingEnvelope
import dev.lexix.multigridplay.model.FoldableHingeCalculator
import dev.lexix.multigridplay.model.KeyboardShortcutMapper
import dev.lexix.multigridplay.model.LayoutMode
import dev.lexix.multigridplay.model.MultiPlayerState
import dev.lexix.multigridplay.model.ScreenOrientationLock
import dev.lexix.multigridplay.model.ShortcutAction
import dev.lexix.multigridplay.model.SleepTimerState
import dev.lexix.multigridplay.model.SyncLockState
import dev.lexix.multigridplay.model.TopBarTool
import dev.lexix.multigridplay.model.VideoTransformState
import dev.lexix.multigridplay.player.BackgroundAudioService
import dev.lexix.multigridplay.player.MediaButtonController
import dev.lexix.multigridplay.player.SlotPlayerHost
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@UnstableApi
class MainActivity : AppCompatActivity(), VideoSlotView.Callbacks {

    private lateinit var binding: ActivityMainBinding
    private lateinit var slotViews: List<VideoSlotView>
    private lateinit var playerHosts: MutableList<SlotPlayerHost>
    private lateinit var settingsStore: AppSettingsStore
    private lateinit var bookmarkStore: BookmarkStore
    private lateinit var resumeStore: PlaybackResumeStore
    private lateinit var lastSessionStore: LastSessionStore
    private lateinit var collageExporter: CollageExporter
    private lateinit var mediaButtonController: MediaButtonController

    private var settings: AppSettings = AppSettings()
    private var state: MultiPlayerState = MultiPlayerState()
    private var sleepTimer: SleepTimerState = SleepTimerState.inactive()
    private var duckingEnvelope: AudioDuckingEnvelope = AudioDuckingEnvelope()
    private var lastDuckTickMs: Long = 0L
    private var lastFoldHingeKey: String? = null
    private var lastAppliedToolOrder: List<TopBarTool> = emptyList()

    private var pendingSinglePickSlot: Int = 0
    private var pendingSubtitlePickSlot: Int = 0
    private var pendingPlaylistPickSlot: Int = 0
    private var isLaunchingPicker: Boolean = false
    private var resumeSlotsAfterPicker: Set<Int> = emptySet()
    private var pendingSessionSeekPositions: MutableMap<Int, Long> = mutableMapOf()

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
            stepSmartAudioDucking()
            val needsFastTick = state.audioDuckingLeadSlotIndex != null ||
                state.slots.any { it.hasAbLoop && it.isPlaying }
            uiHandler.postDelayed(this, if (needsFastTick) FAST_TICK_MS else TIMELINE_TICK_MS)
        }
    }

    private val sleepTimerTicker = object : Runnable {
        override fun run() {
            if (!sleepTimer.isActive) return
            stepSleepTimer()
            if (sleepTimer.isActive) {
                val rem = sleepTimer.remainingMs(SystemClock.elapsedRealtime())
                uiHandler.postDelayed(this, if (rem <= SLEEP_FADE_FAST_WINDOW_MS) SLEEP_FADE_TICK_MS else SLEEP_TICK_MS)
            }
        }
    }

    private val openSingleDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uri != null) {
                IntentMediaExtractor.takePersistableReadPermission(contentResolver, uri)
                saveSlotResumePosition(pendingSinglePickSlot)
                updateState(state.assignSingle(pendingSinglePickSlot, uri.toString(), resolveDisplayName(uri)))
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

    private val openFolderTreeLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (treeUri != null) {
                IntentMediaExtractor.takePersistableReadPermission(contentResolver, treeUri)
                handlePickedFolderTree(treeUri)
            }
        }

    private val openSubtitleDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uri != null) {
                IntentMediaExtractor.takePersistableReadPermission(contentResolver, uri)
                updateState(state.setExternalSubtitle(pendingSubtitlePickSlot, uri.toString(), resolveDisplayName(uri)))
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
            if (uri != null) startCollageExportToUri(uri) else restorePickerPausedSlots()
        }

    private val createBackupDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uri != null) exportBackupToUri(uri)
        }

    private val openBackupDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            isLaunchingPicker = false
            restorePickerPausedSlots()
            if (uri != null) importBackupFromUri(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        applySystemBarInsets()

        settingsStore = AppSettingsStore(this)
        bookmarkStore = BookmarkStore(this)
        resumeStore = PlaybackResumeStore(this)
        lastSessionStore = LastSessionStore(this)
        collageExporter = CollageExporter(this)
        settings = settingsStore.load()

        mediaButtonController = MediaButtonController(
            context = this,
            onHeadsetDisconnected = {
                if (state.hasAnyVisiblePlaying()) {
                    updateState(state.setAllVisiblePlaying(false))
                    Toast.makeText(this, R.string.headset_paused_toast, Toast.LENGTH_SHORT).show()
                }
            },
            onPlayAll = {
                if (state.syncLock.isLocked) alignLockedSlotsToAnchor()
                updateState(state.setAllVisiblePlaying(true))
            },
            onPauseAll = { updateState(state.setAllVisiblePlaying(false)) },
            onJumpForward = { performMasterJump(10_000L) },
            onJumpBackward = { performMasterJump(-10_000L) }
        )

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
        observeFoldablePosture()

        val initialMode = settings.defaultLayoutMode(isLandscape())
        state = state.withLayoutMode(initialMode).applyDefaultLoopToEmptySlots(settings.defaultLoopEnabled)
        applySettingsToUi()
        GridConstraintApplier.applyGridConstraints(binding, state)
        GridConstraintApplier.applyGuidelineRatios(binding, state)
        updateState(state)

        val incomingUris = IntentMediaExtractor.extractVideoUris(intent)
        if (incomingUris.isNotEmpty()) {
            handleIncomingIntent(intent)
        } else if (settings.autoRestoreLastSession) {
            tryRestoreLastSessionOnStartup()
        }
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
        persistLastSessionSnapshot()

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

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Careful low-RAM guard (#55): never interrupt visible or playing slots.
        // Only save resume timestamps and release decoders for hidden, paused slots.
        @Suppress("DEPRECATION")
        val shouldTrimHidden = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (!shouldTrimHidden || !::playerHosts.isInitialized) return

        val visibleSet = state.visibleSlotIndices().toSet()
        for (i in 0 until MultiPlayerState.MAX_SLOTS) {
            if (i in visibleSet) continue
            val slot = state.slots[i]
            if (slot.hasMedia && !slot.isPlaying && playerHosts[i].isPlayerAllocated()) {
                saveSlotResumePosition(i)
                playerHosts[i].release()
            }
        }
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(timelineTicker)
        uiHandler.removeCallbacks(sleepTimerTicker)
        mediaButtonController.release()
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
        if (adapted != state) updateState(adapted)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (state.isTouchLocked) return super.onKeyDown(keyCode, event)
        val action = KeyboardShortcutMapper.mapKey(keyCode, event?.isShiftPressed == true)
            ?: return super.onKeyDown(keyCode, event)
        executeKeyboardShortcut(action)
        return true
    }

    private fun executeKeyboardShortcut(action: ShortcutAction) {
        when (action) {
            ShortcutAction.PlayPauseAll -> updateState(state.setAllVisiblePlaying(!state.hasAnyVisiblePlaying()))
            is ShortcutAction.MasterJump -> performMasterJump(action.deltaMs)
            ShortcutAction.ToggleMasterMute -> updateState(state.toggleMasterMute())
            ShortcutAction.ToggleFullscreen -> updateState(state.withImmersive(!state.isImmersive))
            ShortcutAction.ToggleTouchLock -> enableTouchLock()
            ShortcutAction.ToggleCompareWipe -> toggleCompareWipeWithCheck()
            ShortcutAction.ToggleMasterBar -> updateState(state.toggleMasterSeekVisible())
            ShortcutAction.RestartAll -> restartAllVisible()
            is ShortcutAction.StepGlobalSpeed -> updateState(state.stepAllVisibleSpeed(action.direction))
            is ShortcutAction.SwitchLayoutCount -> {
                val mode = settings.copy(defaultLayoutCount = action.count).defaultLayoutMode(isLandscape())
                updateState(state.withLayoutMode(mode))
            }
        }
    }

    private fun observeFoldablePosture() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                WindowInfoTracker.getOrCreate(this@MainActivity)
                    .windowLayoutInfo(this@MainActivity)
                    .collect { info ->
                        val fold = info.displayFeatures
                            .filterIsInstance<FoldingFeature>()
                            .firstOrNull { it.isSeparating || it.state == FoldingFeature.State.HALF_OPENED }
                        if (fold == null) {
                            lastFoldHingeKey = null
                            return@collect
                        }
                        val isVerticalHinge = fold.orientation == FoldingFeature.Orientation.VERTICAL
                        val containerW = binding.slotContainer.width
                        val containerH = binding.slotContainer.height
                        val hingeCenter = if (isVerticalHinge) fold.bounds.centerX() else fold.bounds.centerY()
                        val containerSpan = if (isVerticalHinge) containerW else containerH
                        val rec = FoldableHingeCalculator.computeHingeSplit(isVerticalHinge, hingeCenter, containerSpan)
                            ?: return@collect
                        val key = "${rec.layoutMode.name}:${(rec.splitRatio * 100).toInt()}"
                        if (key != lastFoldHingeKey && (state.layoutMode.isDual || state.layoutMode == LayoutMode.SINGLE)) {
                            lastFoldHingeKey = key
                            val updated = state
                                .withLayoutMode(rec.layoutMode)
                                .withSplitRatios(state.splitRatios.withDualRatio(rec.splitRatio))
                            updateState(updated)
                            Toast.makeText(this@MainActivity, R.string.foldable_hinge_toast, Toast.LENGTH_SHORT).show()
                        }
                    }
            }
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

    private fun handlePickedFolderTree(treeUri: Uri) {
        val videos = FolderVideoScanner.scanVideosInTree(contentResolver, treeUri)
        if (videos.isEmpty()) {
            Toast.makeText(this, R.string.folder_fill_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val options = arrayOf(
            getString(R.string.folder_fill_ordered),
            getString(R.string.folder_fill_shuffled)
        )
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.folder_fill_dialog_title, videos.size))
            .setItems(options) { _, which ->
                saveAllLoadedResumePositions()
                val list = if (which == 1) videos.shuffled() else videos
                updateState(state.assignMultiple(list.take(MultiPlayerState.MAX_SLOTS), preferHorizontal = isLandscape()))
            }
            .show()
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
            state.syncLock.offsetsMs.keys.forEach { next = next.setPlaying(it, nextPlaying) }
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
        onSeekTo(slotIndex, SyncLockState.clampPosition(host.currentPositionMs() + deltaMs, host.durationMs()))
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
        if (source == slotIndex) updateState(state.cancelSwap()) else performZeroReloadSwap(source, slotIndex)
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
            stereoPanProvider = { state.slots[slotIndex].stereoPan },
            isDuckLeadProvider = { state.audioDuckingLeadSlotIndex == slotIndex },
            onToggleDuckLead = {
                val next = state.toggleAudioDuckingLead(slotIndex)
                updateState(next)
                if (next.audioDuckingLeadSlotIndex == slotIndex) {
                    Toast.makeText(this, getString(R.string.duck_lead_on_toast, slotIndex + 1), Toast.LENGTH_SHORT).show()
                } else {
                    resetAllDuckMultipliers()
                    Toast.makeText(this, R.string.duck_lead_off_toast, Toast.LENGTH_SHORT).show()
                }
            },
            onSelectAudioTrack = { choice -> playerHosts[slotIndex].selectAudioTrack(choice) },
            onNudgeDelay = { delta -> updateState(state.nudgeSlotAudioDelay(slotIndex, delta)) },
            onResetDelay = { updateState(state.setSlotAudioDelay(slotIndex, 0L)) },
            onStereoPanChanged = { pan -> updateState(state.setSlotStereoPan(slotIndex, pan)) }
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
                    state.isCompareWipeMode -> updateState(state.toggleCompareWipeMode())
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
        binding.btnAudioDuckBadge.setOnClickListener {
            updateState(state.clearAudioDuckingLead())
            resetAllDuckMultipliers()
            Toast.makeText(this, R.string.duck_lead_off_toast, Toast.LENGTH_SHORT).show()
        }
        binding.btnCompareWipeBadge.setOnClickListener { updateState(state.toggleCompareWipeMode()) }
        binding.btnSleepTimerBadge.setOnClickListener { showSleepTimerDialog() }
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
        binding.btnSyncLock.setOnClickListener { onSyncLockClicked() }
        binding.btnSleepTimer.setOnClickListener { showSleepTimerDialog() }
        binding.btnOrientationLock.setOnClickListener { cycleOrientationLock() }
        binding.btnBookmarks.setOnClickListener { showBookmarksDialog() }
        binding.btnCompareWipe.setOnClickListener { toggleCompareWipeWithCheck() }
        binding.btnFolderFill.setOnClickListener { launchFolderFillPicker() }
        binding.btnTouchLock.setOnClickListener { enableTouchLock() }
        binding.btnBgAudio.setOnClickListener { toggleBackgroundAudioWithToast() }
        binding.btnExportCollage.setOnClickListener { launchCollageExportPicker() }
        binding.btnImmersive.setOnClickListener { updateState(state.withImmersive(true)) }
        binding.btnMoreTools.setOnClickListener { showToolsMenu() }
        binding.btnRestoreBar.setOnClickListener { updateState(state.withImmersive(false)) }
        binding.swapBanner.setOnClickListener { updateState(state.cancelSwap()) }
        binding.btnPrivacy.setOnClickListener { showPrivacyDialog() }
    }

    private fun showToolsMenu() {
        val sleepLabel = if (sleepTimer.isActive) {
            SleepTimerState.formatRemaining(sleepTimer.remainingMs(SystemClock.elapsedRealtime()))
        } else null

        ToolsDrawerDialog.show(
            context = this,
            state = state,
            sleepTimerStatusLabel = sleepLabel,
            orientationStatusLabel = orientationLabel(settings.orientationLock),
            actions = ToolsDrawerDialog.Actions(
                onToggleMasterMute = { updateState(state.toggleMasterMute()) },
                onToggleMasterSeek = { updateState(state.toggleMasterSeekVisible()) },
                onSyncLock = { onSyncLockClicked() },
                onOpenSleepTimer = { showSleepTimerDialog() },
                onCycleOrientationLock = { cycleOrientationLock() },
                onToggleCompareWipe = { toggleCompareWipeWithCheck() },
                onFolderFill = { launchFolderFillPicker() },
                onOpenBookmarks = { showBookmarksDialog() },
                onTouchLock = { enableTouchLock() },
                onToggleBgAudio = { toggleBackgroundAudioWithToast() },
                onExportCollage = { launchCollageExportPicker() },
                onImmersive = { updateState(state.withImmersive(true)) },
                onOpenSettings = { showSettingsDialog() },
                onOpenPrivacy = { showPrivacyDialog() }
            )
        )
    }

    private fun showSettingsDialog() {
        SettingsDialog.show(
            context = this,
            settingsProvider = { settings },
            resumeEnabledProvider = { resumeStore.isResumeEnabled },
            callbacks = SettingsDialog.Callbacks(
                onSettingsChanged = { updated ->
                    settings = updated
                    settingsStore.save(updated)
                    state = state.applyDefaultLoopToEmptySlots(updated.defaultLoopEnabled)
                    applySettingsToUi()
                    renderBars()
                },
                onToggleAutoResume = { enabled -> resumeStore.isResumeEnabled = enabled },
                onClearLastSession = {
                    lastSessionStore.clear()
                    Toast.makeText(this, R.string.session_cleared_toast, Toast.LENGTH_SHORT).show()
                },
                onClearResumePositions = {
                    resumeStore.clearAll()
                    Toast.makeText(this, R.string.resume_cleared_toast, Toast.LENGTH_SHORT).show()
                },
                onExportBackup = { launchBackupExportPicker() },
                onImportBackup = { launchBackupImportPicker() }
            )
        )
    }

    private fun applySettingsToUi() {
        applyOrientationLock()
        mediaButtonController.applyPreferences(
            pauseOnHeadsetDisconnect = settings.pauseOnHeadsetDisconnect,
            mediaButtonsEnabled = settings.mediaButtonsEnabled
        )
        slotViews.forEach {
            it.applyPreferences(settings.doubleTapSeekSeconds, settings.subtitleFontFraction, settings.accentTheme)
        }
        val accentColor = ThemeAccentHelper.resolveAccentColor(this, settings.accentTheme)
        binding.seekMaster.progressTintList = ColorStateList.valueOf(accentColor)
    }

    private fun applyOrientationLock() {
        requestedOrientation = when (settings.orientationLock) {
            ScreenOrientationLock.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ScreenOrientationLock.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            ScreenOrientationLock.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun cycleOrientationLock() {
        val next = settings.orientationLock.next()
        settings = settings.copy(orientationLock = next)
        settingsStore.save(settings)
        applyOrientationLock()
        renderBars()
        Toast.makeText(this, getString(R.string.orientation_toast_format, orientationLabel(next)), Toast.LENGTH_SHORT).show()
    }

    private fun orientationLabel(lock: ScreenOrientationLock): String = when (lock) {
        ScreenOrientationLock.AUTO -> getString(R.string.orientation_auto)
        ScreenOrientationLock.PORTRAIT -> getString(R.string.orientation_portrait)
        ScreenOrientationLock.LANDSCAPE -> getString(R.string.orientation_landscape)
    }

    private fun showSleepTimerDialog() {
        SleepTimerDialog.show(
            context = this,
            timerState = sleepTimer,
            nowRealtimeMs = SystemClock.elapsedRealtime(),
            accentTheme = settings.accentTheme,
            onStartTimer = { mins -> startSleepTimer(mins) },
            onCancelTimer = { cancelSleepTimer(showToast = true) }
        )
    }

    private fun startSleepTimer(minutes: Int) {
        sleepTimer = SleepTimerState.start(minutes, SystemClock.elapsedRealtime())
        playerHosts.forEach { it.setSleepFadeMultiplier(1.0f) }
        uiHandler.removeCallbacks(sleepTimerTicker)
        uiHandler.post(sleepTimerTicker)
        renderBars()
        Toast.makeText(this, getString(R.string.sleep_timer_set_toast, minutes), Toast.LENGTH_SHORT).show()
    }

    private fun cancelSleepTimer(showToast: Boolean) {
        sleepTimer = SleepTimerState.inactive()
        uiHandler.removeCallbacks(sleepTimerTicker)
        playerHosts.forEach { it.setSleepFadeMultiplier(1.0f) }
        renderBars()
        if (showToast) {
            Toast.makeText(this, R.string.sleep_timer_cancelled_toast, Toast.LENGTH_SHORT).show()
        }
    }

    private fun stepSleepTimer() {
        val now = SystemClock.elapsedRealtime()
        if (!sleepTimer.isActive) return
        if (sleepTimer.isExpired(now)) {
            sleepTimer = SleepTimerState.inactive()
            uiHandler.removeCallbacks(sleepTimerTicker)
            playerHosts.forEach { it.setSleepFadeMultiplier(1.0f) }
            updateState(state.setAllVisiblePlaying(false))
            playerHosts.forEach { it.pauseForLifecycle() }
            BackgroundAudioService.stop(this)
            Toast.makeText(this, R.string.sleep_timer_finished_toast, Toast.LENGTH_LONG).show()
            return
        }
        val fade = sleepTimer.fadeMultiplier(now)
        playerHosts.forEach { it.setSleepFadeMultiplier(fade) }
        binding.btnSleepTimerBadge.text = getString(
            R.string.sleep_timer_badge_format,
            SleepTimerState.formatRemaining(sleepTimer.remainingMs(now))
        )
    }

    private fun showPrivacyDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.privacy_title)
            .setMessage(R.string.privacy_body)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private fun onSyncLockClicked() {
        if (state.syncLock.isLocked) showSyncOffsetDialog() else lockSyncOffsetsFromCurrentPositions(openMasterBar = true)
    }

    private fun toggleCompareWipeWithCheck() {
        if (!state.isCompareWipeMode && (!state.slots[0].hasMedia || !state.slots[1].hasMedia)) {
            Toast.makeText(this, R.string.compare_wipe_need_two, Toast.LENGTH_SHORT).show()
            return
        }
        updateState(state.toggleCompareWipeMode())
    }

    private fun launchFolderFillPicker() {
        isLaunchingPicker = true
        openFolderTreeLauncher.launch(null)
    }

    private fun enableTouchLock() {
        updateState(state.withTouchLocked(true))
        Toast.makeText(this, R.string.touch_locked_toast, Toast.LENGTH_SHORT).show()
    }

    private fun toggleBackgroundAudioWithToast() {
        val nextEnabled = !state.isBackgroundAudioEnabled
        updateState(state.withBackgroundAudioEnabled(nextEnabled))
        Toast.makeText(this, if (nextEnabled) R.string.bg_audio_on_toast else R.string.bg_audio_off_toast, Toast.LENGTH_SHORT).show()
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
                if (currentMasterDurationMs > 0L) performMasterScrub((currentMasterDurationMs * progress) / 1000L)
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
            state.visibleLoadedSlotIndices().forEach { idx -> playerHosts[idx].seekTo(targets[idx] ?: 0L) }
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

    private fun showBookmarksDialog() {
        BookmarksDialog.show(
            context = this,
            bookmarksProvider = { bookmarkStore.loadAll() },
            onAddBookmarkNow = { rawLabel ->
                val visibleLoaded = state.visibleLoadedSlotIndices()
                if (visibleLoaded.isEmpty()) {
                    Toast.makeText(this, R.string.bookmarks_need_media, Toast.LENGTH_SHORT).show()
                } else {
                    val posMap = visibleLoaded.associateWith { playerHosts[it].currentPositionMs() }
                    val fallbackLabel = MultiPlayerState.formatTimeMs(posMap.values.firstOrNull() ?: 0L)
                    bookmarkStore.add(
                        TimelineBookmark(
                            id = "bm_${System.currentTimeMillis()}",
                            label = rawLabel.ifBlank { fallbackLabel },
                            createdAtMs = System.currentTimeMillis(),
                            slotPositionsMs = posMap
                        )
                    )
                    Toast.makeText(this, R.string.bookmarks_saved_toast, Toast.LENGTH_SHORT).show()
                }
            },
            onJumpToBookmark = { bm ->
                val targets = bm.slotPositionsMs.filterKeys { idx ->
                    idx in 0 until MultiPlayerState.MAX_SLOTS && state.slots[idx].hasMedia
                }
                seekSlots(targets)
                lastDriftCorrectionMs = SystemClock.uptimeMillis()
                updateVisibleTimelines()
                Toast.makeText(this, getString(R.string.bookmarks_jumped_toast, bm.label), Toast.LENGTH_SHORT).show()
            },
            onDeleteBookmark = { id -> bookmarkStore.delete(id) },
            onClearAll = { bookmarkStore.clearAll() }
        )
    }

    private fun persistLastSessionSnapshot() {
        if (state.slots.none { it.hasMedia }) {
            lastSessionStore.clear()
            return
        }
        val snapshot = WorkspacePresetCodec.capture(
            id = "last_session",
            name = "Last Session",
            savedAtMs = System.currentTimeMillis(),
            state = state,
            positionsMs = collectPositions()
        )
        lastSessionStore.save(snapshot)
    }

    private fun tryRestoreLastSessionOnStartup() {
        val saved = lastSessionStore.load() ?: return
        val readableSlots = saved.slots.filter { snap ->
            val uriStr = snap.playlist.getOrNull(snap.playlistIndex)?.uriString ?: return@filter false
            isUriReadable(uriStr)
        }
        if (readableSlots.isEmpty()) return

        val filtered = saved.copy(slots = readableSlots)
        val (restoredState, savedPositions) = WorkspacePresetCodec.restoreToState(filtered, state)
        val pausedState = restoredState.setAllVisiblePlaying(false)
        pendingSessionSeekPositions.clear()
        pendingSessionSeekPositions.putAll(savedPositions)
        updateState(pausedState)
        savedPositions.forEach { (idx, posMs) ->
            if (pausedState.slots[idx].hasMedia && idx in pausedState.visibleSlotIndices()) {
                playerHosts[idx].seekTo(posMs)
            }
        }
        pendingSessionSeekPositions.clear()
        Toast.makeText(
            this,
            getString(R.string.session_restored_toast, readableSlots.size),
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun isUriReadable(uriString: String): Boolean {
        return try {
            contentResolver.openAssetFileDescriptor(Uri.parse(uriString), "r")?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun launchBackupExportPicker() {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        isLaunchingPicker = true
        createBackupDocumentLauncher.launch("MultiGridPlay_backup_$stamp.mgpbackup.txt")
    }

    private fun launchBackupImportPicker() {
        isLaunchingPicker = true
        openBackupDocumentLauncher.launch(arrayOf("text/plain", "*/*"))
    }

    private fun exportBackupToUri(targetUri: Uri) {
        try {
            saveAllLoadedResumePositions()
            persistLastSessionSnapshot()
            val bundle = AppBackupBundle(
                settings = settings,
                resumeEnabled = resumeStore.isResumeEnabled,
                bookmarks = bookmarkStore.loadAll(),
                resumePositions = resumeStore.exportMap(),
                lastSession = lastSessionStore.load()
            )
            val payload = AppBackupCodec.encode(bundle)
            contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Cannot open output stream")
            Toast.makeText(this, R.string.backup_export_success, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.backup_failed_toast, e.localizedMessage ?: "IO error"),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun importBackupFromUri(sourceUri: Uri) {
        try {
            val raw = contentResolver.openInputStream(sourceUri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (total < MAX_BACKUP_BYTES) {
                    val read = input.read(buf, 0, minOf(buf.size, MAX_BACKUP_BYTES - total))
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    total += read
                }
                out.toString(Charsets.UTF_8.name())
            }
            val bundle = AppBackupCodec.decode(raw)
            if (bundle == null) {
                Toast.makeText(this, R.string.backup_invalid_file, Toast.LENGTH_LONG).show()
                return
            }
            settings = bundle.settings
            settingsStore.save(settings)
            resumeStore.isResumeEnabled = bundle.resumeEnabled
            resumeStore.replaceAll(bundle.resumePositions)
            bookmarkStore.replaceAll(bundle.bookmarks)
            lastSessionStore.save(bundle.lastSession)
            state = state.applyDefaultLoopToEmptySlots(settings.defaultLoopEnabled)
            applySettingsToUi()
            renderBars()
            Toast.makeText(this, R.string.backup_import_success, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.backup_failed_toast, e.localizedMessage ?: "IO error"),
                Toast.LENGTH_LONG
            ).show()
        }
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
        if (state.hasAnyVisiblePlaying()) updateState(state.setAllVisiblePlaying(false))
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
                    Toast.makeText(this@MainActivity, getString(R.string.export_failed_toast, message), Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    private fun stepSmartAudioDucking() {
        val lead = state.audioDuckingLeadSlotIndex
        if (lead == null || !state.slots[lead].hasMedia) {
            resetAllDuckMultipliers()
            return
        }
        val now = SystemClock.uptimeMillis()
        val dt = if (lastDuckTickMs == 0L) FAST_TICK_MS else (now - lastDuckTickMs).coerceIn(20L, 500L)
        lastDuckTickMs = now

        val rms = if (state.slots[lead].isPlaying) playerHosts[lead].currentAudioRms() else 0f
        duckingEnvelope = duckingEnvelope.step(rms, now, dt)

        for (i in 0 until MultiPlayerState.MAX_SLOTS) {
            playerHosts[i].setDuckMultiplier(if (i == lead) 1.0f else duckingEnvelope.currentNonLeadMultiplier)
        }
    }

    private fun resetAllDuckMultipliers() {
        duckingEnvelope = AudioDuckingEnvelope()
        lastDuckTickMs = 0L
        playerHosts.forEach { it.setDuckMultiplier(1.0f) }
    }

    private fun alignSingleLockedSlotToAnchor(slotIdx: Int) {
        val lock = state.syncLock
        if (!lock.isSlotLocked(slotIdx)) return
        val targets = lock.computeSyncedTargets(playerHosts[lock.anchorSlotIndex].currentPositionMs(), collectDurations())
        targets[slotIdx]?.let { playerHosts[slotIdx].seekTo(it) }
        lastDriftCorrectionMs = SystemClock.uptimeMillis()
        updateVisibleTimelines()
    }

    private fun alignLockedSlotsToAnchor() {
        val lock = state.syncLock
        if (!lock.isLocked) return
        val targets = lock.computeSyncedTargets(playerHosts[lock.anchorSlotIndex].currentPositionMs(), collectDurations())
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
                if (pos >= end || pos < start - AB_LOOP_PRE_MARGIN_MS) playerHosts[idx].seekTo(start)
            }
        }
    }

    private fun collectPositions(): Map<Int, Long> =
        (0 until MultiPlayerState.MAX_SLOTS).associateWith { playerHosts[it].currentPositionMs() }

    private fun collectDurations(): Map<Int, Long> =
        (0 until MultiPlayerState.MAX_SLOTS).associateWith { playerHosts[it].durationMs() }

    private fun seekSlots(targets: Map<Int, Long>) {
        for ((slotIdx, targetMs) in targets) playerHosts.getOrNull(slotIdx)?.seekTo(targetMs)
    }

    private fun saveSlotResumePosition(slotIndex: Int) {
        val slot = state.slots.getOrNull(slotIndex) ?: return
        if (slot.hasMedia) {
            resumeStore.savePosition(slot.uriString, playerHosts[slotIndex].currentPositionMs(), playerHosts[slotIndex].durationMs())
        }
    }

    private fun saveAllLoadedResumePositions() {
        for (i in 0 until MultiPlayerState.MAX_SLOTS) saveSlotResumePosition(i)
    }

    private fun syncBadgeForSlot(slotIndex: Int): String? {
        val lock = state.syncLock
        if (!lock.isSlotLocked(slotIndex)) return null
        return if (slotIndex == lock.anchorSlotIndex) getString(R.string.sync_tag_ref)
        else SyncLockState.formatOffsetMs(lock.offsetForSlot(slotIndex))
    }

    private fun setupDividerDragListeners() {
        DividerDragController.attach(
            binding = binding,
            stateProvider = { state },
            onRatiosChanged = { updated ->
                state = state.withSplitRatios(updated)
                GridConstraintApplier.applyGuidelineRatios(binding, state)
            },
            onResetCurrentMode = { updateState(state.resetSplitRatiosForCurrentMode()) },
            onWipeFractionChanged = { rawFraction ->
                state = state.withCompareWipeFraction(rawFraction)
                GridConstraintApplier.applyGuidelineRatios(binding, state)
                binding.slot1.setWipeClipFraction(state.compareWipeFraction)
            }
        )
    }

    private fun restorePickerPausedSlots() {
        if (resumeSlotsAfterPicker.isEmpty()) return
        var next = state
        resumeSlotsAfterPicker.forEach { idx -> if (next.slots[idx].hasMedia) next = next.setPlaying(idx, true) }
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
            mediaButtonController.updatePlaybackState(state.hasAnyVisiblePlaying())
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
        resumeStore.savePosition(slot.uriString, playerHosts[slotIndex].durationMs(), playerHosts[slotIndex].durationMs())
        if (slot.hasPlaylist) updateState(state.advanceSlotPlaylist(slotIndex))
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
        val layoutChanged = state.layoutMode != newState.layoutMode ||
            state.soloSlotIndex != newState.soloSlotIndex ||
            state.isCompareWipeMode != newState.isCompareWipeMode
        val ratiosChanged = state.splitRatios != newState.splitRatios ||
            state.compareWipeFraction != newState.compareWipeFraction
        val immersiveChanged = state.isImmersive != newState.isImmersive
        state = newState

        renderBars()
        if (layoutChanged) GridConstraintApplier.applyGridConstraints(binding, state)
        if (layoutChanged || ratiosChanged) GridConstraintApplier.applyGuidelineRatios(binding, state)
        if (immersiveChanged) applyImmersiveUi(state.isImmersive)

        binding.slot1.setWipeClipFraction(if (state.isCompareWipeMode) state.compareWipeFraction else null)

        val isSolo = state.soloSlotIndex != null
        val visibleSet = state.visibleSlotIndices().toSet()
        for (i in 0 until MultiPlayerState.MAX_SLOTS) {
            val slotState = state.slots[i]
            val keepHiddenReleased = i !in visibleSet &&
                slotState.hasMedia &&
                !slotState.isPlaying &&
                !playerHosts[i].isPlayerAllocated()
            if (!keepHiddenReleased) {
                val initialResume = pendingSessionSeekPositions[i] ?: resumeStore.getResumePositionMs(slotState.uriString)
                playerHosts[i].applyState(slotState, state.effectiveVolumeForSlot(i), initialResume)
            }
            slotViews[i].render(
                state = slotState,
                isSoloMode = isSolo && state.soloSlotIndex == i,
                swapSourceSlotIndex = state.swapSourceSlotIndex,
                audioSoloSlotIndex = state.audioSoloSlotIndex,
                syncOffsetBadge = syncBadgeForSlot(i)
            )
        }

        if (state.audioDuckingLeadSlotIndex == null) resetAllDuckMultipliers()
        syncKeepScreenOn()
        mediaButtonController.updatePlaybackState(state.hasAnyVisiblePlaying())
        updateVisibleTimelines()
    }

    private fun renderBars() {
        val theme = settings.accentTheme
        val inSolo = state.soloSlotIndex != null
        val inWipe = state.isCompareWipeMode

        ThemeAccentHelper.applyPillState(binding.btnLayout1, !inSolo && !inWipe && state.layoutMode == LayoutMode.SINGLE, theme)
        ThemeAccentHelper.applyPillState(binding.btnLayout2, !inSolo && !inWipe && state.layoutMode.isDual, theme)
        ThemeAccentHelper.applyPillState(binding.btnLayout3, !inSolo && !inWipe && state.layoutMode.isTriple, theme)
        ThemeAccentHelper.applyPillState(binding.btnLayout4, !inSolo && !inWipe && state.layoutMode.isQuad, theme)
        ThemeAccentHelper.applyPillState(binding.btnLayout6, !inSolo && !inWipe && state.layoutMode.isSix, theme)
        ThemeAccentHelper.applyPillState(binding.btnLayout9, !inSolo && !inWipe && state.layoutMode.isNine, theme)

        binding.btnFlipLayout.visibility = if (!inSolo && !inWipe && state.layoutMode.hasVariants) View.VISIBLE else View.GONE
        ThemeAccentHelper.applyPillState(binding.btnFlipLayout, !inSolo && !inWipe && state.layoutMode.isAsymmetricFocus, theme)

        binding.btnExitSolo.visibility = if (inSolo) View.VISIBLE else View.GONE
        if (inSolo) ThemeAccentHelper.applyPillState(binding.btnExitSolo, true, theme)

        val audioSolo = state.audioSoloSlotIndex
        if (audioSolo != null) {
            binding.btnAudioSoloBadge.visibility = View.VISIBLE
            binding.txtAudioSoloBadge.text = getString(R.string.audio_solo_badge_format, audioSolo + 1)
            ThemeAccentHelper.applyPillState(binding.btnAudioSoloBadge, true, theme)
        } else {
            binding.btnAudioSoloBadge.visibility = View.GONE
        }

        val duckLead = state.audioDuckingLeadSlotIndex
        if (duckLead != null) {
            binding.btnAudioDuckBadge.visibility = View.VISIBLE
            binding.btnAudioDuckBadge.text = getString(R.string.duck_lead_badge_format, duckLead + 1)
            ThemeAccentHelper.applyPillState(binding.btnAudioDuckBadge, true, theme)
        } else {
            binding.btnAudioDuckBadge.visibility = View.GONE
        }

        binding.btnCompareWipeBadge.visibility = if (inWipe) View.VISIBLE else View.GONE
        if (inWipe) ThemeAccentHelper.applyPillState(binding.btnCompareWipeBadge, true, theme)

        if (sleepTimer.isActive) {
            binding.btnSleepTimerBadge.visibility = View.VISIBLE
            binding.btnSleepTimerBadge.text = getString(
                R.string.sleep_timer_badge_format,
                SleepTimerState.formatRemaining(sleepTimer.remainingMs(SystemClock.elapsedRealtime()))
            )
            ThemeAccentHelper.applyPillState(binding.btnSleepTimerBadge, true, theme)
        } else {
            binding.btnSleepTimerBadge.visibility = View.GONE
        }

        // Apply customizable top-bar tool order & pinning (#40 + custom ordering)
        val orderedTools = TopBarTool.decodeOrder(TopBarTool.encodeOrder(settings.topBarToolOrder))
        if (lastAppliedToolOrder != orderedTools) {
            val toolViews = mapOf(
                TopBarTool.MASTER_MUTE to binding.btnMasterMute,
                TopBarTool.MASTER_SEEK to binding.btnMasterSeek,
                TopBarTool.SYNC_LOCK to binding.btnSyncLock,
                TopBarTool.SLEEP_TIMER to binding.btnSleepTimer,
                TopBarTool.ORIENTATION_LOCK to binding.btnOrientationLock,
                TopBarTool.BOOKMARKS to binding.btnBookmarks,
                TopBarTool.COMPARE_WIPE to binding.btnCompareWipe,
                TopBarTool.FOLDER_FILL to binding.btnFolderFill,
                TopBarTool.TOUCH_LOCK to binding.btnTouchLock,
                TopBarTool.BG_AUDIO to binding.btnBgAudio,
                TopBarTool.EXPORT_MP4 to binding.btnExportCollage,
                TopBarTool.FULLSCREEN to binding.btnImmersive
            )
            binding.pinnedToolsContainer.removeAllViews()
            orderedTools.forEach { tool ->
                toolViews[tool]?.let { binding.pinnedToolsContainer.addView(it) }
            }
            lastAppliedToolOrder = orderedTools
        }

        val pinned = settings.pinnedTopBarTools
        binding.btnMasterMute.visibility = if (TopBarTool.MASTER_MUTE in pinned) View.VISIBLE else View.GONE
        binding.btnMasterSeek.visibility = if (TopBarTool.MASTER_SEEK in pinned) View.VISIBLE else View.GONE
        binding.btnSyncLock.visibility = if (TopBarTool.SYNC_LOCK in pinned) View.VISIBLE else View.GONE
        binding.btnSleepTimer.visibility = if (TopBarTool.SLEEP_TIMER in pinned) View.VISIBLE else View.GONE
        binding.btnOrientationLock.visibility = if (TopBarTool.ORIENTATION_LOCK in pinned) View.VISIBLE else View.GONE
        binding.btnBookmarks.visibility = if (TopBarTool.BOOKMARKS in pinned) View.VISIBLE else View.GONE
        binding.btnCompareWipe.visibility = if (TopBarTool.COMPARE_WIPE in pinned) View.VISIBLE else View.GONE
        binding.btnFolderFill.visibility = if (TopBarTool.FOLDER_FILL in pinned) View.VISIBLE else View.GONE
        binding.btnTouchLock.visibility = if (TopBarTool.TOUCH_LOCK in pinned) View.VISIBLE else View.GONE
        binding.btnBgAudio.visibility = if (TopBarTool.BG_AUDIO in pinned) View.VISIBLE else View.GONE
        binding.btnExportCollage.visibility = if (TopBarTool.EXPORT_MP4 in pinned) View.VISIBLE else View.GONE
        binding.btnImmersive.visibility = if (TopBarTool.FULLSCREEN in pinned) View.VISIBLE else View.GONE

        val masterMuted = state.isMasterMuted || state.masterVolume == 0f
        binding.btnMasterMute.setImageResource(if (masterMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on)
        ThemeAccentHelper.applyPillState(binding.btnMasterMute, masterMuted, theme)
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
        ThemeAccentHelper.applyPillState(binding.btnGlobalSpeed, state.currentGlobalSpeedLabel() != "1x", theme)

        ThemeAccentHelper.applyPillState(binding.btnMasterSeek, state.isMasterSeekVisible, theme)
        val syncLocked = state.syncLock.isLocked
        ThemeAccentHelper.applyPillState(binding.btnSyncLock, syncLocked, theme)
        ThemeAccentHelper.applyPillState(binding.btnMasterSyncLock, syncLocked, theme)
        binding.txtMasterSyncLock.setText(if (syncLocked) R.string.sync_lock_on else R.string.sync_lock_off)
        binding.btnSyncOffsets.visibility = if (syncLocked) View.VISIBLE else View.GONE

        ThemeAccentHelper.applyPillState(binding.btnSleepTimer, sleepTimer.isActive, theme)
        ThemeAccentHelper.applyPillState(binding.btnOrientationLock, settings.orientationLock != ScreenOrientationLock.AUTO, theme)
        ThemeAccentHelper.applyPillState(binding.btnCompareWipe, inWipe, theme)
        ThemeAccentHelper.applyPillState(binding.btnBgAudio, state.isBackgroundAudioEnabled, theme)
        ThemeAccentHelper.applyPillState(binding.btnTouchLock, state.isTouchLocked, theme)

        val hideChrome = state.isImmersive || state.isTouchLocked
        binding.topBarScroll.visibility = if (hideChrome) View.GONE else View.VISIBLE
        binding.masterBar.visibility = if (state.isMasterSeekVisible && !hideChrome) View.VISIBLE else View.GONE
        binding.touchLockOverlay.visibility = if (state.isTouchLocked) View.VISIBLE else View.GONE

        val anyControlsVisible = state.visibleSlotIndices().any { state.slots[it].controlsVisible }
        binding.btnRestoreBar.visibility =
            if (state.isImmersive && !state.isTouchLocked && (anyControlsVisible || !state.hasAnyVisiblePlaying())) {
                View.VISIBLE
            } else View.GONE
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
        if (state.hasAnyVisiblePlaying()) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun updateVisibleTimelines() {
        state.visibleSlotIndices().forEach { idx ->
            val slot = state.slots[idx]
            if (slot.hasMedia && slot.controlsVisible) {
                val host = playerHosts[idx]
                slotViews[idx].updateTimeline(host.currentPositionMs(), host.durationMs())
            }
        }
        if (state.isMasterSeekVisible && !isUserSeekingMaster) updateMasterTimelineBar()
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
        private const val FAST_TICK_MS: Long = 100L
        private const val SLEEP_TICK_MS: Long = 500L
        private const val SLEEP_FADE_TICK_MS: Long = 150L
        private const val SLEEP_FADE_FAST_WINDOW_MS: Long = 12_000L
        private const val MAX_BACKUP_BYTES: Int = 2 * 1024 * 1024
        private const val AB_LOOP_PRE_MARGIN_MS: Long = 200L
        private const val DRIFT_CORRECTION_COOLDOWN_MS: Long = 2_000L
        private const val ALIGN_BEFORE_PLAY_THRESHOLD_MS: Long = 200L
        private const val UNLOCK_DOUBLE_TAP_MS: Long = 350L
    }
}
